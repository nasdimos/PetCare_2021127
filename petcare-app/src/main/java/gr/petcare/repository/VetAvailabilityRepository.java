package gr.petcare.repository;

import gr.petcare.domain.VetAvailability;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface VetAvailabilityRepository extends JpaRepository<VetAvailability, Long> {

    List<VetAvailability> findByVetIdOrderByDayOfWeekAscStartTimeAsc(Long vetId);

    @Modifying
    @Query("delete from VetAvailability a where a.vet.id = :vetId")
    void deleteByVetId(@Param("vetId") Long vetId);
}
