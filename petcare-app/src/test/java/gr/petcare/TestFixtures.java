package gr.petcare;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Appointment;
import gr.petcare.domain.Pet;
import gr.petcare.domain.Role;
import gr.petcare.domain.Species;
import gr.petcare.domain.VetAvailability;
import gr.petcare.repository.AppUserRepository;
import gr.petcare.repository.AppointmentRepository;
import gr.petcare.repository.PetRepository;
import gr.petcare.repository.VaccinationRepository;
import gr.petcare.repository.VetAvailabilityRepository;
import gr.petcare.repository.VisitRecordRepository;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/** Shared test data and a fixed clock: "now" is Monday 2026-12-07 08:00 Athens time. */
@Component
public class TestFixtures {

    public static final ZoneId ZONE = ZoneId.of("Europe/Athens");
    public static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 8, 0);
    public static final String PASSWORD = "password123";

    @TestConfiguration
    public static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        }
    }

    private final AppUserRepository users;
    private final PetRepository pets;
    private final VetAvailabilityRepository availability;
    private final AppointmentRepository appointments;
    private final VisitRecordRepository visits;
    private final VaccinationRepository vaccinations;
    private final PasswordEncoder encoder;

    public TestFixtures(AppUserRepository users, PetRepository pets, VetAvailabilityRepository availability,
                        AppointmentRepository appointments, VisitRecordRepository visits,
                        VaccinationRepository vaccinations, PasswordEncoder encoder) {
        this.users = users;
        this.pets = pets;
        this.availability = availability;
        this.appointments = appointments;
        this.visits = visits;
        this.vaccinations = vaccinations;
        this.encoder = encoder;
    }

    public void clear() {
        vaccinations.deleteAll();
        visits.deleteAll();
        appointments.deleteAll();
        availability.deleteAll();
        pets.deleteAll();
        users.deleteAll();
    }

    public AppUser owner(String username) {
        return users.save(new AppUser(username, encoder.encode(PASSWORD), username + " Owner", username + "@example.com", Role.OWNER));
    }

    /** A vet working Monday-Saturday 08:00-20:00. */
    public AppUser vet(String username) {
        AppUser vet = users.save(new AppUser(username, encoder.encode(PASSWORD), "Dr. " + username, username + "@clinic.example", Role.VET));
        for (DayOfWeek d : DayOfWeek.values()) {
            if (d != DayOfWeek.SUNDAY) {
                availability.save(new VetAvailability(vet, d, LocalTime.of(8, 0), LocalTime.of(20, 0)));
            }
        }
        return vet;
    }

    public Pet pet(AppUser owner, String name, String microchip) {
        return pets.save(new Pet(owner, name, Species.DOG, "Mixed", null, microchip));
    }

    /** Inserts a CONFIRMED appointment directly (bypassing booking rules), e.g. one that already started. */
    public Appointment confirmedAppointment(Pet pet, AppUser vet, LocalDateTime start) {
        Appointment a = new Appointment(pet, vet, start, start.plusMinutes(30), "test");
        a.confirm();
        return appointments.save(a);
    }
}
