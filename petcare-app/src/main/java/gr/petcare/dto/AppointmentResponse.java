package gr.petcare.dto;

import java.time.LocalDateTime;

public record AppointmentResponse(Long id, Long petId, String petName, Long vetId, String vetName,
                                  LocalDateTime startTime, LocalDateTime endTime, String status,
                                  String reason, String cancellationReason) {
}
