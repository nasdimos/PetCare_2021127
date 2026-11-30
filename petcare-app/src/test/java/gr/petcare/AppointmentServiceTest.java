package gr.petcare;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Appointment;
import gr.petcare.domain.AppointmentStatus;
import gr.petcare.domain.Pet;
import gr.petcare.dto.AppointmentRequest;
import gr.petcare.dto.CompleteVisitRequest;
import gr.petcare.dto.VaccinationInput;
import gr.petcare.repository.AppointmentRepository;
import gr.petcare.repository.VaccinationRepository;
import gr.petcare.repository.VisitRecordRepository;
import gr.petcare.service.AppointmentService;
import gr.petcare.service.exception.BusinessRuleException;
import gr.petcare.service.exception.ConflictException;
import gr.petcare.service.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static gr.petcare.TestFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Business rules, transaction rollback and concurrency of appointments (H2, fixed clock). */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestFixtures.FixedClock.class)
class AppointmentServiceTest {

    @Autowired TestFixtures fx;
    @Autowired AppointmentService service;
    @Autowired AppointmentRepository appointments;
    @Autowired VisitRecordRepository visits;
    @Autowired VaccinationRepository vaccinations;

    AppUser maria, nikos, vet;
    Pet rex, max;

    @BeforeEach
    void setUp() {
        fx.clear();
        maria = fx.owner("maria");
        nikos = fx.owner("nikos");
        vet = fx.vet("vet1");
        rex = fx.pet(maria, "Rex", null);
        max = fx.pet(nikos, "Max", null);
    }

    private AppointmentRequest req(Pet pet, LocalDateTime start) {
        return new AppointmentRequest(pet.getId(), vet.getId(), start, "check-up");
    }

    // ---- Rule 1: no overlapping appointments ----

    @Test
    void bookingValidSlotSucceeds() {
        Appointment a = service.book(maria, req(rex, NOW.plusHours(3)));
        assertThat(a.getStatus()).isEqualTo(AppointmentStatus.REQUESTED);
        assertThat(a.getEndTime()).isEqualTo(NOW.plusHours(3).plusMinutes(30));
    }

    @Test
    void overlappingAppointmentForSameVetIsRejected() {
        service.book(maria, req(rex, NOW.plusHours(3)));
        assertThatThrownBy(() -> service.book(nikos, req(max, NOW.plusHours(3))))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "SLOT_TAKEN");
    }

    @Test
    void cancelledSlotCanBeBookedAgain() {
        Appointment a = service.book(maria, req(rex, NOW.plusDays(2)));
        service.cancel(maria, a.getId(), "changed plans");
        assertThat(service.book(nikos, req(max, NOW.plusDays(2))).getId()).isNotNull();
    }

    @Test
    void concurrentBookingsOfTheLastSlotOnlyOneWins() throws Exception {
        LocalDateTime slot = NOW.plusHours(4);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Callable<String>> tasks = List.of(
                () -> { start.await(); return attempt(maria, rex, slot); },
                () -> { start.await(); return attempt(nikos, max, slot); });
        List<Future<String>> results = new ArrayList<>();
        for (Callable<String> t : tasks) results.add(pool.submit(t));
        start.countDown();
        List<String> outcomes = new ArrayList<>();
        for (Future<String> f : results) outcomes.add(f.get());
        pool.shutdown();

        assertThat(outcomes).containsExactlyInAnyOrder("OK", "SLOT_TAKEN");
        assertThat(appointments.findByVetIdOrderByStartTimeAsc(vet.getId())).hasSize(1);
    }

    private String attempt(AppUser owner, Pet pet, LocalDateTime slot) {
        try {
            service.book(owner, req(pet, slot));
            return "OK";
        } catch (ConflictException e) {
            return e.getCode();
        }
    }

    // ---- Rule 2: minimum intervals for specific actions ----

    @Test
    void bookingLessThanTwoHoursAheadIsRejected() {
        assertThatThrownBy(() -> service.book(maria, req(rex, NOW.plusHours(1))))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "BOOKING_TOO_LATE");
    }

    @Test
    void ownerCannotCancelWithin24Hours_butVetCan() {
        Appointment a = service.book(maria, req(rex, NOW.plusHours(5)));
        assertThatThrownBy(() -> service.cancel(maria, a.getId(), null))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "CANCELLATION_TOO_LATE");
        assertThat(service.cancel(vet, a.getId(), "vet sick").getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
    }

    @Test
    void bookingOutsideWorkingHoursOrUnalignedIsRejected() {
        assertThatThrownBy(() -> service.book(maria, req(rex, NOW.plusDays(6)))) // Sunday
                .hasFieldOrPropertyWithValue("code", "OUTSIDE_AVAILABILITY");
        assertThatThrownBy(() -> service.book(maria, req(rex, NOW.plusHours(3).plusMinutes(10))))
                .hasFieldOrPropertyWithValue("code", "SLOT_NOT_ALIGNED");
    }

    // ---- Rule 3: owner can only act on own data ----

    @Test
    void ownerCannotBookForSomeoneElsesPet() {
        assertThatThrownBy(() -> service.book(maria, req(max, NOW.plusHours(3))))
                .isInstanceOf(NotFoundException.class);
    }

    // ---- Transaction: complete visit is all-or-nothing ----

    @Test
    void completeVisitCommitsAllRelatedWrites() {
        Appointment a = fx.confirmedAppointment(rex, vet, NOW.minusHours(1));
        var done = service.completeVisit(vet, a.getId(), new CompleteVisitRequest("ok", "none",
                List.of(new VaccinationInput("Rabies", LocalDate.of(2027, 12, 7)))));
        assertThat(appointments.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AppointmentStatus.COMPLETED);
        assertThat(visits.findByAppointmentId(a.getId())).isPresent();
        assertThat(done.vaccinations()).hasSize(1);
    }

    @Test
    void completeVisitRollsBackEverythingWhenALaterRuleFails() {
        // Rex already got Parvo 5 days ago (from an earlier visit)
        Appointment earlier = fx.confirmedAppointment(rex, vet, NOW.minusDays(5));
        service.completeVisit(vet, earlier.getId(), new CompleteVisitRequest("first", null,
                List.of(new VaccinationInput("Parvo", null))));
        long visitsBefore = visits.count();
        long vaccinationsBefore = vaccinations.count();

        Appointment a = fx.confirmedAppointment(rex, vet, NOW.minusHours(1));
        // First vaccination is fine, second violates REVACCINATION_TOO_SOON -> exception after several writes were flushed
        assertThatThrownBy(() -> service.completeVisit(vet, a.getId(), new CompleteVisitRequest("notes", null, List.of(
                new VaccinationInput("Rabies", null),
                new VaccinationInput("Parvo", null)))))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "REVACCINATION_TOO_SOON");

        // Nothing from the failed transaction survived
        assertThat(appointments.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(visits.findByAppointmentId(a.getId())).isEmpty();
        assertThat(visits.count()).isEqualTo(visitsBefore);
        assertThat(vaccinations.count()).isEqualTo(vaccinationsBefore);
    }

    @Test
    void cannotCompleteAnotherVetsAppointmentOrAFutureOne() {
        AppUser otherVet = fx.vet("vet2");
        Appointment a = fx.confirmedAppointment(rex, vet, NOW.minusHours(1));
        assertThatThrownBy(() -> service.completeVisit(otherVet, a.getId(), new CompleteVisitRequest("x", null, null)))
                .isInstanceOf(NotFoundException.class);
        Appointment future = fx.confirmedAppointment(rex, vet, NOW.plusDays(1));
        assertThatThrownBy(() -> service.completeVisit(vet, future.getId(), new CompleteVisitRequest("x", null, null)))
                .hasFieldOrPropertyWithValue("code", "VISIT_NOT_STARTED");
    }
}
