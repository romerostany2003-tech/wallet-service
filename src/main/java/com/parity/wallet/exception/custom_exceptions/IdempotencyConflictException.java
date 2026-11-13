package com.parity.wallet.exception.custom_exceptions;

import java.util.UUID;

public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(UUID idempotencyKey) {
        super("Idempotency key was already used for a different request: " + idempotencyKey);
    }
}