package gr.petcare.web.mvc;

import gr.petcare.port.RegistryException;
import gr.petcare.service.exception.BusinessRuleException;
import gr.petcare.service.exception.ConflictException;
import gr.petcare.service.exception.NotFoundException;
import org.springframework.security.access.AccessDeniedException;

/** Turns service exceptions into messages a user can understand, distinguishing business vs technical failures. */
final class UiErrors {

    private UiErrors() {
    }

    static String message(RuntimeException e) {
        if (e instanceof BusinessRuleException || e instanceof ConflictException || e instanceof NotFoundException
                || e instanceof AccessDeniedException) {
            return e.getMessage();
        }
        if (e instanceof RegistryException r) {
            return switch (r.getKind()) {
                case TIMEOUT -> "The national pet registry did not answer in time. Nothing was saved - please try again.";
                case UNAVAILABLE -> "The national pet registry is currently unavailable. Nothing was saved - please try again later.";
                case INVALID_RESPONSE -> "The national pet registry sent an unexpected answer. Nothing was saved.";
            };
        }
        throw e;
    }
}
