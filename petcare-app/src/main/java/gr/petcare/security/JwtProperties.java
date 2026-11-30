package gr.petcare.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * @param secret HMAC-SHA256 key, at least 32 bytes. Comes from the environment (JWT_SECRET), never from the repo.
 * @param ttl    token lifetime
 */
@ConfigurationProperties(prefix = "petcare.jwt")
public record JwtProperties(String secret, @DefaultValue("1h") Duration ttl, @DefaultValue("petcare") String issuer) {
}
