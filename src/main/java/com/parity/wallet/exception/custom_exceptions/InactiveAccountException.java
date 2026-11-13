package com.parity.wallet.exception.custom_exceptions;

import java.util.UUID;

import com.parity.wallet.enums.AccountStatus;

public class InactiveAccountException extends RuntimeException {

    public InactiveAccountException(UUID accountId, AccountStatus status) {
        super("Account " + accountId + " is not active; current status: " + status);
    }
}
