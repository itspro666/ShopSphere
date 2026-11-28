package com.shopsphere.common.outbox;
import org.slf4j.Logger; import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
@Component
public class OutboxRelay {
 private static final Logger log=LoggerFactory.getLogger(OutboxRelay.class);
 private final OutboxEventRepository repository; private final KafkaTemplate<String,String> kafka; private final TransactionTemplate tx;
 public OutboxRelay(OutboxEventRepository repository,KafkaTemplate<String,String> kafka,TransactionTemplate tx){this.repository=repository;this.kafka=kafka;this.tx=tx;}
 @Scheduled(fixedDelayString="${app.outbox.poll-ms:1000}")
 public void relay(){
  try { tx.executeWithoutResult(status->{ for(OutboxEvent e:repository.lockPendingBatch()){
    try { kafka.send(e.getTopic(),e.getAggregateKey(),e.getPayload()).get(8,java.util.concurrent.TimeUnit.SECONDS); e.markPublished(); }
    catch(Exception ex){ e.markAttempt(); log.warn("Outbox event {} publish attempt {} failed",e.getId(),e.getAttempts()); }
   }}); } catch(Exception ex){log.error("Outbox relay batch failed",ex);}
 }
}
