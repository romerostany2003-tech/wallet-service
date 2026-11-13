package com.parity.wallet.dto.request;

import java.math.BigDecimal;

import com.parity.wallet.enums.CurrencyCode;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record BalanceChangeRequest(

        @NotNull
        @Positive
        @Digits(integer = 15, fraction = 4)
        BigDecimal amount,

        @NotNull
        CurrencyCode currency,

        @NotBlank
        @Size(max = 255)
        String reference
) {}