package com.parity.wallet.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.parity.wallet.enums.TransactionDirection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "wallet_transactions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WalletTransaction {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID accountId;

    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private UUID idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionDirection direction;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal resultingBalance;

    @Column(nullable = false)
    private String reference;

    @Column(nullable = false)
    private Instant createdAt;

    public static WalletTransaction create(
        Account account,
        TransactionDirection direction,
        BigDecimal amount,
        String reference,
        UUID idempotencyKey
    ) {

        WalletTransaction tx = new WalletTransaction();

        tx.id = UUID.randomUUID();
        tx.accountId = account.getId();
        tx.direction = direction;
        tx.amount = amount;
        tx.resultingBalance = account.getBalance();
        tx.reference = reference;
        tx.idempotencyKey = idempotencyKey;
        tx.createdAt = Instant.now();

        return tx;
    }
}