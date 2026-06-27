package com.ledger.account.controller;

import com.ledger.account.model.AccountDtos;
import com.ledger.account.service.AccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST Controller for the Account Service.
 *
 * This service is INTERNAL — only the Gateway should call it.
 * It is NOT exposed to external clients (in production, you'd put it
 * behind a firewall or in a private network).
 *
 * Notice how we read the X-Trace-Id header and log it.
 * This is DISTRIBUTED TRACING — we can follow one request across both services.
 */
@RestController
public class AccountController {

    private static final Logger log = LoggerFactory.getLogger(AccountController.class);

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    // ── POST /accounts/{accountId}/transactions ────────────────────────────────

    @PostMapping("/accounts/{accountId}/transactions")
    public ResponseEntity<?> applyTransaction(
            @PathVariable String accountId,
            @RequestBody AccountDtos.TransactionRequest request,
            @RequestHeader(value = "X-Trace-Id", required = false) String traceId) {

        // Store the trace ID from the Gateway header on the request object
        request.traceId = traceId;

        log.info("Received transaction request accountId={} eventId={} traceId={}",
                accountId, request.eventId, traceId);

        accountService.applyTransaction(accountId, request);

        return ResponseEntity.ok(Map.of(
                "message", "Transaction applied",
                "accountId", accountId,
                "traceId", traceId != null ? traceId : "none"
        ));
    }

    // ── GET /accounts/{accountId}/balance ─────────────────────────────────────

    @GetMapping("/accounts/{accountId}/balance")
    public ResponseEntity<?> getBalance(
            @PathVariable String accountId,
            @RequestHeader(value = "X-Trace-Id", required = false) String traceId) {

        log.info("Balance query accountId={} traceId={}", accountId, traceId);

        try {
            AccountDtos.BalanceResponse balance = accountService.getBalance(accountId);
            return ResponseEntity.ok(balance);
        } catch (AccountService.AccountNotFoundException ex) {
            return ResponseEntity.notFound().build();
        }
    }

    // ── GET /accounts/{accountId} ──────────────────────────────────────────────

    @GetMapping("/accounts/{accountId}")
    public ResponseEntity<?> getAccountDetails(
            @PathVariable String accountId,
            @RequestHeader(value = "X-Trace-Id", required = false) String traceId) {

        log.info("Account details query accountId={} traceId={}", accountId, traceId);

        try {
            AccountDtos.AccountDetailsResponse details = accountService.getAccountDetails(accountId);
            return ResponseEntity.ok(details);
        } catch (AccountService.AccountNotFoundException ex) {
            return ResponseEntity.notFound().build();
        }
    }

    // ── GET /health ────────────────────────────────────────────────────────────

    @GetMapping("/health")
    public ResponseEntity<?> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "account-service"
        ));
    }
}
