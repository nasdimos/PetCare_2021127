package gr.petcare.repository;

import gr.petcare.domain.VisitRecord;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VisitRecordRepository extends JpaRepository<VisitRecord, Long> {

    @EntityGraph(attributePaths = {"appointment", "appointment.vet"})
    List<VisitRecord> findByAppointmentPetIdOrderByCreatedAtDesc(Long petId);

    Optional<VisitRecord> findByAppointmentId(Long appointmentId);
}
