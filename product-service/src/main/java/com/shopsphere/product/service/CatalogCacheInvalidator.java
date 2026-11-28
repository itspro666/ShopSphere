package com.shopsphere.product.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Catalogue cache invalidation uses a version key instead of Redis KEYS scans.
 * The version changes only after the database transaction commits successfully.
 */
@Component
public class CatalogCacheInvalidator {
    public static final String VERSION_KEY = "catalog:version";

    private final StringRedisTemplate redis;

    public CatalogCacheInvalidator(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void invalidateAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    incrementVersion();
                }
            });
        } else {
            incrementVersion();
        }
    }

    private void incrementVersion() {
        try {
            redis.opsForValue().increment(VERSION_KEY);
        } catch (RuntimeException ignored) {
            // Redis is a cache optimization; committed product data remains authoritative.
        }
    }
}
