package gr.petcare.web.mvc;

import gr.petcare.dto.RegisterRequest;
import gr.petcare.service.UserService;
import gr.petcare.service.exception.ConflictException;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserService users;

    public AuthController(UserService users) {
        this.users = users;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("form", new RegisterRequest("", "", "", ""));
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterRequest form, BindingResult binding,
                           Model model, RedirectAttributes flash) {
        if (binding.hasErrors()) {
            return "register";
        }
        try {
            users.registerOwner(form);
        } catch (ConflictException e) {
            model.addAttribute("error", e.getMessage());
            return "register";
        }
        flash.addFlashAttribute("success", "Account created. You can now log in.");
        return "redirect:/login";
    }
}
