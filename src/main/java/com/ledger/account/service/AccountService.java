package com.ledger.account.service;

import com.ledger.account.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Core business logic for the Account Service.
 *
 * KEY CONCEPTS handled here:
 *
 * 1. IDEMPOTENCY: If the same eventId arrives twice, we ignore the second one.
 *    This prevents double-crediting or double-debiting an account.
 *
 * 2. OUT-OF-ORDER EVENTS: Events may arrive in any order.
 *    Rather than applying a running balance as events arrive, we RECALCULATE
 *    the balance from scratch by summing all transactions.
 *    This means the balance is ALWAYS correct regardless of arrival order.
 *
 * 3. @Transactional: The @Transactional annotation means "if anything fails
 *    inside this method, rollback ALL database changes".
 *    Either EVERYTHING succeeds, or NOTHING is saved. No partial updates.
 */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    public AccountService(AccountRepository accountRepository,
                          TransactionRepository transactionRepository) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Apply a transaction to an account.
     *
     * @Transactional ensures this entire method is one atomic database operation.
     */
    @Transactional
    public void applyTransaction(String accountId, AccountDtos.TransactionRequest request) {
        log.info("Applying transaction eventId={} accountId={} type={} amount={} traceId={}",
                request.eventId, accountId, request.type, request.amount, request.traceId);

        // ── IDEMPOTENCY CHECK ────────────────────────────────────────────────
        // Has this exact event already been processed by us?
        Optional<Transaction> existing = transactionRepository.findByEventId(request.eventId);
        if (existing.isPresent()) {
            log.info("Duplicate transaction skipped eventId={} traceId={}",
                    request.eventId, request.traceId);
            return;  // Do nothing — idempotent!
        }

        // ── GET OR CREATE ACCOUNT ────────────────────────────────────────────
        // If account doesn't exist yet, create it (first transaction creates the account)
        Account account = accountRepository.findById(accountId)
                .orElseGet(() -> {
                    log.info("Creating new account accountId={} traceId={}", accountId, request.traceId);
                    return accountRepository.save(new Account(accountId));
                });

        // ── SAVE THE TRANSACTION ─────────────────────────────────────────────
        Transaction tx = new Transaction();
        tx.setEventId(request.eventId);
        tx.setAccountId(accountId);
        tx.setType(request.type);
        tx.setAmount(request.amount);
        tx.setCurrency(request.currency);
        tx.setEventTimestamp(request.eventTimestamp);  // original event time
        tx.setProcessedAt(Instant.now());
        transactionRepository.save(tx);

        // ── RECALCULATE BALANCE ──────────────────────────────────────────────
        // We recalculate from ALL transactions, not just add/subtract this one.
        // This handles out-of-order events correctly.
        //
        // Example: if DEBIT $50 arrives before CREDIT $100,
        // after both are saved, we sum: +100 -50 = $50 balance. Correct!
        BigDecimal newBalance = recalculateBalance(accountId);
        account.setBalance(newBalance);
        accountRepository.save(account);

        log.info("Balance updated accountId={} newBalance={} traceId={}",
                accountId, newBalance, request.traceId);
    }

    /**
     * Get the current balance for an account.
     */
    public AccountDtos.BalanceResponse getBalance(String accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountId));

        return new AccountDtos.BalanceResponse(accountId, account.getBalance(), "USD");
    }

    /**
     * Get account details including recent transactions.
     */
    public AccountDtos.AccountDetailsResponse getAccountDetails(String accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountId));

        List<AccountDtos.TransactionSummary> txSummaries =
                transactionRepository.findByAccountIdOrderByEventTimestampAsc(accountId)
                        .stream()
                        .map(AccountDtos.TransactionSummary::from)
                        .collect(Collectors.toList());

        AccountDtos.AccountDetailsResponse response = new AccountDtos.AccountDetailsResponse();
        response.accountId = accountId;
        response.balance = account.getBalance();
        response.recentTransactions = txSummaries;
        return response;
    }

    // ── PRIVATE HELPERS ─────────────────────────────────────────────────────────

    /**
     * Recalculate balance by summing all CREDITs and subtracting all DEBITs.
     * This is the key to handling out-of-order events correctly.
     */
    private BigDecimal recalculateBalance(String accountId) {
        List<Transaction> allTransactions =
                transactionRepository.findByAccountIdOrderByEventTimestampAsc(accountId);

        BigDecimal balance = BigDecimal.ZERO;
        for (Transaction tx : allTransactions) {
            if ("CREDIT".equals(tx.getType())) {
                balance = balance.add(tx.getAmount());
            } else if ("DEBIT".equals(tx.getType())) {
                balance = balance.subtract(tx.getAmount());
            }
        }
        return balance;
    }

    /** Thrown when a queried account doesn't exist */
    public static class AccountNotFoundException extends RuntimeException {
        public AccountNotFoundException(String message) { super(message); }
    }
}
