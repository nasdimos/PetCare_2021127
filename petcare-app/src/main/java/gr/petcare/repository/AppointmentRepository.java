package gr.petcare.repository;

import gr.petcare.domain.Appointment;
import gr.petcare.domain.AppointmentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    @EntityGraph(attributePaths = {"pet", "pet.owner", "vet"})
    @Query("select a from Appointment a where a.id = :id")
    Optional<Appointment> findDetailed(@Param("id") Long id);

    @EntityGraph(attributePaths = {"pet", "vet"})
    List<Appointment> findByPetOwnerIdOrderByStartTimeDesc(Long ownerId);

    @EntityGraph(attributePaths = {"pet", "pet.owner", "vet"})
    List<Appointment> findByVetIdOrderByStartTimeAsc(Long vetId);

    @EntityGraph(attributePaths = {"vet"})
    List<Appointment> findByPetIdOrderByStartTimeDesc(Long petId);

    boolean existsByPetIdAndVetId(Long petId, Long vetId);

    @Query("""
            select count(a) > 0 from Appointment a
            where a.vet.id = :vetId and a.status in :active
              and a.startTime < :end and a.endTime > :start""")
    boolean vetHasOverlap(@Param("vetId") Long vetId, @Param("start") LocalDateTime start,
                          @Param("end") LocalDateTime end, @Param("active") Collection<AppointmentStatus> active);

    @Query("""
            select count(a) > 0 from Appointment a
            where a.pet.id = :petId and a.status in :active
              and a.startTime < :end and a.endTime > :start""")
    boolean petHasOverlap(@Param("petId") Long petId, @Param("start") LocalDateTime start,
                          @Param("end") LocalDateTime end, @Param("active") Collection<AppointmentStatus> active);

    @Query("select count(a) from Appointment a where a.pet.owner.id = :ownerId and a.status in :active and a.startTime > :now")
    long countUpcomingForOwner(@Param("ownerId") Long ownerId, @Param("now") LocalDateTime now,
                               @Param("active") Collection<AppointmentStatus> active);
}
