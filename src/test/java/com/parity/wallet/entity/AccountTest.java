package com.parity.wallet.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.parity.wallet.enums.AccountStatus;
import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;
import com.parity.wallet.exception.custom_exceptions.InactiveAccountException;
import com.parity.wallet.exception.custom_exceptions.InsufficientFundsException;

class AccountTest {

    @Test
    void create_shouldInitializeAccountWithZeroBalance() {
        Account account = createAccount();

        assertEquals(0, BigDecimal.ZERO.compareTo(account.getBalance()));
    }

    @Test
    void create_shouldInitializeAccountAsActive() {
        Account account = createAccount();

        assertEquals(AccountStatus.ACTIVE, account.getStatus());
    }

    @Test
    void credit_shouldIncreaseBalance() {
        Account account = createAccount();

        account.credit(new BigDecimal("100.00"));

        assertBalanceEquals("100.00", account);
    }

    @Test
    void credit_shouldAccumulateMultipleCredits() {
        Account account = createAccount();

        account.credit(new BigDecimal("100.00"));
        account.credit(new BigDecimal("25.50"));

        assertBalanceEquals("125.50", account);
    }

    @Test
    void credit_shouldRejectZeroAmount() {
        Account account = createAccount();

        assertThrows(IllegalArgumentException.class, () -> account.credit(BigDecimal.ZERO));
        assertBalanceEquals("0", account);
    }

    @Test
    void credit_shouldRejectNegativeAmount() {
        Account account = createAccount();

        assertThrows(IllegalArgumentException.class, () -> account.credit(new BigDecimal("-1.00")));
        assertBalanceEquals("0", account);
    }

    @Test
    void credit_shouldRejectNullAmount() {
        Account account = createAccount();

        assertThrows(IllegalArgumentException.class, () -> account.credit(null));
        assertBalanceEquals("0", account);
    }

    @Test
    void credit_shouldRejectSuspendedAccount() {
        Account account = createAccount();
        account.suspend();

        assertThrows(InactiveAccountException.class, () -> account.credit(new BigDecimal("10.00")));
        assertBalanceEquals("0", account);
    }

    @Test
    void credit_shouldRejectClosedAccount() {
        Account account = createAccount();
        account.close();

        assertThrows(InactiveAccountException.class, () -> account.credit(new BigDecimal("10.00")));
        assertBalanceEquals("0", account);
    }

    @Test
    void debit_shouldDecreaseBalance() {
        Account account = accountWithBalance("100.00");

        account.debit(new BigDecimal("30.00"));

        assertBalanceEquals("70.00", account);
    }

    @Test
    void debit_shouldAllowEntireBalanceToBeWithdrawn() {
        Account account = accountWithBalance("100.00");

        account.debit(new BigDecimal("100.00"));

        assertBalanceEquals("0", account);
    }

    @Test
    void debit_shouldThrowWhenFundsAreInsufficient() {
        Account account = accountWithBalance("50.00");

        assertThrows(
                InsufficientFundsException.class,
                () -> account.debit(new BigDecimal("50.01"))
        );
    }

    @Test
    void debit_shouldNotChangeBalanceWhenFundsAreInsufficient() {
        Account account = accountWithBalance("50.00");

        assertThrows(
                InsufficientFundsException.class,
                () -> account.debit(new BigDecimal("60.00"))
        );

        assertBalanceEquals("50.00", account);
    }

    @Test
    void debit_shouldRejectZeroAmount() {
        Account account = accountWithBalance("50.00");

        assertThrows(IllegalArgumentException.class, () -> account.debit(BigDecimal.ZERO));
        assertBalanceEquals("50.00", account);
    }

    @Test
    void debit_shouldRejectNegativeAmount() {
        Account account = accountWithBalance("50.00");

        assertThrows(IllegalArgumentException.class, () -> account.debit(new BigDecimal("-1.00")));
        assertBalanceEquals("50.00", account);
    }

    @Test
    void debit_shouldRejectNullAmount() {
        Account account = accountWithBalance("50.00");

        assertThrows(IllegalArgumentException.class, () -> account.debit(null));
        assertBalanceEquals("50.00", account);
    }

    @Test
    void debit_shouldRejectSuspendedAccount() {
        Account account = accountWithBalance("50.00");
        account.suspend();

        assertThrows(InactiveAccountException.class, () -> account.debit(new BigDecimal("10.00")));
        assertBalanceEquals("50.00", account);
    }

    @Test
    void debit_shouldRejectClosedAccount() {
        Account account = accountWithBalance("50.00");
        account.close();

        assertThrows(InactiveAccountException.class, () -> account.debit(new BigDecimal("10.00")));
        assertBalanceEquals("50.00", account);
    }

    private Account createAccount() {
        return Account.create(
                UUID.randomUUID(),
                OwnerType.CUSTOMER,
                AccountType.WALLET,
                CurrencyCode.INR
        );
    }

    private Account accountWithBalance(String balance) {
        Account account = createAccount();
        account.credit(new BigDecimal(balance));
        return account;
    }

    private void assertBalanceEquals(String expected, Account account) {
        assertEquals(0, new BigDecimal(expected).compareTo(account.getBalance()));
    }
}