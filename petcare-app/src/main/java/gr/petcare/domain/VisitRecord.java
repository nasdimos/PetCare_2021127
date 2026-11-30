package gr.petcare.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;

import java.time.Instant;

/** Clinical notes and treatment written by the vet when an appointment is completed. */
@Entity
public class VisitRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true)
    private Appointment appointment;

    @Column(nullable = false, length = 2000)
    private String notes;

    @Column(length = 1000)
    private String treatment;

    @Column(nullable = false)
    private Instant createdAt;

    protected VisitRecord() {
    }

    public VisitRecord(Appointment appointment, String notes, String treatment) {
        this.appointment = appointment;
        this.notes = notes;
        this.treatment = treatment;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Appointment getAppointment() { return appointment; }
    public String getNotes() { return notes; }
    public String getTreatment() { return treatment; }
    public Instant getCreatedAt() { return createdAt; }
}
