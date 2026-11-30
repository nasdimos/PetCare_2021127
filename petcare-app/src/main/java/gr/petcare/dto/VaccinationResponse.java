package gr.petcare.dto;

import java.time.Instant;
import java.time.LocalDate;

public record VaccinationResponse(Long id, Long petId, String vaccine, LocalDate administeredOn, LocalDate nextDueOn,
                                  String registryStatus, String registryReference, String lastSyncMessage,
                                  Instant lastSyncAt, int syncAttempts) {
}
