package com.leaguenex.infrastructure.kafka.health;

import com.leaguenex.infrastructure.kafka.config.KafkaProperties;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

/**
 * Reports Kafka status without marking the entire application DOWN when optional Kafka is disabled or in fallback.
 */
@Component("leaguenexKafkaHealthIndicator")
@EnableConfigurationProperties(KafkaProperties.class)
@ConditionalOnProperty(name = "leaguenex.kafka.health.enabled", havingValue = "true", matchIfMissing = true)
public class KafkaHealthIndicator implements HealthIndicator {

    private final KafkaProperties properties;
    private final ObjectProvider<KafkaAdmin> kafkaAdminProvider;

    public KafkaHealthIndicator(KafkaProperties properties, ObjectProvider<KafkaAdmin> kafkaAdminProvider) {
        this.properties = properties;
        this.kafkaAdminProvider = kafkaAdminProvider;
    }

    @Override
    public Health health() {
        if (!properties.isEnabled()) {
            return Health.up().withDetail("kafka", "DISABLED").build();
        }
        KafkaAdmin admin = kafkaAdminProvider.getIfAvailable();
        if (admin == null) {
            return Health.up().withDetail("kafka", "UNAVAILABLE_FALLBACK").build();
        }
        try (AdminClient client = AdminClient.create(admin.getConfigurationProperties())) {
            String clusterId = client.describeCluster().clusterId()
                    .get(properties.getHealth().getTimeoutMs(), TimeUnit.MILLISECONDS);
            return Health.up().withDetail("kafka", "UP").withDetail("clusterId", clusterId).build();
        } catch (Exception ex) {
            return Health.up().withDetail("kafka", "DOWN_FALLBACK").withDetail("reason", ex.getMessage()).build();
        }
    }
}
