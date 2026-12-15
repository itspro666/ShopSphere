package com.shopsphere.common.outbox;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class OutboxService {
 private final OutboxEventRepository repository; private final ObjectMapper mapper;
 public OutboxService(OutboxEventRepository repository,ObjectMapper mapper){this.repository=repository;this.mapper=mapper;}
 @Transactional public void publishLater(String topic,String type,String aggregateId,Object payload){
  try { var envelope=new java.util.LinkedHashMap<String,Object>(); envelope.put("schemaVersion",com.shopsphere.common.events.EventEnvelope.CURRENT_SCHEMA_VERSION); envelope.put("eventId",UUID.randomUUID().toString()); envelope.put("type",type); envelope.put("aggregateId",aggregateId); envelope.put("occurredAt",Instant.now()); envelope.put("payload",payload);
   repository.save(new OutboxEvent((String)envelope.get("eventId"),topic,aggregateId,mapper.writeValueAsString(envelope)));
  } catch(JsonProcessingException e){throw new IllegalArgumentException("Event payload cannot be serialized",e);}
 }
}
