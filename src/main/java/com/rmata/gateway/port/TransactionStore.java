package com.rmata.gateway.port;

import com.rmata.gateway.model.OutboxEvent;
import com.rmata.gateway.model.TransactionResponse;
import java.util.List;
import java.util.Optional;

public interface TransactionStore {

    void saveTransactionAndOutbox(TransactionResponse tx, OutboxEvent event);

    Optional<TransactionResponse> findById(String transactionId);

    List<OutboxEvent> findPendingOutboxEvents();

    void updateOutboxEvent(OutboxEvent event);

    void clear();
}
