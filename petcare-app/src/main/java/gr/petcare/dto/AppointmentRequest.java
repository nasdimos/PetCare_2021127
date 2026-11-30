package gr.petcare.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record AppointmentRequest(
        @NotNull Long petId,
        @NotNull Long vetId,
        @NotNull @Future LocalDateTime startTime,
        @Size(max = 255) String reason) {
}
