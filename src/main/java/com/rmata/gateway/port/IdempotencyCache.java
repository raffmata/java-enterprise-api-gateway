package com.rmata.gateway.port;

import com.rmata.gateway.model.TransactionResponse;
import java.util.Optional;

public interface IdempotencyCache {

    record CachedEntry(String requestHash, TransactionResponse response) {}

    Optional<CachedEntry> find(String idempotencyKey);

    void store(String idempotencyKey, String requestHash, TransactionResponse response);

    void clear();
}
