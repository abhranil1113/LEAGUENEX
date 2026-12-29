package com.leaguenex.infrastructure.redis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;

class RedisUrlConfigTest {

    @Test
    void localRedisUrlIsAccepted() {
        RedisProperties props = new RedisProperties();
        props.setUrl("redis://localhost:6379");
        assertThat(props.getUrl()).isEqualTo("redis://localhost:6379");
    }

    @Test
    void upstashTlsRedisUrlIsAccepted() {
        RedisProperties props = new RedisProperties();
        props.setUrl("rediss://default:test-secret@example-upstash.upstash.io:6379");
        assertThat(props.getUrl()).startsWith("rediss://");
        assertThat(props.getUrl()).contains("example-upstash.upstash.io:6379");
    }
}
