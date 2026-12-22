package com.leaguenex.optimization.application;

import com.leaguenex.common.exception.BadRequestException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.stereotype.Service;

/**
 * Geodesic (Haversine) distance calculator for venue travel-distance optimization.
 */
@Service
public class GeospatialDistanceService {

    private static final double EARTH_RADIUS_KM = 6371.0;

    public double haversineKm(Double lat1, Double lon1, Double lat2, Double lon2) {
        if (lat1 == null || lon1 == null || lat2 == null || lon2 == null) {
            return 0.0;
        }
        validateCoordinates(lat1, lon1);
        validateCoordinates(lat2, lon2);

        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return BigDecimal.valueOf(EARTH_RADIUS_KM * c).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public Map<UUID, Map<UUID, Double>> buildDistanceMatrix(List<Map<String, Object>> venues) {
        Map<UUID, Map<UUID, Double>> matrix = new LinkedHashMap<>();
        for (Map<String, Object> v1 : venues) {
            UUID id1 = (UUID) v1.get("id");
            Map<UUID, Double> row = new LinkedHashMap<>();
            for (Map<String, Object> v2 : venues) {
                UUID id2 = (UUID) v2.get("id");
                if (id1.equals(id2)) {
                    row.put(id2, 0.0);
                } else {
                    row.put(id2, haversineKm(
                            toDouble(v1.get("latitude")), toDouble(v1.get("longitude")),
                            toDouble(v2.get("latitude")), toDouble(v2.get("longitude"))));
                }
            }
            matrix.put(id1, row);
        }
        return matrix;
    }

    private void validateCoordinates(double lat, double lon) {
        if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) {
            throw new BadRequestException("Invalid venue coordinates: (" + lat + ", " + lon + ")");
        }
    }

    private Double toDouble(Object val) {
        return val instanceof Number n ? n.doubleValue() : null;
    }
}
