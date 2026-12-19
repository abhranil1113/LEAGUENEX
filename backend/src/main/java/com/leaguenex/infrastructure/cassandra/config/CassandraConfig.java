package com.leaguenex.infrastructure.cassandra.config;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "leaguenex.polyglot.cassandra.enabled", havingValue = "true")
@ConfigurationProperties(prefix = "leaguenex.polyglot.cassandra")
public class CassandraConfig {

    private String contactPoints = "localhost";
    private int port = 9042;
    private String datacenter = "datacenter1";
    private String keyspace = "leaguenex_chat";
    private int requestTimeoutMs = 5000;
    private int poolLocalSize = 4;

    @Bean
    public HealthIndicator cassandraPolyglotHealthIndicator() {
        return () -> Health.up()
                .withDetail("keyspace", keyspace)
                .withDetail("datacenter", datacenter)
                .build();
    }

    public String getContactPoints() { return contactPoints; }
    public void setContactPoints(String contactPoints) { this.contactPoints = contactPoints; }
    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }
    public String getDatacenter() { return datacenter; }
    public void setDatacenter(String datacenter) { this.datacenter = datacenter; }
    public String getKeyspace() { return keyspace; }
    public void setKeyspace(String keyspace) { this.keyspace = keyspace; }
    public int getRequestTimeoutMs() { return requestTimeoutMs; }
    public void setRequestTimeoutMs(int requestTimeoutMs) { this.requestTimeoutMs = requestTimeoutMs; }
    public int getPoolLocalSize() { return poolLocalSize; }
    public void setPoolLocalSize(int poolLocalSize) { this.poolLocalSize = poolLocalSize; }
}
