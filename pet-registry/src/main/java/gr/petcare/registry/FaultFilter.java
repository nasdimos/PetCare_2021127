package gr.petcare.registry;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;

/** Applies the configured {@link FaultInjection} to /api/v1/** requests. Runs after authentication. */
@Component
@Order(2)
public class FaultFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(FaultFilter.class);

    private final FaultInjection faults;

    public FaultFilter(FaultInjection faults) {
        this.faults = faults;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/v1/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        FaultInjection.Fault fault = faults.consume();
        if (fault.mode() != FaultInjection.Mode.NONE) {
            log.warn("Injecting fault {} ({} ms) into {} {}", fault.mode(), fault.delayMs(), request.getMethod(), request.getRequestURI());
        }
        switch (fault.mode()) {
            case NONE -> chain.doFilter(request, response);
            case DELAY_BEFORE -> {
                sleep(fault.delayMs());
                chain.doFilter(request, response);
            }
            case DELAY_AFTER -> {
                // Process fully (state changes), hold the response, then release it late.
                ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
                chain.doFilter(request, wrapper);
                sleep(fault.delayMs());
                wrapper.copyBodyToResponse();
            }
            case ERROR_503 -> {
                response.setStatus(503);
                response.setContentType("application/json");
                response.getWriter().write("{\"status\":503,\"code\":\"INJECTED_FAULT\",\"message\":\"Service temporarily unavailable\"}");
            }
            case GARBAGE -> {
                response.setStatus(200);
                response.setContentType("application/json");
                response.getWriter().write("{\"unexpected\":true,");
            }
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
