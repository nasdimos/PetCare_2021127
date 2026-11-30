package gr.petcare.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

public record VisitResponse(Long id, Long appointmentId, LocalDateTime visitTime, String vetName,
                            String notes, String treatment, Instant createdAt,
                            List<VaccinationResponse> vaccinations) {
}
