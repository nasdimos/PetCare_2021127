package gr.petcare.config;

import gr.petcare.adapter.registry.RegistryClientProperties;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Reports whether the external registry answers its own health endpoint (one attempt, short timeout).
 * It belongs to the "dependencies" health group only, NOT liveness/readiness: PetCare keeps working
 * (bookings, history) when the registry is down; only microchip verification and vaccination sync degrade.
 */
@Component("registry")
public class RegistryHealthIndicator implements HealthIndicator {

    private final RestClient client;
    private final String baseUrl;

    public RegistryHealthIndicator(RestClient.Builder builder, RegistryClientProperties props) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(500)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(1));
        this.client = builder.clone().baseUrl(props.baseUrl()).requestFactory(factory).build();
        this.baseUrl = props.baseUrl();
    }

    @Override
    public Health health() {
        try {
            client.get().uri("/actuator/health").retrieve().toBodilessEntity();
            return Health.up().withDetail("baseUrl", baseUrl).build();
        } catch (RuntimeException e) {
            return Health.down().withDetail("baseUrl", baseUrl).withDetail("error", String.valueOf(e.getMessage())).build();
        }
    }
}
