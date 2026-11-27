package com.parity.wallet.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;
import com.parity.wallet.enums.TransactionDirection;

class WalletTransactionTest {

    @Test
    void create_shouldGenerateTransactionId() {
        WalletTransaction transaction = createTransaction(accountWithId());

        assertNotNull(transaction.getId());
    }

    @Test
    void create_shouldGenerateDifferentIdsForDifferentTransactions() {
        Account account = accountWithId();

        WalletTransaction first = createTransaction(account);
        WalletTransaction second = createTransaction(account);

        assertNotEquals(first.getId(), second.getId());
    }

    @Test
    void create_shouldCopyAccountId() {
        UUID accountId = UUID.randomUUID();
        Account account = accountWithId(accountId);

        WalletTransaction transaction = createTransaction(account);

        assertEquals(accountId, transaction.getAccountId());
    }

    @Test
    void create_shouldStoreDirection() {
        Account account = accountWithId();

        WalletTransaction transaction = WalletTransaction.create(
                account,
                TransactionDirection.DEBIT,
                new BigDecimal("25.00"),
                "Purchase",
                UUID.randomUUID()
        );

        assertEquals(TransactionDirection.DEBIT, transaction.getDirection());
    }

    @Test
    void create_shouldStoreAmount() {
        Account account = accountWithId();

        WalletTransaction transaction = WalletTransaction.create(
                account,
                TransactionDirection.CREDIT,
                new BigDecimal("25.50"),
                "Deposit",
                UUID.randomUUID()
        );

        assertBigDecimalEquals("25.50", transaction.getAmount());
    }

    @Test
    void create_shouldStoreReference() {
        Account account = accountWithId();

        WalletTransaction transaction = WalletTransaction.create(
                account,
                TransactionDirection.CREDIT,
                new BigDecimal("25.00"),
                "Order-123",
                UUID.randomUUID()
        );

        assertEquals("Order-123", transaction.getReference());
    }

    @Test
    void create_shouldStoreIdempotencyKey() {
        Account account = accountWithId();
        UUID idempotencyKey = UUID.randomUUID();

        WalletTransaction transaction = WalletTransaction.create(
                account,
                TransactionDirection.CREDIT,
                new BigDecimal("25.00"),
                "Deposit",
                idempotencyKey
        );

        assertEquals(idempotencyKey, transaction.getIdempotencyKey());
    }

    @Test
    void create_shouldSetCreationTimestamp() {
        Account account = accountWithId();
        Instant beforeCreation = Instant.now();

        WalletTransaction transaction = createTransaction(account);

        Instant afterCreation = Instant.now();
        assertNotNull(transaction.getCreatedAt());
        assertFalse(transaction.getCreatedAt().isBefore(beforeCreation));
        assertFalse(transaction.getCreatedAt().isAfter(afterCreation));
    }

    @Test
    void create_shouldCaptureBalanceAfterCredit() {
        Account account = accountWithId();
        account.credit(new BigDecimal("100.00"));

        WalletTransaction transaction = WalletTransaction.create(
                account,
                TransactionDirection.CREDIT,
                new BigDecimal("100.00"),
                "Deposit",
                UUID.randomUUID()
        );

        assertBigDecimalEquals("100.00", transaction.getResultingBalance());
    }

    @Test
    void create_shouldCaptureBalanceAfterDebit() {
        Account account = accountWithId();
        account.credit(new BigDecimal("100.00"));
        account.debit(new BigDecimal("30.00"));

        WalletTransaction transaction = WalletTransaction.create(
                account,
                TransactionDirection.DEBIT,
                new BigDecimal("30.00"),
                "Purchase",
                UUID.randomUUID()
        );

        assertBigDecimalEquals("70.00", transaction.getResultingBalance());
    }

    @Test
    void create_shouldKeepBalanceSnapshotWhenAccountBalanceChangesLater() {
        Account account = accountWithId();
        account.credit(new BigDecimal("100.00"));

        WalletTransaction transaction = WalletTransaction.create(
                account,
                TransactionDirection.CREDIT,
                new BigDecimal("100.00"),
                "Initial deposit",
                UUID.randomUUID()
        );

        account.credit(new BigDecimal("25.00"));

        assertBigDecimalEquals("100.00", transaction.getResultingBalance());
        assertBigDecimalEquals("125.00", account.getBalance());
    }

    private WalletTransaction createTransaction(Account account) {
        return WalletTransaction.create(
                account,
                TransactionDirection.CREDIT,
                new BigDecimal("25.00"),
                "Deposit",
                UUID.randomUUID()
        );
    }

    private Account accountWithId() {
        return accountWithId(UUID.randomUUID());
    }

    private Account accountWithId(UUID accountId) {
        Account account = Account.create(
                UUID.randomUUID(),
                OwnerType.CUSTOMER,
                AccountType.WALLET,
                CurrencyCode.INR
        );
        ReflectionTestUtils.setField(account, "id", accountId);
        return account;
    }

    private void assertBigDecimalEquals(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
