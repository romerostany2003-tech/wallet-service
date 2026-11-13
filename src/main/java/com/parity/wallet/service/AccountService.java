package com.parity.wallet.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.parity.wallet.dto.request.BalanceChangeRequest;
import com.parity.wallet.dto.request.CreateAccountRequest;
import com.parity.wallet.dto.response.AccountResponse;
import com.parity.wallet.dto.response.TransactionResponse;
import com.parity.wallet.entity.Account;
import com.parity.wallet.entity.WalletTransaction;
import com.parity.wallet.enums.TransactionDirection;
import com.parity.wallet.exception.custom_exceptions.AccountAlreadyExistsException;
import com.parity.wallet.exception.custom_exceptions.AccountNotFoundException;
import com.parity.wallet.exception.custom_exceptions.CurrencyMismatchException;
import com.parity.wallet.exception.custom_exceptions.IdempotencyConflictException;
import com.parity.wallet.repository.AccountRepository;
import com.parity.wallet.repository.WalletTransactionRepository;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final WalletTransactionRepository walletTransactionRepository;

    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {
        boolean alreadyExists =
                accountRepository.existsByOwnerIdAndOwnerTypeAndAccountTypeAndCurrency(
                        request.ownerId(),
                        request.ownerType(),
                        request.accountType(),
                        request.currency()
                );

        if (alreadyExists) {
            throw new AccountAlreadyExistsException(
                    request.ownerId(),
                    request.ownerType(),
                    request.accountType(),
                    request.currency()
            );
        }

        Account account = Account.create(
                request.ownerId(),
                request.ownerType(),
                request.accountType(),
                request.currency()
        );

        try {
            return AccountResponse.from(accountRepository.saveAndFlush(account));
        } catch (DataIntegrityViolationException exception) {
            throw new AccountAlreadyExistsException(
                    request.ownerId(),
                    request.ownerType(),
                    request.accountType(),
                    request.currency()
            );
        }
    }

    @Transactional
    public AccountResponse getAccount(UUID id) {
        return accountRepository.findById(id)
                .map(AccountResponse::from)
                .orElseThrow(() -> new AccountNotFoundException(id));
    }
    
    // lock and load account → validate currency → check idempotency →
    // return existing transaction if replayed →
    // update balance → create transaction record from updated balance →
    // save transaction → commit
    @Transactional
    public TransactionResult credit(UUID accountId, BalanceChangeRequest request, UUID idempotencyKey) {
        
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));

        if (request.currency() != account.getCurrency()) {
            throw new CurrencyMismatchException(account.getCurrency(), request.currency());
        }

        Optional<WalletTransaction> existing =
            walletTransactionRepository.findByAccountIdAndIdempotencyKey(accountId, idempotencyKey);

        if (existing.isPresent()) {
            WalletTransaction transaction = existing.get();

            validateIdempotentReplay(
                    transaction,
                    TransactionDirection.CREDIT,
                    request, 
                    idempotencyKey
            );

            return TransactionResult.replayed(TransactionResponse.from(transaction));
        }

        account.credit(request.amount());

        WalletTransaction transaction = WalletTransaction.create(
                account,
                TransactionDirection.CREDIT,
                request.amount(),
                request.reference(),
                idempotencyKey
        );

        return TransactionResult.created(TransactionResponse.from(
                walletTransactionRepository.save(transaction)
        ));
    }
    
    @Transactional
    public TransactionResult debit(UUID accountId, BalanceChangeRequest request, UUID idempotencyKey) {
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));

        if (request.currency() != account.getCurrency()) 
            throw new CurrencyMismatchException(account.getCurrency(),request.currency());
        

        Optional<WalletTransaction> existing =
                walletTransactionRepository
                        .findByAccountIdAndIdempotencyKey(accountId, idempotencyKey);

        if (existing.isPresent()) {
            WalletTransaction transaction = existing.get();

            validateIdempotentReplay(
                    transaction,
                    TransactionDirection.DEBIT,
                    request,
                    idempotencyKey
            );

            return TransactionResult.replayed(TransactionResponse.from(transaction));
        }

        account.debit(request.amount());

        WalletTransaction transaction = WalletTransaction.create(
                account,
                TransactionDirection.DEBIT,
                request.amount(),
                request.reference(),
                idempotencyKey
        );

        return TransactionResult.created(TransactionResponse.from(
                walletTransactionRepository.save(transaction)
        ));
    }

    @Transactional
    public Page<TransactionResponse> getTransactions(UUID accountId, Pageable pageable) {
        if (!accountRepository.existsById(accountId)) {
            throw new AccountNotFoundException(accountId);
        }

        return walletTransactionRepository
                .findByAccountIdOrderByCreatedAtDesc(accountId, pageable)
                .map(TransactionResponse::from);
    }

    private void validateIdempotentReplay(
        WalletTransaction existing,
        TransactionDirection expectedDirection,
        BalanceChangeRequest request,
        UUID idempotencyKey
    ) {
        boolean sameDirection = existing.getDirection() == expectedDirection;
        boolean sameAmount = existing.getAmount().compareTo(request.amount()) == 0;
        boolean sameReference = existing.getReference().equals(request.reference());
    
        if (!sameDirection || !sameAmount || !sameReference)
            throw new IdempotencyConflictException(idempotencyKey);
    }
}
