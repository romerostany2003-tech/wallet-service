package com.parity.wallet.dto.response;

import java.time.LocalDateTime;

public record ErrorResponse(    
    String message,
    int statusCode,
    LocalDateTime timestamp
) {}