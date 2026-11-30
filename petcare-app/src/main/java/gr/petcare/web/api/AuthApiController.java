package gr.petcare.web.api;

import gr.petcare.domain.AppUser;
import gr.petcare.dto.ApiError;
import gr.petcare.dto.DtoMapper;
import gr.petcare.dto.RegisterRequest;
import gr.petcare.dto.TokenRequest;
import gr.petcare.dto.TokenResponse;
import gr.petcare.dto.UserResponse;
import gr.petcare.repository.AppUserRepository;
import gr.petcare.security.JwtService;
import gr.petcare.service.CurrentUserService;
import gr.petcare.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Registration and JWT tokens")
public class AuthApiController {

    private final AuthenticationManager authManager;
    private final AppUserRepository users;
    private final JwtService jwt;
    private final UserService userService;
    private final CurrentUserService currentUser;
    private final DtoMapper mapper;

    public AuthApiController(AuthenticationManager authManager, AppUserRepository users, JwtService jwt,
                             UserService userService, CurrentUserService currentUser, DtoMapper mapper) {
        this.authManager = authManager;
        this.users = users;
        this.jwt = jwt;
        this.userService = userService;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    @PostMapping("/token")
    @SecurityRequirements
    @Operation(summary = "Exchange username/password for a JWT access token")
    @ApiResponse(responseCode = "200", description = "Token issued")
    @ApiResponse(responseCode = "401", description = "Wrong credentials", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public TokenResponse token(@Valid @RequestBody TokenRequest req) {
        authManager.authenticate(new UsernamePasswordAuthenticationToken(req.username(), req.password()));
        AppUser user = users.findByUsername(req.username()).orElseThrow();
        return new TokenResponse(jwt.issue(user), "Bearer", jwt.ttlSeconds(), user.getRole().name());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirements
    @Operation(summary = "Register a new pet owner account")
    @ApiResponse(responseCode = "201", description = "Account created")
    @ApiResponse(responseCode = "400", description = "Invalid input", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Username or email taken", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public UserResponse register(@Valid @RequestBody RegisterRequest req) {
        return mapper.toResponse(userService.registerOwner(req));
    }

    @GetMapping("/me")
    @Operation(summary = "Who am I (from the token)")
    @ApiResponsesCommon
    public UserResponse me() {
        return mapper.toResponse(currentUser.current());
    }
}
