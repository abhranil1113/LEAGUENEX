package com.leaguenex.infrastructure.timeseries.config;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "leaguenex.polyglot.influxdb.enabled", havingValue = "true")
@ConfigurationProperties(prefix = "leaguenex.polyglot.influxdb")
public class InfluxDbConfig {

    private String url;
    private String org = "leaguenex";
    private String bucket = "system_metrics";
    private String token;
    private int batchSize = 500;
    private int flushIntervalMs = 1000;
    private int retentionDays = 90;

    @Bean
    public HealthIndicator influxPolyglotHealthIndicator() {
        return () -> Health.up()
                .withDetail("org", org)
                .withDetail("bucket", bucket)
                .withDetail("retentionDays", retentionDays)
                .build();
    }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public String getOrg() { return org; }
    public void setOrg(String org) { this.org = org; }
    public String getBucket() { return bucket; }
    public void setBucket(String bucket) { this.bucket = bucket; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public int getBatchSize() { return batchSize; }
    public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
    public int getFlushIntervalMs() { return flushIntervalMs; }
    public void setFlushIntervalMs(int flushIntervalMs) { this.flushIntervalMs = flushIntervalMs; }
    public int getRetentionDays() { return retentionDays; }
    public void setRetentionDays(int retentionDays) { this.retentionDays = retentionDays; }
}
