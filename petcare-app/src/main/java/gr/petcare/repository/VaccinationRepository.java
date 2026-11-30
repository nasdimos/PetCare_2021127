package gr.petcare.repository;

import gr.petcare.domain.Vaccination;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface VaccinationRepository extends JpaRepository<Vaccination, Long> {

    List<Vaccination> findByPetIdOrderByAdministeredOnDesc(Long petId);

    List<Vaccination> findByVisitId(Long visitId);

    @EntityGraph(attributePaths = {"pet", "pet.owner", "visit", "visit.appointment", "visit.appointment.vet"})
    @Query("select v from Vaccination v where v.id = :id")
    Optional<Vaccination> findDetailed(@Param("id") Long id);

    @Query("""
            select count(v) > 0 from Vaccination v
            where v.pet.id = :petId and lower(v.vaccine) = lower(:vaccine)
              and v.administeredOn > :since""")
    boolean givenSince(@Param("petId") Long petId, @Param("vaccine") String vaccine, @Param("since") LocalDate since);
}
