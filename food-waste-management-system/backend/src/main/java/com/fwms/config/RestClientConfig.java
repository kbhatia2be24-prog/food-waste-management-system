package com.fwms.config;

import java.time.Duration;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * The HTTP client used to reach the prediction service. The timeouts are deliberately short: a slow
 * model must not hold a request thread, because every prediction has a rule-based fallback that is
 * better than a hung page.
 */
@Configuration
public class RestClientConfig {

    @Bean
    public RestClient mlRestClient(@Value("${fwms.ml.base-url}") String baseUrl,
                                   @Value("${fwms.ml.internal-api-key}") String internalApiKey,
                                   @Value("${fwms.ml.connect-timeout-ms}") long connectTimeoutMs,
                                   @Value("${fwms.ml.read-timeout-ms}") long readTimeoutMs) {
        ClientHttpRequestFactorySettings settings = ClientHttpRequestFactorySettings.DEFAULTS
                .withConnectTimeout(Duration.ofMillis(connectTimeoutMs))
                .withReadTimeout(Duration.ofMillis(readTimeoutMs));

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(ClientHttpRequestFactories.get(settings));
        if (!internalApiKey.isBlank()) {
            builder = builder.defaultHeader("X-Internal-Api-Key", internalApiKey);
        }
        return builder.build();
    }
}
