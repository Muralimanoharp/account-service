package com.ledger.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ledger.account.model.AccountDtos;
import com.ledger.account.model.AccountRepository;
import com.ledger.account.model.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for the Account Service.
 *
 * Tests cover:
 * - Balance computation (CREDIT/DEBIT)
 * - Idempotency (duplicate eventId ignored)
 * - Out-of-order events (balance still correct)
 * - Trace ID propagation via header
 */
@SpringBootTest
@AutoConfigureMockMvc
public class AccountServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        accountRepository.deleteAll();

        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    private AccountDtos.TransactionRequest buildTx(String eventId, String type,
                                                    double amount, String isoTime) {
        AccountDtos.TransactionRequest req = new AccountDtos.TransactionRequest();
        req.eventId = eventId;
        req.type = type;
        req.amount = BigDecimal.valueOf(amount);
        req.currency = "USD";
        req.eventTimestamp = Instant.parse(isoTime);
        return req;
    }

    // ─── TEST 1: CREDIT increases balance ─────────────────────────────────────

    @Test
    void shouldIncreaseBalance_OnCredit() throws Exception {
        AccountDtos.TransactionRequest req = buildTx("evt-1", "CREDIT", 100.0,
                "2026-05-01T10:00:00Z");

        mockMvc.perform(post("/accounts/acct-A/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Trace-Id", "trace-abc")
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/accounts/acct-A/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100.0))
                .andExpect(jsonPath("$.accountId").value("acct-A"));
    }

    // ─── TEST 2: DEBIT decreases balance ──────────────────────────────────────

    @Test
    void shouldDecreaseBalance_OnDebit() throws Exception {
        // First credit $200
        mockMvc.perform(post("/accounts/acct-B/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        buildTx("evt-B1", "CREDIT", 200.0, "2026-05-01T10:00:00Z"))));

        // Then debit $50
        mockMvc.perform(post("/accounts/acct-B/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        buildTx("evt-B2", "DEBIT", 50.0, "2026-05-01T11:00:00Z"))));

        // Balance should be 200 - 50 = 150
        mockMvc.perform(get("/accounts/acct-B/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(150.0));
    }

    // ─── TEST 3: Idempotency — same eventId submitted twice ───────────────────

    @Test
    void shouldIgnoreDuplicate_SameEventId() throws Exception {
        AccountDtos.TransactionRequest req = buildTx("evt-dup", "CREDIT", 300.0,
                "2026-05-01T10:00:00Z");
        String body = objectMapper.writeValueAsString(req);

        // First call
        mockMvc.perform(post("/accounts/acct-C/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());

        // Second call with SAME eventId — should be ignored
        mockMvc.perform(post("/accounts/acct-C/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());

        // Balance should still be 300 (not 600!)
        mockMvc.perform(get("/accounts/acct-C/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(300.0));
    }

    // ─── TEST 4: Out-of-order events ──────────────────────────────────────────

    @Test
    void shouldComputeCorrectBalance_WhenEventsArriveOutOfOrder() throws Exception {
        // Scenario: DEBIT $50 at 11am, CREDIT $200 at 10am
        // But they ARRIVE in this order: DEBIT first, CREDIT second

        // DEBIT $50 (timestamp: 11am) — arrives FIRST
        mockMvc.perform(post("/accounts/acct-D/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        buildTx("evt-D1", "DEBIT", 50.0, "2026-05-01T11:00:00Z"))));

        // CREDIT $200 (timestamp: 10am) — arrives SECOND (out of order!)
        mockMvc.perform(post("/accounts/acct-D/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        buildTx("evt-D2", "CREDIT", 200.0, "2026-05-01T10:00:00Z"))));

        // Balance should be 200 - 50 = 150 (regardless of arrival order)
        mockMvc.perform(get("/accounts/acct-D/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(150.0));
    }

    // ─── TEST 5: Trace ID propagated via header ────────────────────────────────

    @Test
    void shouldAcceptAndLog_TraceIdFromHeader() throws Exception {
        // The trace ID is in the X-Trace-Id header.
        // Account Service reads it and logs it. We verify the call succeeds.
        AccountDtos.TransactionRequest req = buildTx("evt-trace-1", "CREDIT", 100.0,
                "2026-05-01T10:00:00Z");

        mockMvc.perform(post("/accounts/acct-trace/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Trace-Id", "my-trace-12345")   // ← tracing header
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.traceId").value("my-trace-12345")); // returned in response
    }

    // ─── TEST 6: Health check ─────────────────────────────────────────────────

    @Test
    void shouldReturn200_ForHealthCheck() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("account-service"));
    }

    // ─── TEST 7: 404 for unknown account ─────────────────────────────────────

    @Test
    void shouldReturn404_ForUnknownAccount() throws Exception {
        mockMvc.perform(get("/accounts/does-not-exist/balance"))
                .andExpect(status().isNotFound());
    }
}
