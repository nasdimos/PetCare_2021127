package gr.petcare.registry;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param apiToken bearer token that clients must send for protected endpoints.
 *                 Supplied from the environment (REGISTRY_API_TOKEN), never committed.
 */
@ConfigurationProperties(prefix = "registry")
public record RegistryProperties(String apiToken) {
}
