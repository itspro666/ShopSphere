package com.shopsphere.common.outbox;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;

import java.sql.Types;
import java.time.Instant;

@Entity
@Table(
        name = "outbox_events",
        indexes = @Index(
                name = "idx_outbox_pending",
                columnList = "published_at,created_at"
        )
)
public class OutboxEvent {

 @Id
 @Column(length = 36)
 private String id;

 @Column(nullable = false, length = 120)
 private String topic;

 @Column(name = "aggregate_key", nullable = false, length = 100)
 private String aggregateKey;

 @JdbcTypeCode(Types.LONGVARCHAR)
 @Column(nullable = false, columnDefinition = "LONGTEXT")
 private String payload;

 @Column(name = "created_at", nullable = false, updatable = false)
 private Instant createdAt;

 @Column(name = "published_at")
 private Instant publishedAt;

 @Column(nullable = false)
 private int attempts;

 protected OutboxEvent() {
 }

 public OutboxEvent(
         String id,
         String topic,
         String aggregateKey,
         String payload
 ) {
  this.id = id;
  this.topic = topic;
  this.aggregateKey = aggregateKey;
  this.payload = payload;
  this.createdAt = Instant.now();
 }

 public String getId() {
  return id;
 }

 public String getTopic() {
  return topic;
 }

 public String getAggregateKey() {
  return aggregateKey;
 }

 public String getPayload() {
  return payload;
 }

 public int getAttempts() {
  return attempts;
 }

 public void markPublished() {
  publishedAt = Instant.now();
 }

 public void markAttempt() {
  attempts++;
 }
}