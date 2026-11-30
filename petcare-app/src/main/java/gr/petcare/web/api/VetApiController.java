package gr.petcare.web.api;

import gr.petcare.dto.AvailabilitySlot;
import gr.petcare.dto.DtoMapper;
import gr.petcare.dto.VaccinationResponse;
import gr.petcare.dto.VetResponse;
import gr.petcare.service.AvailabilityService;
import gr.petcare.service.CurrentUserService;
import gr.petcare.service.UserService;
import gr.petcare.service.VaccinationSyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Vets", description = "Vets, working hours and registry sync")
@ApiResponsesCommon
public class VetApiController {

    private final UserService users;
    private final AvailabilityService availability;
    private final VaccinationSyncService sync;
    private final CurrentUserService currentUser;
    private final DtoMapper mapper;

    public VetApiController(UserService users, AvailabilityService availability, VaccinationSyncService sync,
                            CurrentUserService currentUser, DtoMapper mapper) {
        this.users = users;
        this.availability = availability;
        this.sync = sync;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    @GetMapping("/vets")
    @Operation(summary = "List vets with their weekly working hours")
    public List<VetResponse> vets() {
        return users.listVets().stream().map(v -> mapper.toVetResponse(v, availability.forVet(v.getId()))).toList();
    }

    @GetMapping("/vets/{id}")
    @Operation(summary = "One vet with weekly working hours")
    public VetResponse vet(@PathVariable Long id) {
        return mapper.toVetResponse(users.getVet(id), availability.forVet(id));
    }

    @PutMapping("/vets/me/availability")
    @Operation(summary = "Replace my weekly working hours (vet)")
    public List<AvailabilitySlot> setAvailability(@Valid @RequestBody List<@Valid AvailabilitySlot> slots) {
        return availability.replace(currentUser.current(), slots).stream().map(mapper::toSlot).toList();
    }

    @PostMapping("/vaccinations/{id}/sync")
    @Operation(summary = "Re-send a vaccination to the pet registry (vet)",
            description = "Uses the same Idempotency-Key as before, so if the registry already recorded it, no duplicate is created.")
    public VaccinationResponse resync(@PathVariable Long id) {
        return mapper.toResponse(sync.resync(currentUser.current(), id));
    }
}
