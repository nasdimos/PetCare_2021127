package gr.petcare.dto;

import java.util.List;

public record VetResponse(Long id, String fullName, List<AvailabilitySlot> availability) {
}
