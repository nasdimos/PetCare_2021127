package gr.petcare.registry;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory state of the registry. The registry owns this data; PetCare never sees it directly.
 */
@Component
public class RegistryStore {

    /** What a stored idempotency key maps to: the original request and its result. */
    public record IdempotentEntry(VaccinationRequest request, VaccinationRegistration result) {
    }

    /** Outcome of a vaccination write. {@code replayed} is true when the key was already used with the same payload. */
    public record WriteResult(VaccinationRegistration registration, boolean replayed) {
    }

    public static class IdempotencyConflictException extends RuntimeException {
        public IdempotencyConflictException() {
            super("Idempotency-Key was already used with a different payload");
        }
    }

    private final Map<String, MicrochipRecord> chips = new ConcurrentHashMap<>();
    private final Map<String, IdempotentEntry> byKey = new ConcurrentHashMap<>();
    private final Map<String, VaccinationRegistration> registrations = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public RegistryStore() {
        // Seed data that matches the PetCare demo pets.
        add(new MicrochipRecord("900000000000001", "DOG", "Labrador", "ACTIVE"));
        add(new MicrochipRecord("900000000000002", "CAT", "European Shorthair", "ACTIVE"));
        add(new MicrochipRecord("900000000000003", "DOG", "Beagle", "ACTIVE"));
        add(new MicrochipRecord("900000000000004", "CAT", "Siamese", "ACTIVE"));
        add(new MicrochipRecord("900000000000005", "DOG", "Mixed", "ACTIVE"));
        add(new MicrochipRecord("900000000000006", "RABBIT", "Dwarf", "ACTIVE"));
        add(new MicrochipRecord("900000000000009", "DOG", "Husky", "REPORTED_LOST"));
    }

    private void add(MicrochipRecord record) {
        chips.put(record.chipNumber(), record);
    }

    public Optional<MicrochipRecord> findChip(String chipNumber) {
        return Optional.ofNullable(chips.get(chipNumber));
    }

    /**
     * Records a vaccination exactly once per idempotency key. A repeated key with the same payload
     * returns the original registration; with a different payload it is a conflict.
     */
    public synchronized WriteResult recordVaccination(String idempotencyKey, VaccinationRequest request) {
        IdempotentEntry existing = byKey.get(idempotencyKey);
        if (existing != null) {
            if (!existing.request().equals(request)) {
                throw new IdempotencyConflictException();
            }
            return new WriteResult(existing.result(), true);
        }
        String id = "REG-%06d".formatted(sequence.incrementAndGet());
        VaccinationRegistration registration = new VaccinationRegistration(
                id, request.chipNumber(), request.vaccine(), request.administeredOn(),
                request.veterinarian(), Instant.now());
        registrations.put(id, registration);
        byKey.put(idempotencyKey, new IdempotentEntry(request, registration));
        return new WriteResult(registration, false);
    }

    public List<VaccinationRegistration> vaccinationsFor(String chipNumber) {
        return registrations.values().stream()
                .filter(r -> r.chipNumber().equals(chipNumber))
                .sorted((a, b) -> a.registrationId().compareTo(b.registrationId()))
                .toList();
    }

    public int registrationCount() {
        return registrations.size();
    }
}
