package com.fwms.prediction;

import com.fwms.prediction.PredictionDtos.MlPredictRequest;
import com.fwms.prediction.PredictionDtos.MlPredictResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * The only caller of the prediction service. Every method answers with an Optional rather than
 * throwing, because a missing or failing model is an expected state in this system: the caller
 * falls back to the rule-based estimate and the page still renders.
 *
 * <p>It also keeps the latency samples and the up/down flag that the admin system-health page
 * reports, since this is the one place that knows whether a call succeeded.
 */
@Component
public class MlClient {

    private static final Logger LOG = LoggerFactory.getLogger(MlClient.class);

    /** Enough samples for a meaningful average without unbounded growth. */
    private static final int LATENCY_SAMPLES = 20;

    private final RestClient restClient;
    private final List<Long> recentLatencies = new ArrayList<>();
    private final AtomicLong totalCalls = new AtomicLong();
    private final AtomicLong failedCalls = new AtomicLong();
    private volatile boolean up;
    private volatile String modelVersion;

    public MlClient(RestClient mlRestClient) {
        this.restClient = mlRestClient;
    }

    public Optional<MlPredictResponse> predict(MlPredictRequest request) {
        return call("/predict", request, MlPredictResponse.class);
    }

    /**
     * The model service's own metrics, passed through untouched. The admin page reads the service's
     * snake_case shape directly, so there is nothing for this layer to translate.
     */
    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> metrics() {
        try {
            Map<String, Object> body = restClient.get()
                    .uri("/metrics")
                    .retrieve()
                    .body(Map.class);
            up = true;
            return Optional.ofNullable(body);
        } catch (RuntimeException exception) {
            up = false;
            LOG.debug("Could not read the model service's metrics", exception);
            return Optional.empty();
        }
    }

    /** Asks the model service to retrain and returns its fresh metrics. */
    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> retrain() {
        try {
            Map<String, Object> body = restClient.post()
                    .uri("/retrain")
                    .retrieve()
                    .body(Map.class);
            up = true;
            return Optional.ofNullable(body);
        } catch (RuntimeException exception) {
            up = false;
            LOG.debug("The model service refused the retrain request", exception);
            return Optional.empty();
        }
    }

    /** True when the last health probe succeeded. */
    public boolean isUp() {
        return up;
    }

    public boolean probeHealth() {
        try {
            restClient.get().uri("/health").retrieve().toBodilessEntity();
            up = true;
        } catch (RuntimeException exception) {
            up = false;
        }
        return up;
    }

    public synchronized List<Long> recentLatenciesMs() {
        return List.copyOf(recentLatencies);
    }

    public double averageLatencyMs() {
        List<Long> samples = recentLatenciesMs();
        return samples.isEmpty() ? 0
                : samples.stream().mapToLong(Long::longValue).average().orElse(0);
    }

    public long totalCalls() {
        return totalCalls.get();
    }

    public long failedCalls() {
        return failedCalls.get();
    }

    public Optional<String> modelVersion() {
        return Optional.ofNullable(modelVersion);
    }

    private <T> Optional<T> call(String path, Object body, Class<T> responseType) {
        long startedAt = System.nanoTime();
        totalCalls.incrementAndGet();
        try {
            T response = restClient.post()
                    .uri(path)
                    .body(body)
                    .retrieve()
                    .body(responseType);
            record((System.nanoTime() - startedAt) / 1_000_000);
            up = true;
            if (response instanceof MlPredictResponse predicted && predicted.modelVersion() != null) {
                modelVersion = predicted.modelVersion();
            }
            return Optional.ofNullable(response);
        } catch (RuntimeException exception) {
            failedCalls.incrementAndGet();
            up = false;
            // Debug, not warn: until the model service ships its /predict endpoint this is the
            // normal path, and a warning per prediction would bury real problems.
            LOG.debug("Prediction service call to {} failed; using the fallback estimate instead.", path,
                    exception);
            return Optional.empty();
        }
    }

    private synchronized void record(long millis) {
        recentLatencies.add(millis);
        while (recentLatencies.size() > LATENCY_SAMPLES) {
            recentLatencies.remove(0);
        }
    }
}
