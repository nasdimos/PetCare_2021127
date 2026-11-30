package gr.petcare.registry;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Requires "Authorization: Bearer &lt;token&gt;" on vaccination and admin endpoints.
 * Microchip lookup stays public, like a real public registry lookup.
 */
@Component
@Order(1)
public class TokenAuthFilter extends OncePerRequestFilter {

    private final byte[] expected;

    public TokenAuthFilter(RegistryProperties properties) {
        if (properties.apiToken() == null || properties.apiToken().isBlank()) {
            throw new IllegalStateException("registry.api-token (env REGISTRY_API_TOKEN) must be set");
        }
        this.expected = ("Bearer " + properties.apiToken()).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        boolean protectedPath = uri.startsWith("/api/v1/vaccinations") || uri.startsWith("/admin/");
        return !protectedPath || HttpMethod.OPTIONS.matches(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        boolean ok = header != null
                && MessageDigest.isEqual(expected, header.getBytes(StandardCharsets.UTF_8));
        if (!ok) {
            response.setStatus(401);
            response.setHeader("WWW-Authenticate", "Bearer");
            response.setContentType("application/json");
            response.getWriter().write("{\"status\":401,\"code\":\"UNAUTHORIZED\",\"message\":\"Missing or invalid bearer token\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
