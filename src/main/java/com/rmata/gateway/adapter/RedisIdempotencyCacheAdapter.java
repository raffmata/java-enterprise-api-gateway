package com.rmata.gateway.adapter;

import com.rmata.gateway.model.TransactionResponse;
import com.rmata.gateway.port.IdempotencyCache;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

// Models Redis SETNX / GETEX semantics for 24-hour API idempotency keys.
@Component
public class RedisIdempotencyCacheAdapter implements IdempotencyCache {

    private final ConcurrentHashMap<String, CachedEntry> redisHash = new ConcurrentHashMap<>();

    @Override
    public Optional<CachedEntry> find(String idempotencyKey) {
        return Optional.ofNullable(redisHash.get("idem:" + idempotencyKey));
    }

    @Override
    public void store(String idempotencyKey, String requestHash, TransactionResponse response) {
        redisHash.putIfAbsent("idem:" + idempotencyKey, new CachedEntry(requestHash, response));
    }

    @Override
    public void clear() {
        redisHash.clear();
    }
}
