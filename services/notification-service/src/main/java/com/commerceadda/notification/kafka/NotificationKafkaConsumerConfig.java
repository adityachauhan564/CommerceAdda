package com.commerceadda.notification.kafka;

import com.commerceadda.contracts.events.KafkaTopics;
import com.commerceadda.notification.config.KafkaProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

@Configuration
@EnableKafka
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class NotificationKafkaConsumerConfig {

    @Bean
    public CommonErrorHandler notificationKafkaErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate,
            KafkaProperties properties,
            MeterRegistry meterRegistry
    ) {
        Counter dlqCounter = Counter.builder("commerceadda.kafka.dlq.total")
                .tag("service", "notification-service")
                .register(meterRegistry);

        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> {
                    dlqCounter.increment();
                    return new TopicPartition(KafkaTopics.dlqTopic(record.topic()), record.partition());
                }
        );

        ExponentialBackOffWithMaxRetries backOff =
                new ExponentialBackOffWithMaxRetries(Math.max(0, properties.retryMaxAttempts() - 1));
        backOff.setInitialInterval(properties.retryInitialIntervalMs());
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(properties.retryMaxIntervalMs());

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, backOff);
        errorHandler.addNotRetryableExceptions(IllegalArgumentException.class);
        return errorHandler;
    }
}
