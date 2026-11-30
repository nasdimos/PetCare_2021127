package gr.petcare.web.mvc;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.RegistrySyncStatus;
import gr.petcare.service.AppointmentService;
import gr.petcare.service.AvailabilityService;
import gr.petcare.service.CurrentUserService;
import gr.petcare.service.MedicalHistoryService;
import gr.petcare.service.VaccinationSyncService;
import gr.petcare.service.VisitWorkflowService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.stream.Collectors;

/** Vet pages: schedule, confirmation/cancellation, visit notes, working hours. */
@Controller
@RequestMapping("/vet")
public class VetController {

    private final CurrentUserService currentUser;
    private final AppointmentService appointments;
    private final VisitWorkflowService visitWorkflow;
    private final AvailabilityService availability;
    private final MedicalHistoryService history;
    private final VaccinationSyncService sync;

    public VetController(CurrentUserService currentUser, AppointmentService appointments, VisitWorkflowService visitWorkflow,
                         AvailabilityService availability, MedicalHistoryService history, VaccinationSyncService sync) {
        this.currentUser = currentUser;
        this.appointments = appointments;
        this.visitWorkflow = visitWorkflow;
        this.availability = availability;
        this.history = history;
        this.sync = sync;
    }

    @ModelAttribute("me")
    AppUser me() {
        return currentUser.current();
    }

    @GetMapping("/appointments")
    public String schedule(Model model) {
        model.addAttribute("appointments", appointments.listFor(currentUser.current()));
        return "vet/appointments";
    }

    @PostMapping("/appointments/{id}/confirm")
    public String confirm(@PathVariable Long id, RedirectAttributes flash) {
        try {
            appointments.confirm(currentUser.current(), id);
            flash.addFlashAttribute("success", "Appointment confirmed");
        } catch (RuntimeException e) {
            flash.addFlashAttribute("error", UiErrors.message(e));
        }
        return "redirect:/vet/appointments";
    }

    @PostMapping("/appointments/{id}/cancel")
    public String cancel(@PathVariable Long id, @RequestParam(required = false) String reason, RedirectAttributes flash) {
        try {
            appointments.cancel(currentUser.current(), id, reason);
            flash.addFlashAttribute("success", "Appointment cancelled");
        } catch (RuntimeException e) {
            flash.addFlashAttribute("error", UiErrors.message(e));
        }
        return "redirect:/vet/appointments";
    }

    @GetMapping("/appointments/{id}/complete")
    public String completeForm(@PathVariable Long id, Model model) {
        model.addAttribute("appointment", appointments.getFor(currentUser.current(), id));
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new CompleteForm());
        }
        return "vet/complete";
    }

    @PostMapping("/appointments/{id}/complete")
    public String complete(@PathVariable Long id, @Valid @ModelAttribute("form") CompleteForm form, BindingResult binding,
                           Model model, RedirectAttributes flash) {
        AppUser vet = currentUser.current();
        if (binding.hasErrors()) {
            model.addAttribute("appointment", appointments.getFor(vet, id));
            return "vet/complete";
        }
        try {
            var done = visitWorkflow.completeAndSync(vet, id, form.toRequest());
            flash.addFlashAttribute("success", "Visit saved. " + done.vaccinations().stream()
                    .map(v -> v.getVaccine() + ": " + describe(v.getRegistryStatus()))
                    .collect(Collectors.joining(" | ")));
            return "redirect:/vet/pets/" + done.visit().getAppointment().getPet().getId();
        } catch (RuntimeException e) {
            model.addAttribute("appointment", appointments.getFor(vet, id));
            model.addAttribute("error", UiErrors.message(e) + " Nothing was saved.");
            return "vet/complete";
        }
    }

    @GetMapping("/pets/{id}")
    public String pet(@PathVariable Long id, Model model) {
        model.addAttribute("h", history.history(currentUser.current(), id));
        return "vet/pet";
    }

    @PostMapping("/vaccinations/{id}/sync")
    public String resync(@PathVariable Long id, @RequestParam Long petId, RedirectAttributes flash) {
        try {
            var v = sync.resync(currentUser.current(), id);
            flash.addFlashAttribute(v.getRegistryStatus() == RegistrySyncStatus.SYNCED ? "success" : "error",
                    v.getVaccine() + ": " + describe(v.getRegistryStatus()) + " - " + v.getLastSyncMessage());
        } catch (RuntimeException e) {
            flash.addFlashAttribute("error", UiErrors.message(e));
        }
        return "redirect:/vet/pets/" + petId;
    }

    @GetMapping("/availability")
    public String availabilityForm(Model model) {
        model.addAttribute("form", AvailabilityForm.from(availability.forVet(currentUser.current().getId())));
        return "vet/availability";
    }

    @PostMapping("/availability")
    public String saveAvailability(@ModelAttribute("form") AvailabilityForm form, Model model, RedirectAttributes flash) {
        try {
            availability.replace(currentUser.current(), form.toSlots());
            flash.addFlashAttribute("success", "Working hours saved");
            return "redirect:/vet/availability";
        } catch (RuntimeException e) {
            model.addAttribute("error", UiErrors.message(e));
            return "vet/availability";
        }
    }

    static String describe(RegistrySyncStatus s) {
        return switch (s) {
            case SYNCED -> "recorded in the national registry";
            case PENDING -> "not yet sent to the registry";
            case UNKNOWN -> "registry did not confirm in time - it MAY have been recorded; use 'Re-send' (safe, no duplicates)";
            case FAILED -> "registry unavailable - not recorded there yet; use 'Re-send' later";
            case REJECTED -> "rejected by the registry";
            case NOT_APPLICABLE -> "kept locally (pet has no microchip)";
        };
    }
}
