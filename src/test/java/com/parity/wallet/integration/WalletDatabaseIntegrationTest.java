package com.parity.wallet.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.parity.wallet.dto.request.BalanceChangeRequest;
import com.parity.wallet.dto.response.TransactionResponse;
import com.parity.wallet.entity.Account;
import com.parity.wallet.entity.WalletTransaction;
import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;
import com.parity.wallet.enums.TransactionDirection;
import com.parity.wallet.exception.custom_exceptions.InsufficientFundsException;
import com.parity.wallet.repository.AccountRepository;
import com.parity.wallet.repository.WalletTransactionRepository;
import com.parity.wallet.service.AccountService;
import com.parity.wallet.service.TransactionResult;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class WalletDatabaseIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withDatabaseName("wallet_test")
            .withUsername("wallet")
            .withPassword("wallet");

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private WalletTransactionRepository walletTransactionRepository;

    @Autowired
    private AccountService accountService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void migrations_shouldCreateWalletTables() {
        Integer accountTableCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'accounts'
                """,
                Integer.class
        );
        Integer transactionTableCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'wallet_transactions'
                """,
                Integer.class
        );

        assertEquals(1, accountTableCount);
        assertEquals(1, transactionTableCount);
    }

    @Test
    void accountBusinessIdentity_shouldBeUnique() {
        UUID ownerId = UUID.randomUUID();
        accountRepository.saveAndFlush(account(ownerId, CurrencyCode.INR));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> accountRepository.saveAndFlush(account(ownerId, CurrencyCode.INR))
        );
    }

    @Test
    void idempotencyKey_shouldBeUniqueWithinAnAccount() {
        Account account = accountRepository.saveAndFlush(account(UUID.randomUUID(), CurrencyCode.INR));
        UUID idempotencyKey = UUID.randomUUID();
        account.credit(new BigDecimal("10.00"));
        walletTransactionRepository.saveAndFlush(transaction(
                account, TransactionDirection.CREDIT, "10.00", "First", idempotencyKey
        ));

        WalletTransaction duplicate = transaction(
                account, TransactionDirection.CREDIT, "10.00", "Duplicate", idempotencyKey
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> walletTransactionRepository.saveAndFlush(duplicate)
        );
    }

    @Test
    void sameIdempotencyKey_shouldBeAllowedForDifferentAccounts() {
        Account firstAccount = accountRepository.saveAndFlush(account(UUID.randomUUID(), CurrencyCode.INR));
        Account secondAccount = accountRepository.saveAndFlush(account(UUID.randomUUID(), CurrencyCode.INR));
        UUID idempotencyKey = UUID.randomUUID();

        WalletTransaction first = walletTransactionRepository.saveAndFlush(transaction(
                firstAccount, TransactionDirection.CREDIT, "10.00", "First", idempotencyKey
        ));
        WalletTransaction second = walletTransactionRepository.saveAndFlush(transaction(
                secondAccount, TransactionDirection.CREDIT, "10.00", "Second", idempotencyKey
        ));

        assertEquals(idempotencyKey, first.getIdempotencyKey());
        assertEquals(idempotencyKey, second.getIdempotencyKey());
    }

    @Test
    void transactionHistory_shouldBeOrderedNewestFirst() {
        Account account = accountRepository.saveAndFlush(account(UUID.randomUUID(), CurrencyCode.INR));
        WalletTransaction older = transaction(
                account, TransactionDirection.CREDIT, "10.00", "Older", UUID.randomUUID()
        );
        WalletTransaction newer = transaction(
                account, TransactionDirection.CREDIT, "20.00", "Newer", UUID.randomUUID()
        );
        ReflectionTestUtils.setField(older, "createdAt", Instant.parse("2026-01-01T10:00:00Z"));
        ReflectionTestUtils.setField(newer, "createdAt", Instant.parse("2026-01-01T11:00:00Z"));
        walletTransactionRepository.saveAndFlush(older);
        walletTransactionRepository.saveAndFlush(newer);

        Page<WalletTransaction> result = walletTransactionRepository
                .findByAccountIdOrderByCreatedAtDesc(account.getId(), PageRequest.of(0, 10));

        assertEquals(List.of(newer.getId(), older.getId()),
                result.getContent().stream().map(WalletTransaction::getId).toList());
    }

    @Test
    void walletTransaction_shouldNotBeUpdatable() {
        Account account = accountRepository.saveAndFlush(account(UUID.randomUUID(), CurrencyCode.INR));
        WalletTransaction transaction = walletTransactionRepository.saveAndFlush(transaction(
                account, TransactionDirection.CREDIT, "10.00", "Original", UUID.randomUUID()
        ));

        assertThrows(
                DataAccessException.class,
                () -> jdbcTemplate.update(
                        "UPDATE wallet_transactions SET reference = ? WHERE id = UUID_TO_BIN(?)",
                        "Changed",
                        transaction.getId().toString()
                )
        );
    }

    @Test
    void walletTransaction_shouldNotBeDeletable() {
        Account account = accountRepository.saveAndFlush(account(UUID.randomUUID(), CurrencyCode.INR));
        WalletTransaction transaction = walletTransactionRepository.saveAndFlush(transaction(
                account, TransactionDirection.CREDIT, "10.00", "Original", UUID.randomUUID()
        ));

        assertThrows(
                DataAccessException.class,
                () -> jdbcTemplate.update(
                        "DELETE FROM wallet_transactions WHERE id = UUID_TO_BIN(?)",
                        transaction.getId().toString()
                )
        );
    }

    @Test
    void accountBalance_shouldNotBeNegativeAtDatabaseLevel() {
        Account account = accountRepository.saveAndFlush(account(UUID.randomUUID(), CurrencyCode.INR));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        "UPDATE accounts SET balance = -1 WHERE id = UUID_TO_BIN(?)",
                        account.getId().toString()
                )
        );
    }

    @Test
    void concurrentCredits_shouldNotLoseBalanceUpdates() throws Exception {
        Account account = accountRepository.saveAndFlush(account(UUID.randomUUID(), CurrencyCode.INR));

        List<TransactionResult> results = runConcurrently(
                () -> accountService.credit(
                        account.getId(), request("10.00", "Credit A"), UUID.randomUUID()
                ),
                () -> accountService.credit(
                        account.getId(), request("15.00", "Credit B"), UUID.randomUUID()
                )
        );

        Account reloaded = accountRepository.findById(account.getId()).orElseThrow();
        assertBigDecimalEquals("25.00", reloaded.getBalance());
        assertTrue(results.stream().allMatch(TransactionResult::created));
        assertEquals(2, accountService.getTransactions(account.getId(), PageRequest.of(0, 10))
                .getTotalElements());
    }

    @Test
    void concurrentRequestsWithSameIdempotencyKey_shouldCreateOneTransaction() throws Exception {
        Account account = accountRepository.saveAndFlush(account(UUID.randomUUID(), CurrencyCode.INR));
        UUID idempotencyKey = UUID.randomUUID();

        List<TransactionResult> results = runConcurrently(
                () -> accountService.credit(
                        account.getId(), request("25.00", "Deposit"), idempotencyKey
                ),
                () -> accountService.credit(
                        account.getId(), request("25.00", "Deposit"), idempotencyKey
                )
        );

        Account reloaded = accountRepository.findById(account.getId()).orElseThrow();
        assertBigDecimalEquals("25.00", reloaded.getBalance());
        assertEquals(1, results.stream().filter(TransactionResult::created).count());
        assertEquals(1, results.stream().filter(result -> !result.created()).count());
        assertEquals(1, accountService.getTransactions(account.getId(), PageRequest.of(0, 10))
                .getTotalElements());
    }

    @Test
    void concurrentDebits_shouldNotMakeBalanceNegative() throws Exception {
        Account account = account(UUID.randomUUID(), CurrencyCode.INR);
        account.credit(new BigDecimal("100.00"));
        account = accountRepository.saveAndFlush(account);
        UUID accountId = account.getId();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            List<Future<TransactionResult>> futures = List.of(
                    executor.submit(() -> {
                        start.await();
                        return accountService.debit(
                                accountId, request("80.00", "Debit A"), UUID.randomUUID()
                        );
                    }),
                    executor.submit(() -> {
                        start.await();
                        return accountService.debit(
                                accountId, request("80.00", "Debit B"), UUID.randomUUID()
                        );
                    })
            );
            start.countDown();

            int successfulDebits = 0;
            int rejectedDebits = 0;
            for (Future<TransactionResult> future : futures) {
                try {
                    future.get(20, TimeUnit.SECONDS);
                    successfulDebits++;
                } catch (ExecutionException exception) {
                    assertInstanceOf(InsufficientFundsException.class, exception.getCause());
                    rejectedDebits++;
                }
            }

            assertEquals(1, successfulDebits);
            assertEquals(1, rejectedDebits);
        } finally {
            executor.shutdownNow();
        }

        Account reloaded = accountRepository.findById(accountId).orElseThrow();
        assertBigDecimalEquals("20.00", reloaded.getBalance());
        Page<TransactionResponse> transactions = accountService.getTransactions(
                accountId, PageRequest.of(0, 10)
        );
        assertEquals(1, transactions.getTotalElements());
        assertFalse(transactions.isEmpty());
    }

    private List<TransactionResult> runConcurrently(
            ThrowingTransaction firstOperation,
            ThrowingTransaction secondOperation
    ) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<TransactionResult> first = executor.submit(() -> {
                start.await();
                return firstOperation.run();
            });
            Future<TransactionResult> second = executor.submit(() -> {
                start.await();
                return secondOperation.run();
            });
            start.countDown();
            return List.of(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS)
            );
        } finally {
            executor.shutdownNow();
        }
    }

    private Account account(UUID ownerId, CurrencyCode currency) {
        return Account.create(ownerId, OwnerType.CUSTOMER, AccountType.WALLET, currency);
    }

    private BalanceChangeRequest request(String amount, String reference) {
        return new BalanceChangeRequest(new BigDecimal(amount), CurrencyCode.INR, reference);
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

    @FunctionalInterface
    private interface ThrowingTransaction {
        TransactionResult run() throws Exception;
    }
}
