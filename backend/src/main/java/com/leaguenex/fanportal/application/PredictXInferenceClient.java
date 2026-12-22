package com.leaguenex.fanportal.application;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/**
 * HTTP client for the Python PredictX FastAPI inference service.
 * Fails closed (returns Optional.empty()) when the ML service is unavailable so
 * callers never fabricate ML probabilities.
 */
@Service
public class PredictXInferenceClient {

    private static final Logger log = LoggerFactory.getLogger(PredictXInferenceClient.class);

    private final RestTemplate restTemplate;
    private final String inferenceBaseUrl;
    private final boolean enabled;

    public PredictXInferenceClient(
            RestTemplateBuilder restTemplateBuilder,
            @Value("${leaguenex.predictx.inference-url:http://localhost:8001}") String inferenceBaseUrl,
            @Value("${leaguenex.predictx.enabled:false}") boolean enabled) {
        this.restTemplate = restTemplateBuilder
                .connectTimeout(Duration.ofSeconds(2))
                .readTimeout(Duration.ofSeconds(5))
                .build();
        this.inferenceBaseUrl = inferenceBaseUrl;
        this.enabled = enabled;
    }

    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> predictMatch(Map<String, Object> features) {
        if (!enabled) {
            return Optional.empty();
        }
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    inferenceBaseUrl + "/internal/predictions/match",
                    features,
                    Map.class);
            Map<String, Object> body = response.getBody();
            if (body == null || !isValidPrediction(body)) {
                log.warn("Invalid prediction payload received from PredictX inference service");
                return Optional.empty();
            }
            return Optional.of(body);
        } catch (Exception ex) {
            log.warn("PredictX inference service unavailable: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private boolean isValidPrediction(Map<String, Object> body) {
        Object h = body.get("homeWinProbability");
        Object d = body.get("drawProbability");
        Object a = body.get("awayWinProbability");
        if (!(h instanceof Number hn) || !(d instanceof Number dn) || !(a instanceof Number an)) {
            return false;
        }
        double sum = hn.doubleValue() + dn.doubleValue() + an.doubleValue();
        return hn.doubleValue() >= 0 && dn.doubleValue() >= 0 && an.doubleValue() >= 0
                && Math.abs(sum - 1.0) <= 0.02;
    }
}
