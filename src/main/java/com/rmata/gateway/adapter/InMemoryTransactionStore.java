package com.rmata.gateway.adapter;

import com.rmata.gateway.model.OutboxEvent;
import com.rmata.gateway.model.TransactionResponse;
import com.rmata.gateway.port.TransactionStore;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

// In-memory store mirroring the PostgreSQL/MySQL transactional outbox contract.
@Repository
public class InMemoryTransactionStore implements TransactionStore {

    private final ConcurrentHashMap<String, TransactionResponse> transactions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, OutboxEvent> outbox = new ConcurrentHashMap<>();

    @Override
    public void saveTransactionAndOutbox(TransactionResponse tx, OutboxEvent event) {
        transactions.put(tx.transactionId(), tx);
        outbox.put(event.eventId(), event);
    }

    @Override
    public Optional<TransactionResponse> findById(String transactionId) {
        return Optional.ofNullable(transactions.get(transactionId));
    }

    @Override
    public List<OutboxEvent> findPendingOutboxEvents() {
        return outbox.values().stream()
                .filter(e -> e.status() == OutboxEvent.OutboxStatus.PENDING)
                .toList();
    }

    @Override
    public void updateOutboxEvent(OutboxEvent event) {
        outbox.put(event.eventId(), event);
    }

    @Override
    public void clear() {
        transactions.clear();
        outbox.clear();
    }
}
