package com.shopsphere.common.events;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
public record EventEnvelope(String eventId, String type, String aggregateId, Instant occurredAt, JsonNode payload) { }
