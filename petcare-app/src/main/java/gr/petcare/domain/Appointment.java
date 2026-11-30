package gr.petcare.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * A visit of a pet to a vet in a fixed-length, aligned time slot.
 * <p>
 * {@code activeSlot} equals {@code startTime} while the appointment is active and is NULL once it is
 * cancelled or completed. The unique constraints on (vet, activeSlot) and (pet, activeSlot) make the
 * database itself reject two overlapping active appointments, even if two transactions race past the
 * service-level check. NULLs never collide, so cancelled slots can be booked again.
 */
@Entity
@Table(uniqueConstraints = {
        @UniqueConstraint(name = "uk_appointment_vet_slot", columnNames = {"vet_id", "active_slot"}),
        @UniqueConstraint(name = "uk_appointment_pet_slot", columnNames = {"pet_id", "active_slot"})
})
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    private Pet pet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vet_id", nullable = false)
    private AppUser vet;

    @Column(nullable = false)
    private LocalDateTime startTime;

    @Column(nullable = false)
    private LocalDateTime endTime;

    @Column(name = "active_slot")
    private LocalDateTime activeSlot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private AppointmentStatus status;

    @Column(length = 255)
    private String reason;

    @Column(length = 255)
    private String cancellationReason;

    @Column(nullable = false)
    private Instant createdAt;

    @Version
    private long version;

    protected Appointment() {
    }

    public Appointment(Pet pet, AppUser vet, LocalDateTime startTime, LocalDateTime endTime, String reason) {
        this.pet = pet;
        this.vet = vet;
        this.startTime = startTime;
        this.endTime = endTime;
        this.reason = reason;
        this.status = AppointmentStatus.REQUESTED;
        this.activeSlot = startTime;
        this.createdAt = Instant.now();
    }

    public void confirm() {
        this.status = AppointmentStatus.CONFIRMED;
    }

    public void cancel(String reason) {
        this.status = AppointmentStatus.CANCELLED;
        this.cancellationReason = reason;
        this.activeSlot = null;
    }

    public void complete() {
        this.status = AppointmentStatus.COMPLETED;
        this.activeSlot = null;
    }

    public Long getId() { return id; }
    public Pet getPet() { return pet; }
    public AppUser getVet() { return vet; }
    public LocalDateTime getStartTime() { return startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public AppointmentStatus getStatus() { return status; }
    public String getReason() { return reason; }
    public String getCancellationReason() { return cancellationReason; }
    public Instant getCreatedAt() { return createdAt; }
}
