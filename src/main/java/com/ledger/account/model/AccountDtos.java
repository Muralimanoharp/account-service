package com.ledger.account.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * DTOs for the Account Service API.
 */
public class AccountDtos {

    // ─── What the Gateway sends to POST /accounts/{id}/transactions ──────────
    public static class TransactionRequest {
        public String eventId;
        public String type;
        public BigDecimal amount;
        public String currency;
        public Instant eventTimestamp;
        public String traceId;    // received via X-Trace-Id header
    }

    // ─── Response for GET /accounts/{id}/balance ─────────────────────────────
    public static class BalanceResponse {
        public String accountId;
        public BigDecimal balance;
        public String currency;

        public BalanceResponse(String accountId, BigDecimal balance, String currency) {
            this.accountId = accountId;
            this.balance = balance;
            this.currency = currency;
        }
    }

    // ─── Response for GET /accounts/{id} ─────────────────────────────────────
    public static class AccountDetailsResponse {
        public String accountId;
        public BigDecimal balance;
        public List<TransactionSummary> recentTransactions;
    }

    // ─── Summary of one transaction (used inside AccountDetailsResponse) ──────
    public static class TransactionSummary {
        public String eventId;
        public String type;
        public BigDecimal amount;
        public String currency;
        public Instant eventTimestamp;

        public static TransactionSummary from(Transaction t) {
            TransactionSummary s = new TransactionSummary();
            s.eventId = t.getEventId();
            s.type = t.getType();
            s.amount = t.getAmount();
            s.currency = t.getCurrency();
            s.eventTimestamp = t.getEventTimestamp();
            return s;
        }
    }
}
