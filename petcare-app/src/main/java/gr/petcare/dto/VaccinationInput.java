package gr.petcare.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record VaccinationInput(@NotBlank @Size(max = 80) String vaccine, LocalDate nextDueOn) {
}
