package com.shopsphere.common.config;
import org.springframework.context.annotation.Bean;import org.springframework.context.annotation.Configuration;import org.springframework.kafka.annotation.EnableKafka;import org.springframework.kafka.core.KafkaTemplate;import org.springframework.kafka.listener.CommonErrorHandler;import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;import org.springframework.kafka.listener.DefaultErrorHandler;import org.springframework.util.backoff.FixedBackOff;
@Configuration @EnableKafka public class CommonKafkaErrorHandlingConfig {
 @SuppressWarnings({"rawtypes","unchecked"}) @Bean CommonErrorHandler kafkaErrorHandler(KafkaTemplate template){return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template),new FixedBackOff(1000L,3L));}
}
