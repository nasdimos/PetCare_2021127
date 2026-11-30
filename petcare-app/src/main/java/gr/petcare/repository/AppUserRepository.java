package gr.petcare.repository;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    List<AppUser> findByRoleOrderByFullName(Role role);

    /** SELECT ... FOR UPDATE on the vet row: serialises concurrent bookings for the same vet. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.id = :id and u.role = gr.petcare.domain.Role.VET")
    Optional<AppUser> lockVet(@Param("id") Long id);
}
