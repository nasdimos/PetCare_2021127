package gr.petcare.config;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Appointment;
import gr.petcare.domain.Pet;
import gr.petcare.domain.Role;
import gr.petcare.domain.Species;
import gr.petcare.domain.Vaccination;
import gr.petcare.domain.VetAvailability;
import gr.petcare.domain.VisitRecord;
import gr.petcare.repository.AppUserRepository;
import gr.petcare.repository.AppointmentRepository;
import gr.petcare.repository.PetRepository;
import gr.petcare.repository.VaccinationRepository;
import gr.petcare.repository.VetAvailabilityRepository;
import gr.petcare.repository.VisitRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * Demo data, loaded once into an empty database. The demo password is read from SEED_DEMO_PASSWORD,
 * so no credential is hard-coded in the repository.
 */
@Component
@ConditionalOnProperty(name = "petcare.seed.enabled", havingValue = "true")
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final AppUserRepository users;
    private final PetRepository pets;
    private final VetAvailabilityRepository availability;
    private final AppointmentRepository appointments;
    private final VisitRecordRepository visits;
    private final VaccinationRepository vaccinations;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final String demoPassword;

    public DataSeeder(AppUserRepository users, PetRepository pets, VetAvailabilityRepository availability,
                      AppointmentRepository appointments, VisitRecordRepository visits, VaccinationRepository vaccinations,
                      PasswordEncoder encoder, Clock clock, @Value("${petcare.seed.demo-password:}") String demoPassword) {
        this.users = users;
        this.pets = pets;
        this.availability = availability;
        this.appointments = appointments;
        this.visits = visits;
        this.vaccinations = vaccinations;
        this.encoder = encoder;
        this.clock = clock;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            log.info("Database already has data; skipping seed");
            return;
        }
        if (demoPassword == null || demoPassword.isBlank()) {
            log.warn("petcare.seed.enabled=true but SEED_DEMO_PASSWORD is empty; skipping seed");
            return;
        }
        String hash = encoder.encode(demoPassword);
        AppUser maria = users.save(new AppUser("maria", hash, "Maria Papadopoulou", "maria@example.com", Role.OWNER));
        AppUser nikos = users.save(new AppUser("nikos", hash, "Nikos Georgiou", "nikos@example.com", Role.OWNER));
        AppUser drPapas = users.save(new AppUser("drpapas", hash, "Dr. Eleni Papa", "papa@petcare.example", Role.VET));
        AppUser drIoannou = users.save(new AppUser("drioannou", hash, "Dr. Kostas Ioannou", "ioannou@petcare.example", Role.VET));

        for (AppUser vet : new AppUser[]{drPapas, drIoannou}) {
            for (DayOfWeek d : DayOfWeek.values()) {
                if (d == DayOfWeek.SUNDAY) continue;
                LocalTime end = d == DayOfWeek.SATURDAY ? LocalTime.of(14, 0) : LocalTime.of(20, 0);
                availability.save(new VetAvailability(vet, d, LocalTime.of(8, 0), end));
            }
        }

        Pet rex = pets.save(new Pet(maria, "Rex", Species.DOG, "Labrador", LocalDate.of(2020, 5, 1), "900000000000001"));
        Pet luna = pets.save(new Pet(maria, "Luna", Species.CAT, "European Shorthair", LocalDate.of(2022, 2, 14), "900000000000002"));
        pets.save(new Pet(nikos, "Max", Species.DOG, "Beagle", LocalDate.of(2019, 9, 10), "900000000000003"));

        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.HOURS);

        // Past visit with a vaccination, so the history pages are not empty.
        Appointment past = new Appointment(rex, drPapas, now.minusDays(60), now.minusDays(60).plusMinutes(30), "Annual check-up");
        past.confirm();
        past.complete();
        appointments.save(past);
        VisitRecord visit = visits.save(new VisitRecord(past, "Healthy, weight 31 kg.", "None"));
        vaccinations.save(new Vaccination(rex, visit, "Rabies", now.minusDays(60).toLocalDate(), now.plusDays(305).toLocalDate()));

        // A confirmed appointment that has already started, so a vet can complete it in a demo.
        Appointment today = new Appointment(luna, drPapas, now.minusHours(1), now.minusHours(1).plusMinutes(30), "Vaccination");
        today.confirm();
        appointments.save(today);

        // An upcoming request waiting for confirmation.
        appointments.save(new Appointment(rex, drIoannou, now.plusDays(3).withHour(10), now.plusDays(3).withHour(10).plusMinutes(30), "Skin rash"));

        log.info("Seeded demo users maria, nikos (owners) and drpapas, drioannou (vets)");
    }
}
