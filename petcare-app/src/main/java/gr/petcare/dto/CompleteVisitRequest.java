package gr.petcare.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CompleteVisitRequest(
        @NotBlank @Size(max = 2000) String notes,
        @Size(max = 1000) String treatment,
        @Valid List<VaccinationInput> vaccinations) {

    public List<VaccinationInput> vaccinationsOrEmpty() {
        return vaccinations == null ? List.of() : vaccinations;
    }
}
