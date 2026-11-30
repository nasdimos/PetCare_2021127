package gr.petcare.port;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Port to the external national pet registry. The domain/services depend only on this interface;
 * the HTTP details live in {@code gr.petcare.adapter.registry.HttpPetRegistryAdapter}.
 */
public interface PetRegistryPort {

    record MicrochipInfo(String chipNumber, String species, String breed, String status) {
        public boolean active() {
            return "ACTIVE".equals(status);
        }
    }

    record VaccinationCommand(String idempotencyKey, String chipNumber, String vaccine,
                              LocalDate administeredOn, String veterinarian) {
    }

    record VaccinationReceipt(String registrationId, boolean replayed) {
    }

    /**
     * Safe, idempotent read (HTTP GET). Retried on transient failures.
     *
     * @return empty if the registry says the chip is not registered (404).
     * @throws RegistryException         if the registry is slow, down or answers outside its contract.
     */
    Optional<MicrochipInfo> lookupMicrochip(String chipNumber);

    /**
     * Mutation (HTTP POST, bearer-token protected). The idempotency key makes re-sending safe.
     *
     * @throws RegistryRejectedException if the registry refuses it for a business reason (4xx).
     * @throws RegistryException         on timeout/unavailability/invalid response.
     */
    VaccinationReceipt registerVaccination(VaccinationCommand command);
}
