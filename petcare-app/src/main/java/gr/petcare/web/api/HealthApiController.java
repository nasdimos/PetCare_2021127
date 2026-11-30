package gr.petcare.web.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@Tag(name = "Health")
public class HealthApiController {

    @GetMapping("/api/health")
    @SecurityRequirements
    @Operation(summary = "Liveness: the PetCare process is up and serving HTTP",
            description = "Does NOT check the database or the registry. For those see /actuator/health/readiness "
                    + "(database) and /actuator/health/dependencies (registry).")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "service", "petcare-app", "time", Instant.now().toString());
    }
}
