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

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
public class Vaccination {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    private Pet pet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "visit_id", nullable = false)
    private VisitRecord visit;

    @Column(nullable = false, length = 80)
    private String vaccine;

    @Column(nullable = false)
    private LocalDate administeredOn;

    private LocalDate nextDueOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RegistrySyncStatus registryStatus;

    /** Generated once, reused on every send so the registry can de-duplicate. */
    @Column(nullable = false, unique = true, length = 36)
    private String idempotencyKey;

    @Column(length = 40)
    private String registryReference;

    @Column(length = 255)
    private String lastSyncMessage;

    private Instant lastSyncAt;

    private int syncAttempts;

    protected Vaccination() {
    }

    public Vaccination(Pet pet, VisitRecord visit, String vaccine, LocalDate administeredOn, LocalDate nextDueOn) {
        this.pet = pet;
        this.visit = visit;
        this.vaccine = vaccine;
        this.administeredOn = administeredOn;
        this.nextDueOn = nextDueOn;
        this.idempotencyKey = UUID.randomUUID().toString();
        this.registryStatus = pet.getMicrochip() == null ? RegistrySyncStatus.NOT_APPLICABLE : RegistrySyncStatus.PENDING;
    }

    public boolean needsSync() {
        return registryStatus == RegistrySyncStatus.PENDING
                || registryStatus == RegistrySyncStatus.UNKNOWN
                || registryStatus == RegistrySyncStatus.FAILED;
    }

    public void recordSync(RegistrySyncStatus status, String reference, String message) {
        this.registryStatus = status;
        if (reference != null) {
            this.registryReference = reference;
        }
        this.lastSyncMessage = message;
        this.lastSyncAt = Instant.now();
        this.syncAttempts++;
    }

    public Long getId() { return id; }
    public Pet getPet() { return pet; }
    public VisitRecord getVisit() { return visit; }
    public String getVaccine() { return vaccine; }
    public LocalDate getAdministeredOn() { return administeredOn; }
    public LocalDate getNextDueOn() { return nextDueOn; }
    public RegistrySyncStatus getRegistryStatus() { return registryStatus; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRegistryReference() { return registryReference; }
    public String getLastSyncMessage() { return lastSyncMessage; }
    public Instant getLastSyncAt() { return lastSyncAt; }
    public int getSyncAttempts() { return syncAttempts; }
}
