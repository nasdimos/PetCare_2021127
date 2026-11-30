package gr.petcare.service;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Vaccination;
import gr.petcare.dto.CompleteVisitRequest;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Orchestrates "complete visit": first the local ACID transaction, then (after commit) the remote
 * registry calls. If the registry fails, the visit stays completed locally and each vaccination
 * shows its sync status (FAILED/UNKNOWN) - the user is never told it succeeded remotely when it might not have.
 */
@Service
public class VisitWorkflowService {

    private final AppointmentService appointments;
    private final VaccinationSyncService sync;

    public VisitWorkflowService(AppointmentService appointments, VaccinationSyncService sync) {
        this.appointments = appointments;
        this.sync = sync;
    }

    public AppointmentService.CompletedVisit completeAndSync(AppUser vet, Long appointmentId, CompleteVisitRequest req) {
        AppointmentService.CompletedVisit done = appointments.completeVisit(vet, appointmentId, req); // committed here
        List<Vaccination> synced = done.vaccinations().stream().map(v -> sync.sync(v.getId())).toList();
        return new AppointmentService.CompletedVisit(done.visit(), synced);
    }
}
