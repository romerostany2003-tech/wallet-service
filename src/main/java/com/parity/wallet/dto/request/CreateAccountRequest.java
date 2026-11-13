package com.parity.wallet.dto.request;

import java.util.UUID;

import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;

import jakarta.validation.constraints.NotNull;

public record CreateAccountRequest(
        @NotNull(message = "Owner ID is required") UUID ownerId,
        @NotNull(message = "Owner type is required") OwnerType ownerType,
        @NotNull(message = "Account type is required") AccountType accountType,
        @NotNull(message = "Currency is required") CurrencyCode currency
) { }