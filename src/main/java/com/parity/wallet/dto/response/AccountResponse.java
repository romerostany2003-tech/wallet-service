package com.parity.wallet.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.parity.wallet.entity.Account;
import com.parity.wallet.enums.AccountStatus;
import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;

public record AccountResponse(
        UUID accountId,
        UUID ownerId,
        OwnerType ownerType,
        AccountType accountType,
        CurrencyCode currency,
        BigDecimal balance,
        AccountStatus status,
        Instant createdAt
) {
    public static AccountResponse from(Account a) {
        return new AccountResponse(
                a.getId(), a.getOwnerId(), a.getOwnerType(), a.getAccountType(),
                a.getCurrency(), a.getBalance(), a.getStatus(), a.getCreatedAt());
    }
}