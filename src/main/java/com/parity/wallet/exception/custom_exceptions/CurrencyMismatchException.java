package com.parity.wallet.exception.custom_exceptions;

import com.parity.wallet.enums.CurrencyCode;

public class CurrencyMismatchException extends RuntimeException {

    public CurrencyMismatchException(CurrencyCode accountCurrency, CurrencyCode requestedCurrency) {
        super("Currency mismatch: account currency is " + accountCurrency
                + " but request currency is " + requestedCurrency);
    }
}
