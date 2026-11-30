package gr.petcare.registry;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;

@Schema(description = "A vaccination recorded by the registry")
public record VaccinationRegistration(
        @Schema(example = "REG-000001") String registrationId,
        String chipNumber,
        String vaccine,
        LocalDate administeredOn,
        String veterinarian,
        Instant recordedAt) {
}
