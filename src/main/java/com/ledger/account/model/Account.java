package com.ledger.account.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

/**
 * Represents an account in the Account Service's own database.
 * We create accounts on-the-fly when the first transaction arrives.
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    private String accountId;

    // The running balance — always equals sum(CREDITs) - sum(DEBITs)
    private BigDecimal balance = BigDecimal.ZERO;

    public Account() {}

    public Account(String accountId) {
        this.accountId = accountId;
        this.balance = BigDecimal.ZERO;
    }

    public String getAccountId() { return accountId; }
    public void setAccountId(String accountId) { this.accountId = accountId; }

    public BigDecimal getBalance() { return balance; }
    public void setBalance(BigDecimal balance) { this.balance = balance; }
}
