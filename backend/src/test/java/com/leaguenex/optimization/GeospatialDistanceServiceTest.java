package com.leaguenex.optimization;

import static org.junit.jupiter.api.Assertions.*;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.optimization.application.GeospatialDistanceService;
import java.util.*;
import org.junit.jupiter.api.Test;

class GeospatialDistanceServiceTest {

    private final GeospatialDistanceService service = new GeospatialDistanceService();

    @Test
    void haversineComputesAccurateGeodesicDistance() {
        // Mumbai (19.0760, 72.8777) to Pune (18.5204, 73.8567) ~ 118-122 km
        double km = service.haversineKm(19.0760, 72.8777, 18.5204, 73.8567);
        assertTrue(km > 115.0 && km < 125.0, "Expected ~120 km, got " + km);
    }

    @Test
    void handlesMissingCoordinatesAndRejectsInvalidRanges() {
        assertEquals(0.0, service.haversineKm(null, 72.8, 18.5, 73.8));
        assertThrows(BadRequestException.class, () -> service.haversineKm(95.0, 0.0, 0.0, 0.0));
        assertThrows(BadRequestException.class, () -> service.haversineKm(0.0, 185.0, 0.0, 0.0));
    }
}
