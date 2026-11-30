package gr.petcare.repository;

import gr.petcare.domain.Pet;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PetRepository extends JpaRepository<Pet, Long> {

    List<Pet> findByOwnerIdOrderByName(Long ownerId);

    boolean existsByMicrochip(String microchip);
}
