package com.leaguenex.infrastructure.dynamodb.config;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "leaguenex.polyglot.dynamodb.enabled", havingValue = "true")
@ConfigurationProperties(prefix = "leaguenex.polyglot.dynamodb")
public class DynamoDbConfig {

    private String region = "ap-south-1";
    private String endpoint;
    private String tablePrefix = "leaguenex_";
    private int requestTimeoutMs = 3000;
    private int maxConcurrency = 100;

    @Bean
    public HealthIndicator dynamoPolyglotHealthIndicator() {
        return () -> Health.up()
                .withDetail("region", region)
                .withDetail("tablePrefix", tablePrefix)
                .build();
    }

    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getTablePrefix() { return tablePrefix; }
    public void setTablePrefix(String tablePrefix) { this.tablePrefix = tablePrefix; }
    public int getRequestTimeoutMs() { return requestTimeoutMs; }
    public void setRequestTimeoutMs(int requestTimeoutMs) { this.requestTimeoutMs = requestTimeoutMs; }
    public int getMaxConcurrency() { return maxConcurrency; }
    public void setMaxConcurrency(int maxConcurrency) { this.maxConcurrency = maxConcurrency; }
}
