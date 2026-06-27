package com.ledger.account.model;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    /** Check if we've already processed this eventId (idempotency guard) */
    Optional<Transaction> findByEventId(String eventId);

    /** Get all transactions for an account, ordered by original event time */
    List<Transaction> findByAccountIdOrderByEventTimestampAsc(String accountId);
}
