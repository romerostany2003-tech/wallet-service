package com.parity.wallet.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.parity.wallet.enums.AccountStatus;
import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;
import com.parity.wallet.exception.custom_exceptions.InactiveAccountException;
import com.parity.wallet.exception.custom_exceptions.InsufficientFundsException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "accounts",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_account_business_identity",
            columnNames = {
                "owner_id",
                "owner_type",
                "account_type",
                "currency"
            }
        )
    }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, updatable = false)
    private OwnerType ownerType;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, updatable = false)
    private AccountType accountType;

    @Enumerated(EnumType.STRING)
    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private CurrencyCode currency;

    @Column(
            name = "balance",
            nullable = false,
            precision = 19,
            scale = 4
    )
    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private AccountStatus status;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @CreationTimestamp
    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @UpdateTimestamp
    @Column(
            name = "updated_at",
            nullable = false
    )
    private Instant updatedAt;

    private Account(
            UUID ownerId,
            OwnerType ownerType,
            AccountType accountType,
            CurrencyCode currency
    ) {
        this.ownerId = ownerId;
        this.ownerType = ownerType;
        this.accountType = accountType;
        this.currency = currency;

        this.balance = BigDecimal.ZERO;
        this.status = AccountStatus.ACTIVE;
    }

    public static Account create(
            UUID ownerId,
            OwnerType ownerType,
            AccountType accountType,
            CurrencyCode currency
    ) {
        return new Account(
                ownerId,
                ownerType,
                accountType,
                currency
        );
    }

    public void credit(BigDecimal amount) {
        requireActive();
        requirePositive(amount);
        this.balance = this.balance.add(amount);
    }
    
    public void debit(BigDecimal amount) {
        requireActive();
        requirePositive(amount);
        if (this.balance.compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient balance");
        }
        this.balance = this.balance.subtract(amount);
    }
    
    private void requireActive() {
        if (this.status != AccountStatus.ACTIVE) {
            throw new InactiveAccountException(this.id, this.status);
        }
    }
    
    private void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
    }

    public void suspend() {
        this.status = AccountStatus.SUSPENDED;
    }

    public void close() {
        this.status = AccountStatus.CLOSED;
    }
}
