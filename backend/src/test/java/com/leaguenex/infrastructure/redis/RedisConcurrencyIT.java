package com.leaguenex.infrastructure.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.leaguenex.infrastructure.redis.cache.CacheKeyGenerator;
import com.leaguenex.infrastructure.redis.cache.lock.DistributedCacheLock;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import com.leaguenex.infrastructure.redis.ratelimit.RedisRateLimiter;
import com.leaguenex.infrastructure.redis.ratelimit.RedisRateLimiter.RateLimitDecision;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class RedisConcurrencyIT {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate template;

    @BeforeAll
    static void setup() {
        connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        template = new StringRedisTemplate(connectionFactory);
        template.afterPropertiesSet();
    }

    @AfterAll
    static void teardown() {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void concurrentRateLimitRequestsNeverExceedLimit() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        org.mockito.Mockito.when(provider.getIfAvailable()).thenReturn(template);
        RedisProperties props = new RedisProperties();
        props.setEnabled(true);
        props.getRateLimit().setEnabled(true);
        RedisRateLimiter limiter = new RedisRateLimiter(provider, new CacheKeyGenerator(props), props, mock(RedisMetrics.class));

        int limit = 5;
        int threads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Callable<RateLimitDecision>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> limiter.check("api", "user:concurrent", limit, 60, true));
        }
        List<Future<RateLimitDecision>> futures = pool.invokeAll(tasks);
        long allowed = 0;
        for (Future<RateLimitDecision> f : futures) {
            if (f.get().allowed()) {
                allowed++;
            }
        }
        pool.shutdownNow();
        assertThat(allowed).isEqualTo(limit);
    }

    @Test
    @SuppressWarnings("unchecked")
    void concurrentLockAcquisitionAllowsOnlyOneWinnerAndRenewsTtl() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        org.mockito.Mockito.when(provider.getIfAvailable()).thenReturn(template);
        DistributedCacheLock lock = new DistributedCacheLock(provider, mock(RedisMetrics.class));

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> lock.tryAcquire("lock:concurrent:item", Duration.ofMillis(600)));
        }
        List<Future<String>> futures = pool.invokeAll(tasks);
        List<String> tokens = new ArrayList<>();
        for (Future<String> f : futures) {
            String t = f.get();
            if (t != null) {
                tokens.add(t);
            }
        }
        pool.shutdownNow();
        assertThat(tokens).hasSize(1);

        // Wait past initial 600ms TTL to verify watchdog renewal keeps lock alive
        Thread.sleep(800);
        assertThat(template.hasKey("lock:concurrent:item")).isTrue();
        assertThat(lock.release("lock:concurrent:item", tokens.get(0))).isTrue();
        lock.shutdown();
    }
}
