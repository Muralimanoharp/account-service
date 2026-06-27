package com.ledger.account.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A record of every transaction applied to an account.
 * This is separate from the Gateway's EventRecord — the Account Service
 * keeps its OWN copy of transactions for balance computation.
 *
 * KEY POINT: We store eventTimestamp (original time) so that even if events
 * arrive out of order, we can always recompute the correct balance.
 */
@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String eventId;       // Matches the Gateway's eventId — used for idempotency
    private String accountId;
    private String type;          // "CREDIT" or "DEBIT"
    private BigDecimal amount;
    private String currency;
    private Instant eventTimestamp;  // ORIGINAL time the event occurred
    private Instant processedAt;     // When Account Service received it

    public Transaction() {}

    // Getters and Setters
    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public String getAccountId() { return accountId; }
    public void setAccountId(String accountId) { this.accountId = accountId; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public Instant getEventTimestamp() { return eventTimestamp; }
    public void setEventTimestamp(Instant eventTimestamp) { this.eventTimestamp = eventTimestamp; }
    public Instant getProcessedAt() { return processedAt; }
    public void setProcessedAt(Instant processedAt) { this.processedAt = processedAt; }
}
