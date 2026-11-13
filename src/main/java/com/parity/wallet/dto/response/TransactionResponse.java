package com.parity.wallet.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.parity.wallet.entity.WalletTransaction;
import com.parity.wallet.enums.TransactionDirection;

public record TransactionResponse(
        UUID transactionId,
        UUID accountId,
        TransactionDirection direction,
        BigDecimal amount,
        BigDecimal resultingBalance,
        String reference,
        Instant createdAt
) {
    public static TransactionResponse from(WalletTransaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getAccountId(),
                transaction.getDirection(),
                transaction.getAmount(),
                transaction.getResultingBalance(),
                transaction.getReference(),
                transaction.getCreatedAt()
        );
    }
}
