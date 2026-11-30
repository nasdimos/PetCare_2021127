package gr.petcare.dto;

import java.util.List;

public record PetHistoryResponse(PetResponse pet, List<VisitResponse> visits,
                                 List<VaccinationResponse> vaccinations, List<AppointmentResponse> appointments) {
}
