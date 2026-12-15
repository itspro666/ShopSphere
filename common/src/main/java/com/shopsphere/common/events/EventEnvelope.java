package com.shopsphere.common.events;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/**
 * Versioned envelope shared by all ShopSphere Kafka event producers and consumers.
 * Missing schemaVersion is treated as version 1 for compatibility with events
 * already persisted or in flight before versioning was introduced.
 */
public record EventEnvelope(
        String eventId,
        String type,
        String aggregateId,
        Instant occurredAt,
        JsonNode payload,
        Integer schemaVersion
) {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    public EventEnvelope {
        if (schemaVersion == null) {
            schemaVersion = CURRENT_SCHEMA_VERSION;
        }
    }

    /** Source-compatible constructor for internal callers that still build version-1 events. */
    public EventEnvelope(String eventId, String type, String aggregateId, Instant occurredAt, JsonNode payload) {
        this(eventId, type, aggregateId, occurredAt, payload, CURRENT_SCHEMA_VERSION);
    }

    public void requireSupportedSchemaVersion() {
        if (schemaVersion != CURRENT_SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported event schema version: " + schemaVersion);
        }
    }
}
