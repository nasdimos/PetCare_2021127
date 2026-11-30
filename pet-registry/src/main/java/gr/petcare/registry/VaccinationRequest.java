package gr.petcare.registry;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDate;

@Schema(description = "Request to record a vaccination against a microchip")
public record VaccinationRequest(
        @NotBlank @Pattern(regexp = "\\d{15}") @Schema(example = "900000000000001") String chipNumber,
        @NotBlank @Schema(example = "Rabies") String vaccine,
        @NotNull @Schema(example = "2026-11-30") LocalDate administeredOn,
        @NotBlank @Schema(example = "Dr. Papadopoulos") String veterinarian) {
}
