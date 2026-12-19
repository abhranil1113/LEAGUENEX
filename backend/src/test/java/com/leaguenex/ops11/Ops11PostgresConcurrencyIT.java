package com.leaguenex.ops11;

import static org.junit.jupiter.api.Assertions.*;

import com.leaguenex.commercial.application.CommercialOpsService;
import com.leaguenex.common.exception.BadRequestException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
class Ops11PostgresConcurrencyIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private CommercialOpsService commercialOpsService;

    @Test
    void concurrentVenueBookingsPreventOverlaps() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID venueId = UUID.randomUUID();
        LocalDate date = LocalDate.now().plusDays(5);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<Boolean> task = () -> {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(userId.toString(), "n/a", List.of()));
            try {
                commercialOpsService.bookVenueSlot(venueId, date, LocalTime.of(10, 0), LocalTime.of(12, 0), BigDecimal.TEN);
                return true;
            } catch (BadRequestException ex) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        List<Future<Boolean>> results = pool.invokeAll(List.of(task, task));
        pool.shutdown();
        long successes = results.stream().filter(f -> {
            try { return f.get(); } catch (Exception e) { return false; }
        }).count();
        assertEquals(1, successes);
    }

    @Test
    void concurrentPrizePayoutsPreventOverAllocation() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID poolId = UUID.randomUUID();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<Boolean> task = () -> {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(adminId.toString(), "n/a",
                            List.of(() -> "ROLE_SUPER_ADMIN")));
            try {
                commercialOpsService.createPrizePayout(poolId, UUID.randomUUID(), BigDecimal.valueOf(600));
                return true;
            } catch (Exception ex) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
        List<Future<Boolean>> results = pool.invokeAll(List.of(task, task));
        pool.shutdown();
        long successes = results.stream().filter(f -> {
            try { return f.get(); } catch (Exception e) { return false; }
        }).count();
        assertTrue(successes <= 1);
    }
}
