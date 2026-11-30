package gr.petcare.registry;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Registry", description = "Published contract of the national pet registry")
public class RegistryController {

    private static final Logger log = LoggerFactory.getLogger(RegistryController.class);

    private final RegistryStore store;

    public RegistryController(RegistryStore store) {
        this.store = store;
    }

    @GetMapping("/microchips/{chipNumber}")
    @Operation(summary = "Look up a microchip", description = "Public lookup. Returns species/breed/status of a registered chip.")
    @ApiResponse(responseCode = "200", description = "Chip found")
    @ApiResponse(responseCode = "404", description = "Chip not registered",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<?> lookup(@PathVariable String chipNumber) {
        log.info("GET microchip {}", chipNumber);
        return store.findChip(chipNumber)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiError.of(404, "CHIP_NOT_FOUND", "Microchip " + chipNumber + " is not registered")));
    }

    @PostMapping("/vaccinations")
    @SecurityRequirement(name = "bearer")
    @Operation(summary = "Record a vaccination",
            description = "Idempotent by the Idempotency-Key header: repeating the same key and payload returns the original "
                    + "registration (200) without creating a second one; same key with a different payload is 409.")
    @ApiResponse(responseCode = "201", description = "Vaccination recorded")
    @ApiResponse(responseCode = "200", description = "Replay of an already recorded request (same Idempotency-Key)")
    @ApiResponse(responseCode = "400", description = "Invalid body or missing Idempotency-Key")
    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token")
    @ApiResponse(responseCode = "409", description = "Idempotency-Key reused with a different payload")
    @ApiResponse(responseCode = "422", description = "Chip unknown or reported lost")
    public ResponseEntity<?> recordVaccination(
            @Parameter(description = "Client-generated unique key for this logical operation", required = true)
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody VaccinationRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return ResponseEntity.badRequest().body(ApiError.of(400, "IDEMPOTENCY_KEY_REQUIRED", "Idempotency-Key header is required"));
        }
        var chip = store.findChip(request.chipNumber());
        if (chip.isEmpty()) {
            return ResponseEntity.unprocessableEntity().body(ApiError.of(422, "CHIP_NOT_FOUND", "Microchip is not registered"));
        }
        if (!"ACTIVE".equals(chip.get().status())) {
            return ResponseEntity.unprocessableEntity().body(ApiError.of(422, "CHIP_NOT_ACTIVE", "Microchip status is " + chip.get().status()));
        }
        try {
            RegistryStore.WriteResult result = store.recordVaccination(idempotencyKey, request);
            log.info("POST vaccination key={} chip={} -> {} (replayed={})",
                    idempotencyKey, request.chipNumber(), result.registration().registrationId(), result.replayed());
            return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(result.registration());
        } catch (RegistryStore.IdempotencyConflictException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiError.of(409, "IDEMPOTENCY_CONFLICT", e.getMessage()));
        }
    }

    @GetMapping("/vaccinations")
    @SecurityRequirement(name = "bearer")
    @Operation(summary = "List vaccinations recorded for a chip")
    public List<VaccinationRegistration> list(@RequestParam String chipNumber) {
        return store.vaccinationsFor(chipNumber);
    }
}
