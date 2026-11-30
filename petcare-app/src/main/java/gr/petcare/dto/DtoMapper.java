package gr.petcare.dto;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Appointment;
import gr.petcare.domain.Pet;
import gr.petcare.domain.Vaccination;
import gr.petcare.domain.VetAvailability;
import gr.petcare.domain.VisitRecord;
import org.springframework.stereotype.Component;

import java.util.List;

/** Converts entities to API DTOs so that JPA entities never leave the service layer as JSON. */
@Component
public class DtoMapper {

    public UserResponse toResponse(AppUser u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getRole().name());
    }

    public PetResponse toResponse(Pet p) {
        return new PetResponse(p.getId(), p.getName(), p.getSpecies().name(), p.getBreed(), p.getBirthDate(),
                p.getMicrochip(), p.getOwner().getId(), p.getOwner().getFullName());
    }

    public AppointmentResponse toResponse(Appointment a) {
        return new AppointmentResponse(a.getId(), a.getPet().getId(), a.getPet().getName(),
                a.getVet().getId(), a.getVet().getFullName(), a.getStartTime(), a.getEndTime(),
                a.getStatus().name(), a.getReason(), a.getCancellationReason());
    }

    public VaccinationResponse toResponse(Vaccination v) {
        return new VaccinationResponse(v.getId(), v.getPet().getId(), v.getVaccine(), v.getAdministeredOn(),
                v.getNextDueOn(), v.getRegistryStatus().name(), v.getRegistryReference(), v.getLastSyncMessage(),
                v.getLastSyncAt(), v.getSyncAttempts());
    }

    public VisitResponse toResponse(VisitRecord r, List<Vaccination> vaccinations) {
        Appointment a = r.getAppointment();
        return new VisitResponse(r.getId(), a.getId(), a.getStartTime(), a.getVet().getFullName(),
                r.getNotes(), r.getTreatment(), r.getCreatedAt(),
                vaccinations.stream().map(this::toResponse).toList());
    }

    public AvailabilitySlot toSlot(VetAvailability a) {
        return new AvailabilitySlot(a.getDayOfWeek(), a.getStartTime(), a.getEndTime());
    }

    public VetResponse toVetResponse(AppUser vet, List<VetAvailability> availability) {
        return new VetResponse(vet.getId(), vet.getFullName(), availability.stream().map(this::toSlot).toList());
    }
}
