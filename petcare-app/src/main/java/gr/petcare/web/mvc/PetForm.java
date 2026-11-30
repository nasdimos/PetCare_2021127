package gr.petcare.web.mvc;

import gr.petcare.domain.Species;
import gr.petcare.dto.PetRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public class PetForm {
    @NotBlank @Size(max = 60) private String name;
    @NotNull private Species species;
    @Size(max = 60) private String breed;
    @PastOrPresent @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate birthDate;
    @Pattern(regexp = "^$|\\d{15}", message = "must be exactly 15 digits") private String microchip;

    public PetRequest toRequest() {
        return new PetRequest(name, species, breed, birthDate, microchip);
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Species getSpecies() { return species; }
    public void setSpecies(Species species) { this.species = species; }
    public String getBreed() { return breed; }
    public void setBreed(String breed) { this.breed = breed; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }
    public String getMicrochip() { return microchip; }
    public void setMicrochip(String microchip) { this.microchip = microchip; }
}
