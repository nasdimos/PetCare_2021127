package gr.petcare.web.api;

import gr.petcare.dto.ApiError;
import gr.petcare.dto.AppointmentRequest;
import gr.petcare.dto.AppointmentResponse;
import gr.petcare.dto.CancelRequest;
import gr.petcare.dto.CompleteVisitRequest;
import gr.petcare.dto.DtoMapper;
import gr.petcare.dto.VisitResponse;
import gr.petcare.service.AppointmentService;
import gr.petcare.service.CurrentUserService;
import gr.petcare.service.VisitWorkflowService;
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
@RequestMapping("/api/appointments")
@Tag(name = "Appointments", description = "Booking, confirmation, cancellation and completion of visits")
@ApiResponsesCommon
public class AppointmentApiController {

    private final AppointmentService appointments;
    private final VisitWorkflowService visitWorkflow;
    private final CurrentUserService currentUser;
    private final DtoMapper mapper;

    public AppointmentApiController(AppointmentService appointments, VisitWorkflowService visitWorkflow,
                                    CurrentUserService currentUser, DtoMapper mapper) {
        this.appointments = appointments;
        this.visitWorkflow = visitWorkflow;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    @GetMapping
    @Operation(summary = "My appointments", description = "Owners: appointments of their pets. Vets: their schedule.")
    public List<AppointmentResponse> list() {
        return appointments.listFor(currentUser.current()).stream().map(mapper::toResponse).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one appointment (only if it is yours)")
    public AppointmentResponse get(@PathVariable Long id) {
        return mapper.toResponse(appointments.getFor(currentUser.current(), id));
    }

    @PostMapping
    @Operation(summary = "Book an appointment (owner)",
            description = "Rules: start on a 30-minute boundary, at least 2 hours ahead, inside the vet's working hours, "
                    + "no overlap for the vet or the pet (enforced with a row lock and a unique constraint).")
    @ApiResponse(responseCode = "201", description = "Booked (status REQUESTED)")
    @ApiResponse(responseCode = "409", description = "Slot taken / pet busy", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "422", description = "Business rule violated", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<AppointmentResponse> book(@Valid @RequestBody AppointmentRequest req) {
        AppointmentResponse body = mapper.toResponse(appointments.book(currentUser.current(), req));
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").build(body.id())).body(body);
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm a requested appointment (vet)")
    @ApiResponse(responseCode = "409", description = "Not in REQUESTED state", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public AppointmentResponse confirm(@PathVariable Long id) {
        return mapper.toResponse(appointments.confirm(currentUser.current(), id));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel an appointment", description = "Owners up to 24 h before; vets at any time.")
    @ApiResponse(responseCode = "409", description = "Already cancelled/completed", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "422", description = "Too late for the owner to cancel", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public AppointmentResponse cancel(@PathVariable Long id, @Valid @RequestBody(required = false) CancelRequest req) {
        return mapper.toResponse(appointments.cancel(currentUser.current(), id, req == null ? null : req.reason()));
    }

    @PostMapping("/{id}/complete")
    @Operation(summary = "Complete a visit with notes, treatment and vaccinations (vet)",
            description = "One local transaction updates the appointment and creates the visit record and vaccinations; "
                    + "any rule violation rolls everything back. After commit, vaccinations of micro-chipped pets are sent to "
                    + "the external registry (POST, token-protected, idempotent). Each vaccination reports its registryStatus: "
                    + "SYNCED, FAILED (registry unavailable, nothing recorded) or UNKNOWN (timeout: may have been recorded; "
                    + "re-send with POST /api/vaccinations/{id}/sync, which is safe).")
    @ApiResponse(responseCode = "200", description = "Visit recorded")
    @ApiResponse(responseCode = "409", description = "Appointment not CONFIRMED", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "422", description = "Rule violated; nothing was saved", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public VisitResponse complete(@PathVariable Long id, @Valid @RequestBody CompleteVisitRequest req) {
        var done = visitWorkflow.completeAndSync(currentUser.current(), id, req);
        return mapper.toResponse(done.visit(), done.vaccinations());
    }
}
