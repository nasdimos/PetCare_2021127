package gr.petcare.web.mvc;

import gr.petcare.domain.AppUser;
import gr.petcare.service.CurrentUserService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private final CurrentUserService currentUser;

    public HomeController(CurrentUserService currentUser) {
        this.currentUser = currentUser;
    }

    @GetMapping("/")
    public String home() {
        return "index";
    }

    @GetMapping("/dashboard")
    public String dashboard() {
        AppUser user = currentUser.current();
        return user.isVet() ? "redirect:/vet/appointments" : "redirect:/owner/pets";
    }
}
