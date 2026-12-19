package com.leaguenex.infrastructure.mongodb.config;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "leaguenex.polyglot.mongodb.enabled", havingValue = "true")
@ConfigurationProperties(prefix = "leaguenex.polyglot.mongodb")
public class MongoDbConfig {

    private String uri;
    private String database = "leaguenex";
    private int maxPoolSize = 50;
    private int minPoolSize = 5;
    private int connectTimeoutMs = 5000;
    private int serverSelectionTimeoutMs = 5000;

    @Bean
    public HealthIndicator mongoPolyglotHealthIndicator() {
        return () -> Health.up()
                .withDetail("database", database)
                .withDetail("maxPoolSize", maxPoolSize)
                .build();
    }

    public String getUri() { return uri; }
    public void setUri(String uri) { this.uri = uri; }
    public String getDatabase() { return database; }
    public void setDatabase(String database) { this.database = database; }
    public int getMaxPoolSize() { return maxPoolSize; }
    public void setMaxPoolSize(int maxPoolSize) { this.maxPoolSize = maxPoolSize; }
    public int getMinPoolSize() { return minPoolSize; }
    public void setMinPoolSize(int minPoolSize) { this.minPoolSize = minPoolSize; }
    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
    public int getServerSelectionTimeoutMs() { return serverSelectionTimeoutMs; }
    public void setServerSelectionTimeoutMs(int serverSelectionTimeoutMs) { this.serverSelectionTimeoutMs = serverSelectionTimeoutMs; }
}
