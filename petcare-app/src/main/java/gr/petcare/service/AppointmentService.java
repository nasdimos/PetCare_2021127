package gr.petcare.service;

import gr.petcare.config.PetCareRules;
import gr.petcare.domain.AppUser;
import gr.petcare.domain.Appointment;
import gr.petcare.domain.AppointmentStatus;
import gr.petcare.domain.Pet;
import gr.petcare.domain.Vaccination;
import gr.petcare.domain.VisitRecord;
import gr.petcare.dto.AppointmentRequest;
import gr.petcare.dto.CompleteVisitRequest;
import gr.petcare.dto.VaccinationInput;
import gr.petcare.repository.AppUserRepository;
import gr.petcare.repository.AppointmentRepository;
import gr.petcare.repository.PetRepository;
import gr.petcare.repository.VaccinationRepository;
import gr.petcare.repository.VetAvailabilityRepository;
import gr.petcare.repository.VisitRecordRepository;
import gr.petcare.service.exception.BusinessRuleException;
import gr.petcare.service.exception.ConflictException;
import gr.petcare.service.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
public class AppointmentService {

    private static final Logger log = LoggerFactory.getLogger(AppointmentService.class);
    private static final Set<AppointmentStatus> ACTIVE = EnumSet.of(AppointmentStatus.REQUESTED, AppointmentStatus.CONFIRMED);

    /** Result of completing a visit: the visit and the vaccinations created in the same transaction. */
    public record CompletedVisit(VisitRecord visit, List<Vaccination> vaccinations) {
    }

    private final AppointmentRepository appointments;
    private final AppUserRepository users;
    private final PetRepository pets;
    private final VetAvailabilityRepository availability;
    private final VisitRecordRepository visits;
    private final VaccinationRepository vaccinations;
    private final PetCareRules rules;
    private final Clock clock;

    public AppointmentService(AppointmentRepository appointments, AppUserRepository users, PetRepository pets,
                              VetAvailabilityRepository availability, VisitRecordRepository visits,
                              VaccinationRepository vaccinations, PetCareRules rules, Clock clock) {
        this.appointments = appointments;
        this.users = users;
        this.pets = pets;
        this.availability = availability;
        this.visits = visits;
        this.vaccinations = vaccinations;
        this.rules = rules;
        this.clock = clock;
    }

    /**
     * Books an appointment.
     * <p>Concurrency: the vet row is locked (SELECT ... FOR UPDATE) so two bookings for the same vet run one
     * after the other; the second sees the first's appointment and is rejected with 409. As a last line of
     * defence the unique constraint on (vet_id, active_slot) rejects duplicates at the database level.
     */
    @Transactional
    public Appointment book(AppUser owner, AppointmentRequest req) {
        if (!owner.isOwner()) {
            throw new AccessDeniedException("Only pet owners can book appointments");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime start = req.startTime().withSecond(0).withNano(0);
        if (!req.startTime().equals(start) || start.getMinute() % rules.slotMinutes() != 0) {
            throw new BusinessRuleException("SLOT_NOT_ALIGNED",
                    "Appointments start on " + rules.slotMinutes() + "-minute boundaries (e.g. 10:00, 10:30)");
        }
        if (start.isBefore(now.plus(rules.minBookingLead()))) {
            throw new BusinessRuleException("BOOKING_TOO_LATE",
                    "Appointments must be booked at least " + rules.minBookingLead().toHours() + " hours in advance");
        }
        LocalDateTime end = start.plusMinutes(rules.slotMinutes());

        Pet pet = pets.findById(req.petId()).filter(p -> p.isOwnedBy(owner))
                .orElseThrow(() -> new NotFoundException("Pet " + req.petId() + " not found"));
        AppUser vet = users.lockVet(req.vetId())
                .orElseThrow(() -> new NotFoundException("Vet " + req.vetId() + " not found"));

        boolean withinHours = availability.findByVetIdOrderByDayOfWeekAscStartTimeAsc(vet.getId()).stream()
                .anyMatch(a -> a.covers(start, end));
        if (!withinHours) {
            throw new BusinessRuleException("OUTSIDE_AVAILABILITY", "The vet is not available at that time");
        }
        if (appointments.vetHasOverlap(vet.getId(), start, end, ACTIVE)) {
            throw new ConflictException("SLOT_TAKEN", "The vet already has an appointment at that time");
        }
        if (appointments.petHasOverlap(pet.getId(), start, end, ACTIVE)) {
            throw new ConflictException("PET_BUSY", pet.getName() + " already has an appointment at that time");
        }
        if (appointments.countUpcomingForOwner(owner.getId(), now, ACTIVE) >= rules.maxUpcomingPerOwner()) {
            throw new BusinessRuleException("TOO_MANY_APPOINTMENTS",
                    "You can have at most " + rules.maxUpcomingPerOwner() + " upcoming appointments");
        }
        try {
            Appointment saved = appointments.saveAndFlush(new Appointment(pet, vet, start, end, req.reason()));
            log.info("Booked appointment {} pet={} vet={} at {}", saved.getId(), pet.getId(), vet.getId(), start);
            return saved;
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("SLOT_TAKEN", "The vet already has an appointment at that time");
        }
    }

    @Transactional
    public Appointment confirm(AppUser vet, Long appointmentId) {
        Appointment a = loadForVet(vet, appointmentId);
        if (a.getStatus() != AppointmentStatus.REQUESTED) {
            throw new ConflictException("INVALID_STATE", "Only requested appointments can be confirmed (current: " + a.getStatus() + ")");
        }
        a.confirm();
        return a;
    }

    /** Owners may cancel their own appointments up to the notice period; vets may cancel their own at any time. */
    @Transactional
    public Appointment cancel(AppUser user, Long appointmentId, String reason) {
        Appointment a = user.isVet() ? loadForVet(user, appointmentId) : loadForOwner(user, appointmentId);
        if (!a.getStatus().isActive()) {
            throw new ConflictException("INVALID_STATE", "Appointment is already " + a.getStatus());
        }
        if (user.isOwner()) {
            LocalDateTime deadline = a.getStartTime().minus(rules.minOwnerCancelNotice());
            if (LocalDateTime.now(clock).isAfter(deadline)) {
                throw new BusinessRuleException("CANCELLATION_TOO_LATE",
                        "Owners can cancel up to " + rules.minOwnerCancelNotice().toHours() + " hours before the appointment; please call the clinic");
            }
        }
        String who = user.isVet() ? "vet" : "owner";
        a.cancel(reason == null || reason.isBlank() ? "Cancelled by " + who : reason.trim());
        return a;
    }

    /**
     * Completes a visit: ONE local transaction with several related writes
     * (appointment status, visit record, vaccinations). If any rule fails after the first writes,
     * everything rolls back - the appointment stays CONFIRMED and no visit/vaccination rows remain.
     * <p>The external registry is deliberately NOT called here: a local DB transaction cannot undo a remote
     * side effect. Syncing happens after commit (see {@link VisitWorkflowService}).
     */
    @Transactional
    public CompletedVisit completeVisit(AppUser vet, Long appointmentId, CompleteVisitRequest req) {
        Appointment a = loadForVet(vet, appointmentId);
        if (a.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new ConflictException("INVALID_STATE", "Only confirmed appointments can be completed (current: " + a.getStatus() + ")");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (a.getStartTime().isAfter(now)) {
            throw new BusinessRuleException("VISIT_NOT_STARTED", "A visit cannot be completed before its start time");
        }

        // Write 1: appointment status
        a.complete();
        appointments.saveAndFlush(a);
        // Write 2: visit record
        VisitRecord visit = visits.saveAndFlush(new VisitRecord(a, req.notes().trim(), req.treatment()));

        // Writes 3..n: vaccinations, each checked against interval rules
        LocalDate today = now.toLocalDate();
        Pet pet = a.getPet();
        List<Vaccination> created = new java.util.ArrayList<>();
        for (VaccinationInput in : req.vaccinationsOrEmpty()) {
            if (in.nextDueOn() != null && in.nextDueOn().isBefore(today.plusDays(rules.minNextDueDays()))) {
                throw new BusinessRuleException("NEXT_DUE_TOO_SOON",
                        in.vaccine() + ": next due date must be at least " + rules.minNextDueDays() + " days after today");
            }
            if (vaccinations.givenSince(pet.getId(), in.vaccine(), today.minusDays(rules.revaccinationMinDays()))) {
                throw new BusinessRuleException("REVACCINATION_TOO_SOON",
                        pet.getName() + " already received " + in.vaccine() + " in the last " + rules.revaccinationMinDays() + " days");
            }
            created.add(vaccinations.saveAndFlush(new Vaccination(pet, visit, in.vaccine().trim(), today, in.nextDueOn())));
        }
        log.info("Completed appointment {} with visit {} and {} vaccination(s)", a.getId(), visit.getId(), created.size());
        return new CompletedVisit(visit, created);
    }

    @Transactional(readOnly = true)
    public List<Appointment> listFor(AppUser user) {
        return user.isVet()
                ? appointments.findByVetIdOrderByStartTimeAsc(user.getId())
                : appointments.findByPetOwnerIdOrderByStartTimeDesc(user.getId());
    }

    @Transactional(readOnly = true)
    public Appointment getFor(AppUser user, Long appointmentId) {
        return user.isVet() ? loadForVet(user, appointmentId) : loadForOwner(user, appointmentId);
    }

    private Appointment loadForVet(AppUser vet, Long id) {
        if (!vet.isVet()) {
            throw new AccessDeniedException("Only vets can do this");
        }
        return appointments.findDetailed(id)
                .filter(a -> a.getVet().getId().equals(vet.getId()))
                .orElseThrow(() -> new NotFoundException("Appointment " + id + " not found"));
    }

    private Appointment loadForOwner(AppUser owner, Long id) {
        return appointments.findDetailed(id)
                .filter(a -> a.getPet().isOwnedBy(owner))
                .orElseThrow(() -> new NotFoundException("Appointment " + id + " not found"));
    }
}
