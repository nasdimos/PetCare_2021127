package gr.petcare.service;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.VetAvailability;
import gr.petcare.dto.AvailabilitySlot;
import gr.petcare.repository.VetAvailabilityRepository;
import gr.petcare.service.exception.BusinessRuleException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class AvailabilityService {

    private final VetAvailabilityRepository availability;

    public AvailabilityService(VetAvailabilityRepository availability) {
        this.availability = availability;
    }

    @Transactional(readOnly = true)
    public List<VetAvailability> forVet(Long vetId) {
        return availability.findByVetIdOrderByDayOfWeekAscStartTimeAsc(vetId);
    }

    /** Replaces the vet's whole weekly schedule atomically (delete + inserts in one transaction). */
    @Transactional
    public List<VetAvailability> replace(AppUser vet, List<AvailabilitySlot> slots) {
        if (!vet.isVet()) {
            throw new AccessDeniedException("Only vets have availability");
        }
        List<AvailabilitySlot> sorted = slots.stream()
                .sorted(Comparator.comparing(AvailabilitySlot::dayOfWeek).thenComparing(AvailabilitySlot::startTime))
                .toList();
        for (int i = 0; i < sorted.size(); i++) {
            AvailabilitySlot s = sorted.get(i);
            if (!s.startTime().isBefore(s.endTime())) {
                throw new BusinessRuleException("INVALID_WINDOW", s.dayOfWeek() + ": start must be before end");
            }
            if (i > 0) {
                AvailabilitySlot prev = sorted.get(i - 1);
                if (prev.dayOfWeek() == s.dayOfWeek() && s.startTime().isBefore(prev.endTime())) {
                    throw new BusinessRuleException("OVERLAPPING_WINDOWS", s.dayOfWeek() + ": working windows overlap");
                }
            }
        }
        availability.deleteByVetId(vet.getId());
        return availability.saveAll(sorted.stream()
                .map(s -> new VetAvailability(vet, s.dayOfWeek(), s.startTime(), s.endTime()))
                .toList());
    }
}
