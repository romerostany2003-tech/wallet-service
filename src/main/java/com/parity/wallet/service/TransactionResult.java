package com.parity.wallet.service;

import com.parity.wallet.dto.response.TransactionResponse;

public record TransactionResult(
        TransactionResponse transaction,
        boolean created
) {
    public static TransactionResult created(TransactionResponse transaction) {
        return new TransactionResult(transaction, true);
    }

    public static TransactionResult replayed(TransactionResponse transaction) {
        return new TransactionResult(transaction, false);
    }
}
