package com.parity.wallet.exception.custom_exceptions;

import java.util.UUID;

import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;

public class AccountAlreadyExistsException extends RuntimeException {

    public AccountAlreadyExistsException(
            UUID ownerId,
            OwnerType ownerType,
            AccountType accountType,
            CurrencyCode currency
    ) {
        super(
            "Account already exists for ownerId=" + ownerId
                + ", ownerType=" + ownerType
                + ", accountType=" + accountType
                + ", currency=" + currency
        );
    }
}