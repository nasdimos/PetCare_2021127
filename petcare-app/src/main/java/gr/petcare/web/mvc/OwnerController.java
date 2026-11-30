package gr.petcare.web.mvc;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Species;
import gr.petcare.dto.AppointmentRequest;
import gr.petcare.service.AppointmentService;
import gr.petcare.service.AvailabilityService;
import gr.petcare.service.CurrentUserService;
import gr.petcare.service.MedicalHistoryService;
import gr.petcare.service.PetService;
import gr.petcare.service.UserService;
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

import java.time.LocalDateTime;

/** Pet owner pages. Every call goes through a service, which enforces ownership. */
@Controller
@RequestMapping("/owner")
public class OwnerController {

    private final CurrentUserService currentUser;
    private final PetService pets;
    private final AppointmentService appointments;
    private final MedicalHistoryService history;
    private final UserService users;
    private final AvailabilityService availability;

    public OwnerController(CurrentUserService currentUser, PetService pets, AppointmentService appointments,
                           MedicalHistoryService history, UserService users, AvailabilityService availability) {
        this.currentUser = currentUser;
        this.pets = pets;
        this.appointments = appointments;
        this.history = history;
        this.users = users;
        this.availability = availability;
    }

    @ModelAttribute("me")
    AppUser me() {
        return currentUser.current();
    }

    @GetMapping("/pets")
    public String pets(Model model) {
        if (!model.containsAttribute("petForm")) {
            model.addAttribute("petForm", new PetForm());
        }
        return petsPage(model);
    }

    private String petsPage(Model model) {
        model.addAttribute("pets", pets.listOwnPets(currentUser.current()));
        model.addAttribute("species", Species.values());
        return "owner/pets";
    }

    @PostMapping("/pets")
    public String addPet(@Valid @ModelAttribute("petForm") PetForm form, BindingResult binding, Model model,
                         RedirectAttributes flash) {
        if (binding.hasErrors()) {
            return petsPage(model);
        }
        try {
            var pet = pets.registerPet(currentUser.current(), form.toRequest());
            flash.addFlashAttribute("success", pet.getName() + " was registered"
                    + (pet.getMicrochip() != null ? " (microchip verified with the national registry)" : ""));
            return "redirect:/owner/pets";
        } catch (RuntimeException e) {
            model.addAttribute("error", UiErrors.message(e));
            return petsPage(model);
        }
    }

    @GetMapping("/pets/{id}")
    public String pet(@PathVariable Long id, Model model) {
        model.addAttribute("h", history.history(currentUser.current(), id));
        return "owner/pet";
    }

    @GetMapping("/appointments")
    public String appointments(Model model) {
        if (!model.containsAttribute("bookForm")) {
            model.addAttribute("bookForm", new BookForm());
        }
        return appointmentsPage(model);
    }

    private String appointmentsPage(Model model) {
        AppUser me = currentUser.current();
        model.addAttribute("appointments", appointments.listFor(me));
        model.addAttribute("pets", pets.listOwnPets(me));
        var vets = users.listVets();
        model.addAttribute("vets", vets);
        model.addAttribute("hours", vets.stream().collect(java.util.stream.Collectors.toMap(
                AppUser::getId, v -> availability.forVet(v.getId()))));
        model.addAttribute("now", LocalDateTime.now());
        return "owner/appointments";
    }

    @PostMapping("/appointments")
    public String book(@Valid @ModelAttribute("bookForm") BookForm form, BindingResult binding, Model model,
                       RedirectAttributes flash) {
        if (binding.hasErrors()) {
            return appointmentsPage(model);
        }
        try {
            var a = appointments.book(currentUser.current(),
                    new AppointmentRequest(form.getPetId(), form.getVetId(), LocalDateTime.of(form.getDate(), form.getTime()), form.getReason()));
            flash.addFlashAttribute("success", "Appointment requested for " + a.getPet().getName() + " on "
                    + a.getStartTime().toLocalDate() + " at " + a.getStartTime().toLocalTime() + ". The vet will confirm it.");
            return "redirect:/owner/appointments";
        } catch (RuntimeException e) {
            model.addAttribute("error", UiErrors.message(e));
            return appointmentsPage(model);
        }
    }

    @PostMapping("/appointments/{id}/cancel")
    public String cancel(@PathVariable Long id, @RequestParam(required = false) String reason, RedirectAttributes flash) {
        try {
            appointments.cancel(currentUser.current(), id, reason);
            flash.addFlashAttribute("success", "Appointment cancelled");
        } catch (RuntimeException e) {
            flash.addFlashAttribute("error", UiErrors.message(e));
        }
        return "redirect:/owner/appointments";
    }
}
