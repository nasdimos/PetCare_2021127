package gr.petcare.registry;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Microchip entry as held by the registry")
public record MicrochipRecord(
        @Schema(example = "900000000000001") String chipNumber,
        @Schema(example = "DOG") String species,
        @Schema(example = "Labrador") String breed,
        @Schema(description = "ACTIVE or REPORTED_LOST", example = "ACTIVE") String status) {
}
