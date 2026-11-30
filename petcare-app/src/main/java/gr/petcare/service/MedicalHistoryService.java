package gr.petcare.service;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Pet;
import gr.petcare.dto.DtoMapper;
import gr.petcare.dto.PetHistoryResponse;
import gr.petcare.repository.AppointmentRepository;
import gr.petcare.repository.VaccinationRepository;
import gr.petcare.repository.VisitRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds a pet's visit/vaccination history, applying the same visibility rules as {@link PetService}. */
@Service
public class MedicalHistoryService {

    private final PetService pets;
    private final VisitRecordRepository visits;
    private final VaccinationRepository vaccinations;
    private final AppointmentRepository appointments;
    private final DtoMapper mapper;

    public MedicalHistoryService(PetService pets, VisitRecordRepository visits, VaccinationRepository vaccinations,
                                 AppointmentRepository appointments, DtoMapper mapper) {
        this.pets = pets;
        this.visits = visits;
        this.vaccinations = vaccinations;
        this.appointments = appointments;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public PetHistoryResponse history(AppUser viewer, Long petId) {
        Pet pet = pets.getVisiblePet(viewer, petId); // 404 if not theirs
        return new PetHistoryResponse(
                mapper.toResponse(pet),
                visits.findByAppointmentPetIdOrderByCreatedAtDesc(petId).stream()
                        .map(v -> mapper.toResponse(v, vaccinations.findByVisitId(v.getId())))
                        .toList(),
                vaccinations.findByPetIdOrderByAdministeredOnDesc(petId).stream().map(mapper::toResponse).toList(),
                appointments.findByPetIdOrderByStartTimeDesc(petId).stream().map(mapper::toResponse).toList());
    }
}
