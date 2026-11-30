package gr.petcare.dto;

import gr.petcare.domain.Species;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record PetRequest(
        @NotBlank @Size(max = 60) String name,
        @NotNull Species species,
        @Size(max = 60) String breed,
        @PastOrPresent LocalDate birthDate,
        @Pattern(regexp = "^$|\\d{15}", message = "must be exactly 15 digits") String microchip) {
}
