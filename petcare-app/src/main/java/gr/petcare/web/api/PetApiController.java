package gr.petcare.web.api;

import gr.petcare.dto.ApiError;
import gr.petcare.dto.DtoMapper;
import gr.petcare.dto.PetHistoryResponse;
import gr.petcare.dto.PetRequest;
import gr.petcare.dto.PetResponse;
import gr.petcare.service.CurrentUserService;
import gr.petcare.service.MedicalHistoryService;
import gr.petcare.service.PetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/pets")
@Tag(name = "Pets", description = "Owner's pets and their medical history")
@ApiResponsesCommon
public class PetApiController {

    private final PetService pets;
    private final MedicalHistoryService history;
    private final CurrentUserService currentUser;
    private final DtoMapper mapper;

    public PetApiController(PetService pets, MedicalHistoryService history, CurrentUserService currentUser, DtoMapper mapper) {
        this.pets = pets;
        this.history = history;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    @GetMapping
    @Operation(summary = "List my pets (owner)")
    public List<PetResponse> list() {
        return pets.listOwnPets(currentUser.current()).stream().map(mapper::toResponse).toList();
    }

    @PostMapping
    @Operation(summary = "Register a pet (owner)",
            description = "If a microchip is given it is verified with the external pet registry (GET). "
                    + "If the registry is unavailable the pet is not saved (503/504).")
    @ApiResponse(responseCode = "201", description = "Pet registered")
    @ApiResponse(responseCode = "409", description = "Microchip already used", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "422", description = "Microchip unknown / not active / wrong species", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "503", description = "Registry unavailable", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "504", description = "Registry timeout", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<PetResponse> create(@Valid @RequestBody PetRequest req) {
        PetResponse body = mapper.toResponse(pets.registerPet(currentUser.current(), req));
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").build(body.id())).body(body);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a pet", description = "Owners: only their own pets. Vets: pets that have an appointment with them. Otherwise 404.")
    public PetResponse get(@PathVariable Long id) {
        return mapper.toResponse(pets.getVisiblePet(currentUser.current(), id));
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Visit and vaccination history of a pet", description = "Same visibility rules as GET /api/pets/{id}.")
    public PetHistoryResponse history(@PathVariable Long id) {
        return history.history(currentUser.current(), id);
    }
}
