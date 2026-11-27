package com.parity.wallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import com.parity.wallet.dto.request.BalanceChangeRequest;
import com.parity.wallet.dto.request.CreateAccountRequest;
import com.parity.wallet.dto.response.AccountResponse;
import com.parity.wallet.dto.response.TransactionResponse;
import com.parity.wallet.entity.Account;
import com.parity.wallet.entity.WalletTransaction;
import com.parity.wallet.enums.AccountStatus;
import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;
import com.parity.wallet.enums.TransactionDirection;
import com.parity.wallet.exception.custom_exceptions.AccountAlreadyExistsException;
import com.parity.wallet.exception.custom_exceptions.AccountNotFoundException;
import com.parity.wallet.exception.custom_exceptions.CurrencyMismatchException;
import com.parity.wallet.exception.custom_exceptions.IdempotencyConflictException;
import com.parity.wallet.exception.custom_exceptions.InsufficientFundsException;
import com.parity.wallet.repository.AccountRepository;
import com.parity.wallet.repository.WalletTransactionRepository;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private WalletTransactionRepository walletTransactionRepository;

    @InjectMocks
    private AccountService accountService;

    @Test
    void createAccount_shouldSaveAndReturnCreatedAccount() {
        CreateAccountRequest request = createAccountRequest();
        UUID generatedAccountId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
        when(accountRepository.existsByOwnerIdAndOwnerTypeAndAccountTypeAndCurrency(
                request.ownerId(), request.ownerType(), request.accountType(), request.currency()
        )).thenReturn(false);
        when(accountRepository.saveAndFlush(any(Account.class))).thenAnswer(invocation -> {
            Account account = invocation.getArgument(0);
            ReflectionTestUtils.setField(account, "id", generatedAccountId);
            ReflectionTestUtils.setField(account, "createdAt", createdAt);
            return account;
        });

        AccountResponse response = accountService.createAccount(request);

        assertEquals(generatedAccountId, response.accountId());
        assertEquals(request.ownerId(), response.ownerId());
        assertEquals(request.ownerType(), response.ownerType());
        assertEquals(request.accountType(), response.accountType());
        assertEquals(request.currency(), response.currency());
        assertBigDecimalEquals("0", response.balance());
        assertEquals(AccountStatus.ACTIVE, response.status());
        assertEquals(createdAt, response.createdAt());

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).saveAndFlush(accountCaptor.capture());
        assertEquals(request.ownerId(), accountCaptor.getValue().getOwnerId());
    }

    @Test
    void createAccount_shouldThrowWhenAccountAlreadyExists() {
        CreateAccountRequest request = createAccountRequest();
        when(accountRepository.existsByOwnerIdAndOwnerTypeAndAccountTypeAndCurrency(
                request.ownerId(), request.ownerType(), request.accountType(), request.currency()
        )).thenReturn(true);

        assertThrows(
                AccountAlreadyExistsException.class,
                () -> accountService.createAccount(request)
        );

        verify(accountRepository, never()).saveAndFlush(any(Account.class));
        verifyNoInteractions(walletTransactionRepository);
    }

    @Test
    void createAccount_shouldTranslateDataIntegrityViolationToAlreadyExistsException() {
        CreateAccountRequest request = createAccountRequest();
        when(accountRepository.existsByOwnerIdAndOwnerTypeAndAccountTypeAndCurrency(
                request.ownerId(), request.ownerType(), request.accountType(), request.currency()
        )).thenReturn(false);
        when(accountRepository.saveAndFlush(any(Account.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate business key"));

        assertThrows(
                AccountAlreadyExistsException.class,
                () -> accountService.createAccount(request)
        );
    }

    @Test
    void getAccount_shouldReturnExistingAccount() {
        Account account = accountWithBalance(CurrencyCode.INR, "75.00");
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));

        AccountResponse response = accountService.getAccount(account.getId());

        assertEquals(account.getId(), response.accountId());
        assertEquals(account.getOwnerId(), response.ownerId());
        assertEquals(CurrencyCode.INR, response.currency());
        assertBigDecimalEquals("75.00", response.balance());
    }

    @Test
    void getAccount_shouldThrowWhenAccountDoesNotExist() {
        UUID accountId = UUID.randomUUID();
        when(accountRepository.findById(accountId)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> accountService.getAccount(accountId));
    }

    @Test
    void credit_shouldIncreaseBalanceAndSaveTransaction() {
        Account account = accountWithBalance(CurrencyCode.INR, "100.00");
        UUID idempotencyKey = UUID.randomUUID();
        BalanceChangeRequest request = balanceRequest("25.00", CurrencyCode.INR, "Deposit");
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        when(walletTransactionRepository.findByAccountIdAndIdempotencyKey(account.getId(), idempotencyKey))
                .thenReturn(Optional.empty());
        when(walletTransactionRepository.save(any(WalletTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TransactionResult result = accountService.credit(account.getId(), request, idempotencyKey);

        assertTrue(result.created());
        assertEquals(TransactionDirection.CREDIT, result.transaction().direction());
        assertEquals(account.getId(), result.transaction().accountId());
        assertBigDecimalEquals("25.00", result.transaction().amount());
        assertBigDecimalEquals("125.00", result.transaction().resultingBalance());
        assertBigDecimalEquals("125.00", account.getBalance());
        assertEquals("Deposit", result.transaction().reference());
        verify(walletTransactionRepository).save(any(WalletTransaction.class));
    }

    @Test
    void credit_shouldThrowWhenAccountDoesNotExist() {
        UUID accountId = UUID.randomUUID();
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.empty());

        assertThrows(
                AccountNotFoundException.class,
                () -> accountService.credit(
                        accountId,
                        balanceRequest("25.00", CurrencyCode.INR, "Deposit"),
                        UUID.randomUUID()
                )
        );

        verifyNoInteractions(walletTransactionRepository);
    }

    @Test
    void credit_shouldThrowWhenCurrencyDoesNotMatch() {
        Account account = accountWithBalance(CurrencyCode.INR, "100.00");
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));

        assertThrows(
                CurrencyMismatchException.class,
                () -> accountService.credit(
                        account.getId(),
                        balanceRequest("25.00", CurrencyCode.USD, "Deposit"),
                        UUID.randomUUID()
                )
        );

        assertBigDecimalEquals("100.00", account.getBalance());
        verifyNoInteractions(walletTransactionRepository);
    }

    @Test
    void credit_shouldReplayMatchingIdempotentTransactionWithoutChangingBalance() {
        Account account = accountWithBalance(CurrencyCode.INR, "100.00");
        UUID idempotencyKey = UUID.randomUUID();
        BalanceChangeRequest request = balanceRequest("25.00", CurrencyCode.INR, "Deposit");
        WalletTransaction existing = transaction(
                account, TransactionDirection.CREDIT, "25.00", "Deposit", idempotencyKey
        );
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        when(walletTransactionRepository.findByAccountIdAndIdempotencyKey(account.getId(), idempotencyKey))
                .thenReturn(Optional.of(existing));

        TransactionResult result = accountService.credit(account.getId(), request, idempotencyKey);

        assertFalse(result.created());
        assertEquals(existing.getId(), result.transaction().transactionId());
        assertBigDecimalEquals("100.00", account.getBalance());
        verify(walletTransactionRepository, never()).save(any(WalletTransaction.class));
    }

    @Test
    void credit_shouldRejectReplayWhenAmountDiffers() {
        assertCreditReplayConflict(TransactionDirection.CREDIT, "20.00", "Deposit");
    }

    @Test
    void credit_shouldRejectReplayWhenReferenceDiffers() {
        assertCreditReplayConflict(TransactionDirection.CREDIT, "25.00", "Different reference");
    }

    @Test
    void credit_shouldRejectReplayWhenDirectionDiffers() {
        assertCreditReplayConflict(TransactionDirection.DEBIT, "25.00", "Deposit");
    }

    @Test
    void debit_shouldDecreaseBalanceAndSaveTransaction() {
        Account account = accountWithBalance(CurrencyCode.INR, "100.00");
        UUID idempotencyKey = UUID.randomUUID();
        BalanceChangeRequest request = balanceRequest("30.00", CurrencyCode.INR, "Purchase");
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        when(walletTransactionRepository.findByAccountIdAndIdempotencyKey(account.getId(), idempotencyKey))
                .thenReturn(Optional.empty());
        when(walletTransactionRepository.save(any(WalletTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TransactionResult result = accountService.debit(account.getId(), request, idempotencyKey);

        assertTrue(result.created());
        assertEquals(TransactionDirection.DEBIT, result.transaction().direction());
        assertEquals(account.getId(), result.transaction().accountId());
        assertBigDecimalEquals("30.00", result.transaction().amount());
        assertBigDecimalEquals("70.00", result.transaction().resultingBalance());
        assertBigDecimalEquals("70.00", account.getBalance());
        assertEquals("Purchase", result.transaction().reference());
        verify(walletTransactionRepository).save(any(WalletTransaction.class));
    }

    @Test
    void debit_shouldThrowWhenAccountDoesNotExist() {
        UUID accountId = UUID.randomUUID();
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.empty());

        assertThrows(
                AccountNotFoundException.class,
                () -> accountService.debit(
                        accountId,
                        balanceRequest("25.00", CurrencyCode.INR, "Purchase"),
                        UUID.randomUUID()
                )
        );

        verifyNoInteractions(walletTransactionRepository);
    }

    @Test
    void debit_shouldThrowWhenCurrencyDoesNotMatch() {
        Account account = accountWithBalance(CurrencyCode.INR, "100.00");
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));

        assertThrows(
                CurrencyMismatchException.class,
                () -> accountService.debit(
                        account.getId(),
                        balanceRequest("25.00", CurrencyCode.USD, "Purchase"),
                        UUID.randomUUID()
                )
        );

        assertBigDecimalEquals("100.00", account.getBalance());
        verifyNoInteractions(walletTransactionRepository);
    }

    @Test
    void debit_shouldNotSaveTransactionWhenFundsAreInsufficient() {
        Account account = accountWithBalance(CurrencyCode.INR, "20.00");
        UUID idempotencyKey = UUID.randomUUID();
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        when(walletTransactionRepository.findByAccountIdAndIdempotencyKey(account.getId(), idempotencyKey))
                .thenReturn(Optional.empty());

        assertThrows(
                InsufficientFundsException.class,
                () -> accountService.debit(
                        account.getId(),
                        balanceRequest("20.01", CurrencyCode.INR, "Purchase"),
                        idempotencyKey
                )
        );

        assertBigDecimalEquals("20.00", account.getBalance());
        verify(walletTransactionRepository, never()).save(any(WalletTransaction.class));
    }

    @Test
    void debit_shouldReplayMatchingIdempotentTransactionWithoutChangingBalance() {
        Account account = accountWithBalance(CurrencyCode.INR, "100.00");
        UUID idempotencyKey = UUID.randomUUID();
        BalanceChangeRequest request = balanceRequest("25.00", CurrencyCode.INR, "Purchase");
        WalletTransaction existing = transaction(
                account, TransactionDirection.DEBIT, "25.00", "Purchase", idempotencyKey
        );
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        when(walletTransactionRepository.findByAccountIdAndIdempotencyKey(account.getId(), idempotencyKey))
                .thenReturn(Optional.of(existing));

        TransactionResult result = accountService.debit(account.getId(), request, idempotencyKey);

        assertFalse(result.created());
        assertEquals(existing.getId(), result.transaction().transactionId());
        assertBigDecimalEquals("100.00", account.getBalance());
        verify(walletTransactionRepository, never()).save(any(WalletTransaction.class));
    }

    @Test
    void debit_shouldRejectReplayWhenAmountDiffers() {
        assertDebitReplayConflict(TransactionDirection.DEBIT, "20.00", "Purchase");
    }

    @Test
    void debit_shouldRejectReplayWhenReferenceDiffers() {
        assertDebitReplayConflict(TransactionDirection.DEBIT, "25.00", "Different reference");
    }

    @Test
    void debit_shouldRejectReplayWhenDirectionDiffers() {
        assertDebitReplayConflict(TransactionDirection.CREDIT, "25.00", "Purchase");
    }

    @Test
    void getTransactions_shouldReturnMappedTransactionPage() {
        Account account = accountWithBalance(CurrencyCode.INR, "100.00");
        Pageable pageable = PageRequest.of(1, 2);
        WalletTransaction first = transaction(
                account, TransactionDirection.CREDIT, "100.00", "Deposit", UUID.randomUUID()
        );
        WalletTransaction second = transaction(
                account, TransactionDirection.DEBIT, "25.00", "Purchase", UUID.randomUUID()
        );
        Page<WalletTransaction> transactions = new PageImpl<>(
                List.of(first, second), pageable, 5
        );
        when(accountRepository.existsById(account.getId())).thenReturn(true);
        when(walletTransactionRepository.findByAccountIdOrderByCreatedAtDesc(account.getId(), pageable))
                .thenReturn(transactions);

        Page<TransactionResponse> result = accountService.getTransactions(account.getId(), pageable);

        assertEquals(2, result.getContent().size());
        assertEquals(5, result.getTotalElements());
        assertEquals(3, result.getTotalPages());
        assertEquals(1, result.getNumber());
        assertEquals(first.getId(), result.getContent().get(0).transactionId());
        assertEquals(second.getId(), result.getContent().get(1).transactionId());
    }

    @Test
    void getTransactions_shouldThrowWhenAccountDoesNotExist() {
        UUID accountId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 20);
        when(accountRepository.existsById(accountId)).thenReturn(false);

        assertThrows(
                AccountNotFoundException.class,
                () -> accountService.getTransactions(accountId, pageable)
        );

        verify(walletTransactionRepository, never())
                .findByAccountIdOrderByCreatedAtDesc(any(UUID.class), any(Pageable.class));
    }

    private void assertCreditReplayConflict(
            TransactionDirection existingDirection,
            String existingAmount,
            String existingReference
    ) {
        Account account = accountWithBalance(CurrencyCode.INR, "100.00");
        UUID idempotencyKey = UUID.randomUUID();
        WalletTransaction existing = transaction(
                account, existingDirection, existingAmount, existingReference, idempotencyKey
        );
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        when(walletTransactionRepository.findByAccountIdAndIdempotencyKey(account.getId(), idempotencyKey))
                .thenReturn(Optional.of(existing));

        assertThrows(
                IdempotencyConflictException.class,
                () -> accountService.credit(
                        account.getId(),
                        balanceRequest("25.00", CurrencyCode.INR, "Deposit"),
                        idempotencyKey
                )
        );

        assertBigDecimalEquals("100.00", account.getBalance());
        verify(walletTransactionRepository, never()).save(any(WalletTransaction.class));
    }

    private void assertDebitReplayConflict(
            TransactionDirection existingDirection,
            String existingAmount,
            String existingReference
    ) {
        Account account = accountWithBalance(CurrencyCode.INR, "100.00");
        UUID idempotencyKey = UUID.randomUUID();
        WalletTransaction existing = transaction(
                account, existingDirection, existingAmount, existingReference, idempotencyKey
        );
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        when(walletTransactionRepository.findByAccountIdAndIdempotencyKey(account.getId(), idempotencyKey))
                .thenReturn(Optional.of(existing));

        assertThrows(
                IdempotencyConflictException.class,
                () -> accountService.debit(
                        account.getId(),
                        balanceRequest("25.00", CurrencyCode.INR, "Purchase"),
                        idempotencyKey
                )
        );

        assertBigDecimalEquals("100.00", account.getBalance());
        verify(walletTransactionRepository, never()).save(any(WalletTransaction.class));
    }

    private CreateAccountRequest createAccountRequest() {
        return new CreateAccountRequest(
                UUID.randomUUID(),
                OwnerType.CUSTOMER,
                AccountType.WALLET,
                CurrencyCode.INR
        );
    }

    private BalanceChangeRequest balanceRequest(
            String amount,
            CurrencyCode currency,
            String reference
    ) {
        return new BalanceChangeRequest(new BigDecimal(amount), currency, reference);
    }

    private Account accountWithBalance(CurrencyCode currency, String balance) {
        Account account = Account.create(
                UUID.randomUUID(),
                OwnerType.CUSTOMER,
                AccountType.WALLET,
                currency
        );
        ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(account, "createdAt", Instant.parse("2026-01-01T10:00:00Z"));
        if (new BigDecimal(balance).signum() > 0) {
            account.credit(new BigDecimal(balance));
        }
        return account;
    }

    private WalletTransaction transaction(
            Account account,
            TransactionDirection direction,
            String amount,
            String reference,
            UUID idempotencyKey
    ) {
        return WalletTransaction.create(
                account,
                direction,
                new BigDecimal(amount),
                reference,
                idempotencyKey
        );
    }

    private void assertBigDecimalEquals(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
