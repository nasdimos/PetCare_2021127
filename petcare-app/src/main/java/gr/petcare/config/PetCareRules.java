package gr.petcare.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Tunable business rules.
 *
 * @param slotMinutes            appointment length; start times must be aligned to it
 * @param minBookingLead         an appointment must be booked at least this long before it starts
 * @param minOwnerCancelNotice   an owner may cancel only up to this long before the start
 * @param maxUpcomingPerOwner    max active future appointments per owner
 * @param revaccinationMinDays   the same vaccine cannot be given to the same pet again within this many days
 * @param minNextDueDays         the next due date of a vaccine must be at least this many days later
 */
@ConfigurationProperties(prefix = "petcare.rules")
public record PetCareRules(
        @DefaultValue("30") int slotMinutes,
        @DefaultValue("2h") Duration minBookingLead,
        @DefaultValue("24h") Duration minOwnerCancelNotice,
        @DefaultValue("5") int maxUpcomingPerOwner,
        @DefaultValue("14") int revaccinationMinDays,
        @DefaultValue("14") int minNextDueDays) {
}
