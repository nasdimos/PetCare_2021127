package gr.petcare.adapter.registry;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Connection settings for the external registry. The token comes from the environment (REGISTRY_API_TOKEN).
 *
 * @param connectTimeout max time to open the TCP connection
 * @param readTimeout    max time to wait for the full response once the request is sent
 * @param maxAttempts    total attempts (first try + retries) for retryable failures
 * @param initialBackoff delay before the 1st retry; doubles each time
 */
@ConfigurationProperties(prefix = "petcare.registry")
public record RegistryClientProperties(
        @DefaultValue("http://localhost:8081") String baseUrl,
        String apiToken,
        @DefaultValue("1s") Duration connectTimeout,
        @DefaultValue("2s") Duration readTimeout,
        @DefaultValue("3") int maxAttempts,
        @DefaultValue("200ms") Duration initialBackoff) {
}
