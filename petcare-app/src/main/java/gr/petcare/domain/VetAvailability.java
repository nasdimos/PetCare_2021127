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

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** A weekly working window of a vet, e.g. MONDAY 09:00-17:00. */
@Entity
public class VetAvailability {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vet_id", nullable = false)
    private AppUser vet;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DayOfWeek dayOfWeek;

    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private LocalTime endTime;

    protected VetAvailability() {
    }

    public VetAvailability(AppUser vet, DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime) {
        this.vet = vet;
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public boolean covers(LocalDateTime start, LocalDateTime end) {
        return start.getDayOfWeek() == dayOfWeek
                && start.toLocalDate().equals(end.toLocalDate())
                && !start.toLocalTime().isBefore(startTime)
                && !end.toLocalTime().isAfter(endTime);
    }

    public Long getId() { return id; }
    public AppUser getVet() { return vet; }
    public DayOfWeek getDayOfWeek() { return dayOfWeek; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
}
