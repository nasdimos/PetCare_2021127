package gr.petcare;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Appointment;
import gr.petcare.domain.AppointmentStatus;
import gr.petcare.domain.Pet;
import gr.petcare.domain.RegistrySyncStatus;
import gr.petcare.domain.Vaccination;
import gr.petcare.dto.CompleteVisitRequest;
import gr.petcare.dto.VaccinationInput;
import gr.petcare.port.PetRegistryPort;
import gr.petcare.port.RegistryException;
import gr.petcare.port.RegistryRejectedException;
import gr.petcare.repository.AppointmentRepository;
import gr.petcare.service.VaccinationSyncService;
import gr.petcare.service.VisitWorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static gr.petcare.TestFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Local commit first, then remote POST; the remote outcome is recorded honestly per vaccination. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestFixtures.FixedClock.class)
class VisitWorkflowTest {

    @Autowired TestFixtures fx;
    @Autowired VisitWorkflowService workflow;
    @Autowired VaccinationSyncService sync;
    @Autowired AppointmentRepository appointments;
    @MockitoBean PetRegistryPort registry;

    AppUser vet;
    Pet chipped, unchipped;

    @BeforeEach
    void setUp() {
        fx.clear();
        AppUser owner = fx.owner("maria");
        vet = fx.vet("vet1");
        chipped = fx.pet(owner, "Rex", "900000000000001");
        unchipped = fx.pet(owner, "Bob", null);
    }

    private Vaccination completeWithRabies(Pet pet) {
        Appointment a = fx.confirmedAppointment(pet, vet, NOW.minusHours(1));
        var done = workflow.completeAndSync(vet, a.getId(),
                new CompleteVisitRequest("ok", null, List.of(new VaccinationInput("Rabies", null))));
        assertThat(appointments.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AppointmentStatus.COMPLETED);
        return done.vaccinations().get(0);
    }

    @Test
    void successfulSyncStoresRegistryReference() {
        when(registry.registerVaccination(any())).thenReturn(new PetRegistryPort.VaccinationReceipt("REG-000007", false));
        Vaccination v = completeWithRabies(chipped);
        assertThat(v.getRegistryStatus()).isEqualTo(RegistrySyncStatus.SYNCED);
        assertThat(v.getRegistryReference()).isEqualTo("REG-000007");
    }

    @Test
    void timeoutLeavesVisitCommittedAndMarksOutcomeUnknown_thenResyncUsesSameKey() {
        when(registry.registerVaccination(any()))
                .thenThrow(new RegistryException(RegistryException.Kind.TIMEOUT, "no answer in 2000 ms", null))
                .thenReturn(new PetRegistryPort.VaccinationReceipt("REG-000001", true));

        Vaccination v = completeWithRabies(chipped);
        assertThat(v.getRegistryStatus()).isEqualTo(RegistrySyncStatus.UNKNOWN);

        Vaccination after = sync.resync(vet, v.getId());
        assertThat(after.getRegistryStatus()).isEqualTo(RegistrySyncStatus.SYNCED);
        assertThat(after.getLastSyncMessage()).contains("no duplicate");

        ArgumentCaptor<PetRegistryPort.VaccinationCommand> sent = ArgumentCaptor.forClass(PetRegistryPort.VaccinationCommand.class);
        verify(registry, times(2)).registerVaccination(sent.capture());
        assertThat(sent.getAllValues().get(0).idempotencyKey()).isEqualTo(sent.getAllValues().get(1).idempotencyKey());
    }

    @Test
    void unavailableRegistryMarksFailed() {
        when(registry.registerVaccination(any()))
                .thenThrow(new RegistryException(RegistryException.Kind.UNAVAILABLE, "HTTP 503", null));
        assertThat(completeWithRabies(chipped).getRegistryStatus()).isEqualTo(RegistrySyncStatus.FAILED);
    }

    @Test
    void businessRejectionMarksRejected() {
        when(registry.registerVaccination(any()))
                .thenThrow(new RegistryRejectedException(422, "CHIP_NOT_ACTIVE", "lost"));
        assertThat(completeWithRabies(chipped).getRegistryStatus()).isEqualTo(RegistrySyncStatus.REJECTED);
    }

    @Test
    void petWithoutMicrochipIsNeverSentToRegistry() {
        Vaccination v = completeWithRabies(unchipped);
        assertThat(v.getRegistryStatus()).isEqualTo(RegistrySyncStatus.NOT_APPLICABLE);
        verify(registry, times(0)).registerVaccination(any());
    }
}
