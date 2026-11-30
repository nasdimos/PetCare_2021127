package gr.petcare.registry;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Test/demo controls. Not part of the business contract. */
@RestController
@RequestMapping("/admin")
@Tag(name = "Admin (demo only)", description = "Fault injection for timeout/retry demonstrations")
@SecurityRequirement(name = "bearer")
public class AdminController {

    private final FaultInjection faults;
    private final RegistryStore store;

    public AdminController(FaultInjection faults, RegistryStore store) {
        this.faults = faults;
        this.store = store;
    }

    @GetMapping("/faults")
    public FaultInjection.Fault current() {
        return faults.get();
    }

    @PutMapping("/faults")
    @Operation(summary = "Set a fault mode",
            description = "Example: {\"mode\":\"DELAY_AFTER\",\"delayMs\":5000,\"remaining\":1}. remaining=-1 keeps it until reset.")
    public FaultInjection.Fault set(@RequestBody FaultInjection.Fault fault) {
        faults.set(fault);
        return fault;
    }

    @DeleteMapping("/faults")
    public FaultInjection.Fault reset() {
        faults.set(FaultInjection.Fault.NONE);
        return FaultInjection.Fault.NONE;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return Map.of("registrations", store.registrationCount());
    }
}
