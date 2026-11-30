package gr.petcare.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "Structured error returned by every API endpoint")
public record ApiError(
        Instant timestamp,
        @Schema(example = "409") int status,
        @Schema(example = "Conflict") String error,
        @Schema(example = "SLOT_TAKEN") String code,
        @Schema(example = "The vet already has an appointment at that time") String message,
        @Schema(example = "/api/appointments") String path,
        @Schema(description = "Request id, also found in the logs") String requestId,
        List<FieldError> fieldErrors) {

    public record FieldError(String field, String message) {
    }
}
