package gr.petcare.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import gr.petcare.dto.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;

/** Writes 401/403 for the API in the same JSON shape as every other error. */
@Component
public class JsonSecurityHandlers {

    private final ObjectMapper mapper;

    public JsonSecurityHandlers(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public AuthenticationEntryPoint entryPoint() {
        return (req, res, ex) -> {
            res.setHeader("WWW-Authenticate", "Bearer");
            write(req, res, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "A valid Bearer token is required");
        };
    }

    public AccessDeniedHandler accessDenied() {
        return (req, res, ex) -> write(req, res, HttpStatus.FORBIDDEN, "FORBIDDEN", "Your role is not allowed to do this");
    }

    private void write(HttpServletRequest req, HttpServletResponse res, HttpStatus status, String code, String msg) throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(res.getOutputStream(), new ApiError(Instant.now(), status.value(), status.getReasonPhrase(),
                code, msg, req.getRequestURI(), MDC.get("requestId"), null));
    }
}
