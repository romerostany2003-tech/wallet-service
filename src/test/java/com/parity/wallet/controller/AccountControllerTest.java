package com.parity.wallet.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.parity.wallet.dto.request.BalanceChangeRequest;
import com.parity.wallet.dto.request.CreateAccountRequest;
import com.parity.wallet.dto.response.AccountResponse;
import com.parity.wallet.dto.response.TransactionResponse;
import com.parity.wallet.enums.AccountStatus;
import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;
import com.parity.wallet.enums.TransactionDirection;
import com.parity.wallet.exception.custom_exceptions.AccountAlreadyExistsException;
import com.parity.wallet.exception.custom_exceptions.AccountNotFoundException;
import com.parity.wallet.exception.custom_exceptions.CurrencyMismatchException;
import com.parity.wallet.exception.custom_exceptions.IdempotencyConflictException;
import com.parity.wallet.service.AccountService;
import com.parity.wallet.service.TransactionResult;

@WebMvcTest(AccountController.class)
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    @Test
    void create_shouldReturnCreatedAccountWith201() throws Exception {
        UUID ownerId = UUID.randomUUID();
        AccountResponse response = accountResponse(ownerId);
        when(accountService.createAccount(any(CreateAccountRequest.class))).thenReturn(response);

        mockMvc.perform(post("/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createAccountJson(ownerId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountId").value(response.accountId().toString()))
                .andExpect(jsonPath("$.ownerId").value(ownerId.toString()))
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void get_shouldReturnAccountWith200() throws Exception {
        AccountResponse response = accountResponse(UUID.randomUUID());
        when(accountService.getAccount(response.accountId())).thenReturn(response);

        mockMvc.perform(get("/accounts/{id}", response.accountId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(response.accountId().toString()))
                .andExpect(jsonPath("$.currency").value("INR"));
    }

    @Test
    void credit_shouldReturn201ForNewTransaction() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();
        TransactionResponse response = transactionResponse(accountId, TransactionDirection.CREDIT);
        when(accountService.credit(
                eq(accountId), any(BalanceChangeRequest.class), eq(idempotencyKey)
        )).thenReturn(TransactionResult.created(response));

        mockMvc.perform(post("/accounts/{id}/credit", accountId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "INR", "Deposit")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transactionId").value(response.transactionId().toString()))
                .andExpect(jsonPath("$.direction").value("CREDIT"));
    }

    @Test
    void credit_shouldReturn200ForIdempotentReplay() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();
        TransactionResponse response = transactionResponse(accountId, TransactionDirection.CREDIT);
        when(accountService.credit(
                eq(accountId), any(BalanceChangeRequest.class), eq(idempotencyKey)
        )).thenReturn(TransactionResult.replayed(response));

        mockMvc.perform(post("/accounts/{id}/credit", accountId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "INR", "Deposit")))
                .andExpect(status().isOk());
    }

    @Test
    void debit_shouldReturn201ForNewTransaction() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();
        TransactionResponse response = transactionResponse(accountId, TransactionDirection.DEBIT);
        when(accountService.debit(
                eq(accountId), any(BalanceChangeRequest.class), eq(idempotencyKey)
        )).thenReturn(TransactionResult.created(response));

        mockMvc.perform(post("/accounts/{id}/debit", accountId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "INR", "Purchase")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.direction").value("DEBIT"));
    }

    @Test
    void debit_shouldReturn200ForIdempotentReplay() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();
        TransactionResponse response = transactionResponse(accountId, TransactionDirection.DEBIT);
        when(accountService.debit(
                eq(accountId), any(BalanceChangeRequest.class), eq(idempotencyKey)
        )).thenReturn(TransactionResult.replayed(response));

        mockMvc.perform(post("/accounts/{id}/debit", accountId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "INR", "Purchase")))
                .andExpect(status().isOk());
    }

    @Test
    void getTransactions_shouldPassPaginationAndReturnPage() throws Exception {
        UUID accountId = UUID.randomUUID();
        TransactionResponse transaction = transactionResponse(accountId, TransactionDirection.CREDIT);
        when(accountService.getTransactions(eq(accountId), any()))
                .thenReturn(new PageImpl<>(List.of(transaction), PageRequest.of(1, 5), 8));

        mockMvc.perform(get("/accounts/{id}/transactions", accountId)
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].transactionId")
                        .value(transaction.transactionId().toString()))
                .andExpect(jsonPath("$.totalElements").value(6));

        verify(accountService).getTransactions(eq(accountId), any());
    }

    @Test
    void credit_shouldReturn400WhenIdempotencyKeyIsMissing() throws Exception {
        mockMvc.perform(post("/accounts/{id}/credit", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "INR", "Deposit")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void credit_shouldReturn400WhenIdempotencyKeyIsMalformed() throws Exception {
        mockMvc.perform(post("/accounts/{id}/credit", UUID.randomUUID())
                        .header("Idempotency-Key", "not-a-uuid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "INR", "Deposit")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void credit_shouldReturn400ForZeroAmount() throws Exception {
        mockMvc.perform(post("/accounts/{id}/credit", UUID.randomUUID())
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("0", "INR", "Deposit")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.statusCode").value(400));
    }

    @Test
    void debit_shouldReturn400ForBlankReference() throws Exception {
        mockMvc.perform(post("/accounts/{id}/debit", UUID.randomUUID())
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "INR", " ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.statusCode").value(400));
    }

    @Test
    void credit_shouldReturn400ForReferenceLongerThan255Characters() throws Exception {
        String reference = "x".repeat(256);

        mockMvc.perform(post("/accounts/{id}/credit", UUID.randomUUID())
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "INR", reference)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void get_shouldReturn404WhenAccountDoesNotExist() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(accountService.getAccount(accountId)).thenThrow(new AccountNotFoundException(accountId));

        mockMvc.perform(get("/accounts/{id}", accountId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404))
                .andExpect(jsonPath("$.message").value("Account not found: " + accountId));
    }

    @Test
    void credit_shouldReturn409ForCurrencyMismatch() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();
        when(accountService.credit(
                eq(accountId), any(BalanceChangeRequest.class), eq(idempotencyKey)
        )).thenThrow(new CurrencyMismatchException(CurrencyCode.INR, CurrencyCode.USD));

        mockMvc.perform(post("/accounts/{id}/credit", accountId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "USD", "Deposit")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.statusCode").value(409));
    }

    @Test
    void debit_shouldReturn409ForIdempotencyConflict() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();
        when(accountService.debit(
                eq(accountId), any(BalanceChangeRequest.class), eq(idempotencyKey)
        )).thenThrow(new IdempotencyConflictException(idempotencyKey));

        mockMvc.perform(post("/accounts/{id}/debit", accountId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balanceChangeJson("25.00", "INR", "Purchase")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.statusCode").value(409));
    }

    @Test
    void create_shouldReturn409WhenAccountAlreadyExists() throws Exception {
        UUID ownerId = UUID.randomUUID();
        when(accountService.createAccount(any(CreateAccountRequest.class)))
                .thenThrow(new AccountAlreadyExistsException(
                        ownerId, OwnerType.CUSTOMER, AccountType.WALLET, CurrencyCode.INR
                ));

        mockMvc.perform(post("/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createAccountJson(ownerId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.statusCode").value(409));
    }

    private AccountResponse accountResponse(UUID ownerId) {
        return new AccountResponse(
                UUID.randomUUID(),
                ownerId,
                OwnerType.CUSTOMER,
                AccountType.WALLET,
                CurrencyCode.INR,
                BigDecimal.ZERO,
                AccountStatus.ACTIVE,
                Instant.parse("2026-01-01T10:00:00Z")
        );
    }

    private TransactionResponse transactionResponse(
            UUID accountId,
            TransactionDirection direction
    ) {
        return new TransactionResponse(
                UUID.randomUUID(),
                accountId,
                direction,
                new BigDecimal("25.00"),
                new BigDecimal("75.00"),
                direction == TransactionDirection.CREDIT ? "Deposit" : "Purchase",
                Instant.parse("2026-01-01T10:00:00Z")
        );
    }

    private String createAccountJson(UUID ownerId) {
        return """
                {
                  "ownerId": "%s",
                  "ownerType": "CUSTOMER",
                  "accountType": "WALLET",
                  "currency": "INR"
                }
                """.formatted(ownerId);
    }

    private String balanceChangeJson(String amount, String currency, String reference) {
        return """
                {
                  "amount": %s,
                  "currency": "%s",
                  "reference": "%s"
                }
                """.formatted(amount, currency, reference);
    }
}
