package gr.petcare.service;

import gr.petcare.domain.AppUser;
import gr.petcare.domain.Role;
import gr.petcare.dto.RegisterRequest;
import gr.petcare.repository.AppUserRepository;
import gr.petcare.service.exception.ConflictException;
import gr.petcare.service.exception.NotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public UserService(AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /** Self-registration is only for pet owners; vets are created by the clinic. */
    @Transactional
    public AppUser registerOwner(RegisterRequest req) {
        if (users.existsByUsername(req.username())) {
            throw new ConflictException("USERNAME_TAKEN", "Username '" + req.username() + "' is already taken");
        }
        if (users.existsByEmail(req.email())) {
            throw new ConflictException("EMAIL_TAKEN", "An account with this email already exists");
        }
        try {
            return users.saveAndFlush(new AppUser(req.username(), passwordEncoder.encode(req.password()),
                    req.fullName(), req.email(), Role.OWNER));
        } catch (DataIntegrityViolationException e) {
            // Two simultaneous registrations with the same username/email: the unique constraint decides.
            throw new ConflictException("USER_EXISTS", "Username or email already registered");
        }
    }

    @Transactional(readOnly = true)
    public List<AppUser> listVets() {
        return users.findByRoleOrderByFullName(Role.VET);
    }

    @Transactional(readOnly = true)
    public AppUser getVet(Long id) {
        return users.findById(id).filter(AppUser::isVet)
                .orElseThrow(() -> new NotFoundException("Vet " + id + " not found"));
    }
}
