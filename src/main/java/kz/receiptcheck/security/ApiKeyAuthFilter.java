package kz.receiptcheck.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates requests by matching the {@code X-API-Key} header against the
 * configured set of accepted keys. On success it populates the security context;
 * on failure it short-circuits with a 401 JSON body. Paths permitted by
 * {@link SecurityConfig} (e.g. actuator health) never reach this filter.
 */
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyAuthFilter.class);
    public static final String API_KEY_HEADER = "X-API-Key";

    private final List<String> acceptedKeys;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthFilter(List<String> acceptedKeys, ObjectMapper objectMapper) {
        this.acceptedKeys = acceptedKeys;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String apiKey = request.getHeader(API_KEY_HEADER);
        if (apiKey == null || !acceptedKeys.contains(apiKey)) {
            log.warn("Rejected request to {} - {} API key",
                    request.getRequestURI(), apiKey == null ? "missing" : "invalid");
            writeUnauthorized(response, apiKey == null ? "Missing API key." : "Invalid API key.");
            return;
        }

        var authentication = new UsernamePasswordAuthenticationToken(
                "api-client", null, AuthorityUtils.createAuthorityList("ROLE_API_CLIENT"));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "ApiKey");
        objectMapper.writeValue(response.getWriter(),
                Map.of("status", HttpStatus.UNAUTHORIZED.value(), "message", message));
    }
}
