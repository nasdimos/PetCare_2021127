package gr.petcare.service;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.RegistrySyncStatus;
import gr.petcare.domain.Vaccination;
import gr.petcare.port.PetRegistryPort;
import gr.petcare.port.RegistryException;
import gr.petcare.port.RegistryRejectedException;
import gr.petcare.repository.VaccinationRepository;
import gr.petcare.service.exception.ConflictException;
import gr.petcare.service.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Sends vaccinations to the external registry (POST) and records the outcome locally.
 * Not transactional on purpose: no DB transaction is held open while waiting on the network.
 */
@Service
public class VaccinationSyncService {

    private static final Logger log = LoggerFactory.getLogger(VaccinationSyncService.class);

    private final VaccinationRepository vaccinations;
    private final PetRegistryPort registry;

    public VaccinationSyncService(VaccinationRepository vaccinations, PetRegistryPort registry) {
        this.vaccinations = vaccinations;
        this.registry = registry;
    }

    /** Manual re-send by the vet who gave the vaccination (e.g. after an UNKNOWN outcome). */
    public Vaccination resync(AppUser vet, Long vaccinationId) {
        Vaccination v = vaccinations.findDetailed(vaccinationId)
                .filter(x -> vet.isVet() && x.getVisit().getAppointment().getVet().getId().equals(vet.getId()))
                .orElseThrow(() -> new NotFoundException("Vaccination " + vaccinationId + " not found"));
        if (!vet.isVet()) {
            throw new AccessDeniedException("Only vets can sync vaccinations");
        }
        if (!v.needsSync()) {
            throw new ConflictException("NOTHING_TO_SYNC", "Vaccination is " + v.getRegistryStatus() + "; nothing to send");
        }
        return sync(v);
    }

    public Vaccination sync(Long vaccinationId) {
        return sync(vaccinations.findDetailed(vaccinationId)
                .orElseThrow(() -> new NotFoundException("Vaccination " + vaccinationId + " not found")));
    }

    private Vaccination sync(Vaccination v) {
        if (!v.needsSync()) {
            return v;
        }
        var cmd = new PetRegistryPort.VaccinationCommand(v.getIdempotencyKey(), v.getPet().getMicrochip(),
                v.getVaccine(), v.getAdministeredOn(), v.getVisit().getAppointment().getVet().getFullName());
        try {
            var receipt = registry.registerVaccination(cmd);
            v.recordSync(RegistrySyncStatus.SYNCED, receipt.registrationId(),
                    receipt.replayed() ? "Registry already had it (same request key) - no duplicate created" : "Recorded by registry");
        } catch (RegistryRejectedException e) {
            v.recordSync(RegistrySyncStatus.REJECTED, null, "Registry rejected: " + e.getCode() + " - " + e.getMessage());
        } catch (RegistryException e) {
            RegistrySyncStatus status = switch (e.getKind()) {
                // We sent the POST and got no answer: it may or may not have been recorded remotely.
                case TIMEOUT, INVALID_RESPONSE -> RegistrySyncStatus.UNKNOWN;
                // Nothing was accepted (connection refused / 5xx after bounded retries).
                case UNAVAILABLE -> RegistrySyncStatus.FAILED;
            };
            v.recordSync(status, null, e.getMessage());
        }
        log.info("Vaccination {} key={} -> {} ({})", v.getId(), v.getIdempotencyKey(), v.getRegistryStatus(), v.getLastSyncMessage());
        return vaccinations.save(v);
    }
}
