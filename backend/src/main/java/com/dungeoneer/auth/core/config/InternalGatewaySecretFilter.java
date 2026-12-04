package com.dungeoneer.auth.core.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class InternalGatewaySecretFilter extends OncePerRequestFilter {

    public static final String HEADER_INTERNAL_SECRET = "X-Internal-Secret";

    private final byte[] expectedSecretBytes;
    private final boolean failClosedWhenUnconfigured;
    private final ObjectMapper objectMapper;

    @Autowired
    public InternalGatewaySecretFilter(
            @Value("${internal.gateway.secret:}") String expectedSecret,
            Environment environment) {
        String trimmed = expectedSecret != null ? expectedSecret.trim() : "";
        this.expectedSecretBytes = trimmed.getBytes(StandardCharsets.UTF_8);
        this.failClosedWhenUnconfigured = environment != null
                && environment.acceptsProfiles(Profiles.of("prod"));
        this.objectMapper = new ObjectMapper();
    }

    public InternalGatewaySecretFilter(String expectedSecret) {
        this(expectedSecret, null);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();
        if (isExemptPath(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        if (expectedSecretBytes.length == 0) {
            if (failClosedWhenUnconfigured) {
                sendForbidden(response, path, "Perimeter secret is not configured in production");
                return;
            }
            filterChain.doFilter(request, response);
            return;
        }

        String providedSecret = request.getHeader(HEADER_INTERNAL_SECRET);
        byte[] providedBytes = providedSecret != null
                ? providedSecret.trim().getBytes(StandardCharsets.UTF_8)
                : new byte[0];

        if (!MessageDigest.isEqual(expectedSecretBytes, providedBytes)) {
            sendForbidden(response, path, "Access denied: missing or invalid perimeter secret");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void sendForbidden(HttpServletResponse response, String path, String detail) throws IOException {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "https://dungeoneer.app/errors/forbidden");
        body.put("title", "Forbidden");
        body.put("status", 403);
        body.put("detail", detail);
        body.put("instance", path != null ? path : "/");
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }

    private boolean isExemptPath(String path) {
        if (path == null) return false;
        return path.startsWith("/actuator") ||
                path.startsWith("/v3/api-docs") ||
                path.startsWith("/swagger-ui") ||
                path.equals("/swagger-ui.html") ||
                path.startsWith("/error");
    }
}
