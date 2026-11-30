package gr.petcare.service;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Pet;
import gr.petcare.dto.PetRequest;
import gr.petcare.port.PetRegistryPort;
import gr.petcare.port.PetRegistryPort.MicrochipInfo;
import gr.petcare.repository.AppointmentRepository;
import gr.petcare.repository.PetRepository;
import gr.petcare.service.exception.BusinessRuleException;
import gr.petcare.service.exception.ConflictException;
import gr.petcare.service.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PetService {

    private static final Logger log = LoggerFactory.getLogger(PetService.class);

    private final PetRepository pets;
    private final AppointmentRepository appointments;
    private final PetRegistryPort registry;

    public PetService(PetRepository pets, AppointmentRepository appointments, PetRegistryPort registry) {
        this.pets = pets;
        this.appointments = appointments;
        this.registry = registry;
    }

    /**
     * Registers a pet. If a microchip is given it is verified with the external registry (GET) first.
     * The remote call happens before (outside) the DB write so no connection/transaction is held open
     * while we wait on the network. If the registry is down, the pet is NOT saved and the caller gets
     * 503/504 (see ApiExceptionHandler) - we do not store unverified chips.
     */
    public Pet registerPet(AppUser owner, PetRequest req) {
        if (!owner.isOwner()) {
            throw new AccessDeniedException("Only pet owners can register pets");
        }
        String chip = req.microchip() == null || req.microchip().isBlank() ? null : req.microchip();
        if (chip != null) {
            if (pets.existsByMicrochip(chip)) {
                throw new ConflictException("MICROCHIP_IN_USE", "This microchip is already registered in PetCare");
            }
            MicrochipInfo info = registry.lookupMicrochip(chip)
                    .orElseThrow(() -> new BusinessRuleException("MICROCHIP_UNKNOWN",
                            "Microchip " + chip + " is not registered in the national pet registry"));
            if (!info.active()) {
                throw new BusinessRuleException("MICROCHIP_NOT_ACTIVE",
                        "Microchip " + chip + " has registry status " + info.status());
            }
            if (!info.species().equalsIgnoreCase(req.species().name())) {
                throw new BusinessRuleException("MICROCHIP_SPECIES_MISMATCH",
                        "The registry lists this microchip as " + info.species() + ", not " + req.species());
            }
        }
        try {
            Pet saved = pets.saveAndFlush(new Pet(owner, req.name().trim(), req.species(),
                    blankToNull(req.breed()), req.birthDate(), chip));
            log.info("Registered pet {} for owner {} (microchip {})", saved.getId(), owner.getId(), chip == null ? "none" : "verified");
            return saved;
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("MICROCHIP_IN_USE", "This microchip is already registered in PetCare");
        }
    }

    @Transactional(readOnly = true)
    public List<Pet> listOwnPets(AppUser owner) {
        return pets.findByOwnerIdOrderByName(owner.getId());
    }

    /** Owners see only their own pets; vets see pets that have (had) an appointment with them. Others get 404. */
    @Transactional(readOnly = true)
    public Pet getVisiblePet(AppUser viewer, Long petId) {
        Pet pet = pets.findById(petId).orElseThrow(() -> new NotFoundException("Pet " + petId + " not found"));
        boolean allowed = viewer.isOwner()
                ? pet.isOwnedBy(viewer)
                : appointments.existsByPetIdAndVetId(petId, viewer.getId());
        if (!allowed) {
            // Same answer as "does not exist": no information leak about other people's pets.
            throw new NotFoundException("Pet " + petId + " not found");
        }
        pet.getOwner().getFullName(); // initialise for mapping outside the transaction
        return pet;
    }

    @Transactional(readOnly = true)
    public Pet getOwnPet(AppUser owner, Long petId) {
        return pets.findById(petId)
                .filter(p -> p.isOwnedBy(owner))
                .orElseThrow(() -> new NotFoundException("Pet " + petId + " not found"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
