package com.parity.wallet.controller;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import com.parity.wallet.dto.response.TransactionResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.parity.wallet.dto.request.BalanceChangeRequest;
import com.parity.wallet.dto.request.CreateAccountRequest;
import com.parity.wallet.dto.response.AccountResponse;
import com.parity.wallet.service.AccountService;
import com.parity.wallet.service.TransactionResult;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accountService.createAccount(request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AccountResponse> get(@PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.OK).body(accountService.getAccount(id));
    }

    @PostMapping("/{id}/credit")
    public ResponseEntity<TransactionResponse> credit(
        @PathVariable UUID id, 
        @RequestHeader("Idempotency-Key") UUID idempotencyKey,
        @Valid @RequestBody BalanceChangeRequest request
    ) {
        TransactionResult result = accountService.credit(id, request, idempotencyKey);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.transaction());
    }

    @PostMapping("/{id}/debit")
    public ResponseEntity<TransactionResponse> debit(
        @PathVariable UUID id,
        @RequestHeader("Idempotency-Key") UUID idempotencyKey,
        @Valid @RequestBody BalanceChangeRequest request
    ) {
        TransactionResult result = accountService.debit(id, request, idempotencyKey);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.transaction());
    }
    
    @GetMapping("/{id}/transactions")
    public ResponseEntity<Page<TransactionResponse>> getTransactions(@PathVariable UUID id, @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.status(HttpStatus.OK).body(accountService.getTransactions(id, pageable));
    }
}
