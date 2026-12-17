package com.leaguenex.infrastructure.kafka.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class KafkaMetrics {

    private final Counter producerSent;
    private final Counter producerErrors;
    private final Counter consumerProcessed;
    private final Counter consumerErrors;
    private final Counter dlqPublished;

    public KafkaMetrics(ObjectProvider<MeterRegistry> registryProvider) {
        MeterRegistry registry = registryProvider.getIfAvailable();
        this.producerSent = registry != null ? registry.counter("leaguenex.kafka.producer.sent") : null;
        this.producerErrors = registry != null ? registry.counter("leaguenex.kafka.producer.errors") : null;
        this.consumerProcessed = registry != null ? registry.counter("leaguenex.kafka.consumer.processed") : null;
        this.consumerErrors = registry != null ? registry.counter("leaguenex.kafka.consumer.errors") : null;
        this.dlqPublished = registry != null ? registry.counter("leaguenex.kafka.dlq.published") : null;
    }

    public void recordProducerSent() { if (producerSent != null) producerSent.increment(); }
    public void recordProducerError() { if (producerErrors != null) producerErrors.increment(); }
    public void recordConsumerProcessed() { if (consumerProcessed != null) consumerProcessed.increment(); }
    public void recordConsumerError() { if (consumerErrors != null) consumerErrors.increment(); }
    public void recordDlqPublished() { if (dlqPublished != null) dlqPublished.increment(); }
}
