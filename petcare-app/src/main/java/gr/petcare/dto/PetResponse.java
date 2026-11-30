package gr.petcare.dto;

import java.time.LocalDate;

public record PetResponse(Long id, String name, String species, String breed, LocalDate birthDate,
                          String microchip, Long ownerId, String ownerName) {
}
