package com.rmata.gateway.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rmata.gateway.model.OutboxEvent;
import com.rmata.gateway.model.TransactionRequest;
import com.rmata.gateway.model.TransactionResponse;
import com.rmata.gateway.port.BrokerPublisher;
import com.rmata.gateway.port.IdempotencyCache;
import com.rmata.gateway.port.TransactionStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class TransactionGatewayService {

    public static final int MAX_OUTBOX_ATTEMPTS = 3;

    public record SubmissionResult(TransactionResponse response, boolean replayed) {}

    public record RelaySummary(int published, int deadLettered, int stillPending) {}

    private final IdempotencyCache idempotencyCache;
    private final TransactionStore transactionStore;
    private final BrokerPublisher brokerPublisher;
    private final ObjectMapper objectMapper;

    public TransactionGatewayService(
            IdempotencyCache idempotencyCache,
            TransactionStore transactionStore,
            BrokerPublisher brokerPublisher,
            ObjectMapper objectMapper) {
        this.idempotencyCache = idempotencyCache;
        this.transactionStore = transactionStore;
        this.brokerPublisher = brokerPublisher;
        this.objectMapper = objectMapper;
    }

    public SubmissionResult submitTransaction(String idempotencyKey, TransactionRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header must not be blank");
        }

        String requestHash = hashRequest(request);
        Optional<IdempotencyCache.CachedEntry> existing = idempotencyCache.find(idempotencyKey);
        if (existing.isPresent()) {
            IdempotencyCache.CachedEntry cached = existing.get();
            if (!cached.requestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(
                        "Idempotency-Key already used with a different request payload");
            }
            return new SubmissionResult(cached.response(), true);
        }

        String txId = UUID.randomUUID().toString();
        Instant now = Instant.now();

        TransactionResponse initialResponse = new TransactionResponse(
                txId,
                request.externalReference(),
                request.sourceAccount(),
                request.amount(),
                request.currency(),
                "ACCEPTED",
                "PENDING",
                now);

        OutboxEvent outboxEvent = new OutboxEvent(
                UUID.randomUUID().toString(),
                txId,
                "transactions.accepted." + request.currency().toLowerCase(),
                toJson(initialResponse),
                OutboxEvent.OutboxStatus.PENDING,
                0,
                now);

        transactionStore.saveTransactionAndOutbox(initialResponse, outboxEvent);

        boolean published = brokerPublisher.publish(outboxEvent);
        String deliveryState;
        if (published) {
            transactionStore.updateOutboxEvent(
                    outboxEvent.withStatusAndAttempts(OutboxEvent.OutboxStatus.PUBLISHED, 1));
            deliveryState = "PUBLISHED";
        } else {
            transactionStore.updateOutboxEvent(
                    outboxEvent.withStatusAndAttempts(OutboxEvent.OutboxStatus.PENDING, 1));
            deliveryState = "OUTBOX_QUEUED_RETRY";
        }

        TransactionResponse finalResponse = new TransactionResponse(
                txId,
                request.externalReference(),
                request.sourceAccount(),
                request.amount(),
                request.currency(),
                "ACCEPTED",
                deliveryState,
                now);

        idempotencyCache.store(idempotencyKey, requestHash, finalResponse);
        return new SubmissionResult(finalResponse, false);
    }

    public Optional<TransactionResponse> findTransaction(String transactionId) {
        return transactionStore.findById(transactionId);
    }

    public RelaySummary relayPendingOutbox() {
        int published = 0;
        int deadLettered = 0;
        int stillPending = 0;

        for (OutboxEvent event : transactionStore.findPendingOutboxEvents()) {
            int nextAttempt = event.attempts() + 1;
            if (brokerPublisher.publish(event)) {
                transactionStore.updateOutboxEvent(
                        event.withStatusAndAttempts(OutboxEvent.OutboxStatus.PUBLISHED, nextAttempt));
                published++;
            } else if (nextAttempt >= MAX_OUTBOX_ATTEMPTS) {
                OutboxEvent failed = event.withStatusAndAttempts(
                        OutboxEvent.OutboxStatus.DEAD_LETTERED, nextAttempt);
                transactionStore.updateOutboxEvent(failed);
                brokerPublisher.sendToDeadLetterQueue(failed, "max_relay_attempts_exceeded");
                deadLettered++;
            } else {
                transactionStore.updateOutboxEvent(
                        event.withStatusAndAttempts(OutboxEvent.OutboxStatus.PENDING, nextAttempt));
                stillPending++;
            }
        }
        return new RelaySummary(published, deadLettered, stillPending);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize outbox payload", e);
        }
    }

    private String hashRequest(TransactionRequest req) {
        String canonical = req.externalReference()
                + "|" + req.sourceAccount()
                + "|" + req.amount().stripTrailingZeros().toPlainString()
                + "|" + req.currency();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
