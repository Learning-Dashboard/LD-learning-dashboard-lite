package com.upc.gessi.qrapids.app.config.security;

import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import static com.upc.gessi.qrapids.app.config.security.SecurityConstants.COOKIE_STRING;
import static com.upc.gessi.qrapids.app.config.security.SecurityConstants.LD_API_KEY_HEADER;
import static com.upc.gessi.qrapids.app.config.security.SecurityConstants.PUBLIC_API_MATCHERS;
import static com.upc.gessi.qrapids.app.config.security.SecurityConstants.ROLE_API;

public class LdApiKeyFilter extends OncePerRequestFilter {

    // Same matcher as WebSecurity: it compares the decoded path, as the controllers do
    private static final RequestMatcher API_MATCHER = new AntPathRequestMatcher("/api/**");
    private static final RequestMatcher[] PUBLIC_API_REQUEST_MATCHERS = Arrays.stream(PUBLIC_API_MATCHERS)
            .map(AntPathRequestMatcher::new)
            .toArray(RequestMatcher[]::new);

    private static final String API_KEY_PRINCIPAL = "ld-api-key";

    private final boolean apiEnabled;
    private final String expectedApiKey;

    public LdApiKeyFilter(boolean apiEnabled, String expectedApiKey) {
        this.apiEnabled = apiEnabled;
        this.expectedApiKey = expectedApiKey == null ? "" : expectedApiKey.trim();

        if (apiEnabled && this.expectedApiKey.isEmpty()) {
            throw new IllegalStateException("LD_API_KEY must be configured when security.api.enable is true");
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!requiresApiKey(request) || hasSessionCookie(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String providedApiKey = request.getHeader(LD_API_KEY_HEADER);
        if (!matchesExpectedApiKey(providedApiKey)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"Missing or invalid Learning Dashboard API key\"}");
            return;
        }

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                API_KEY_PRINCIPAL, null, AuthorityUtils.createAuthorityList("ROLE_" + ROLE_API)));
        SecurityContextHolder.setContext(context);

        filterChain.doFilter(request, response);
    }

    private boolean requiresApiKey(HttpServletRequest request) {
        if (!apiEnabled || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return false;
        }

        return API_MATCHER.matches(request)
                && Arrays.stream(PUBLIC_API_REQUEST_MATCHERS).noneMatch(matcher -> matcher.matches(request));
    }

    // The cookie is only validated later, by JWTAuthorizationFilter. If it does not authenticate the
    // request, WebSecurity rejects it.
    private boolean hasSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return false;
        }

        for (Cookie cookie : cookies) {
            if (COOKIE_STRING.equals(cookie.getName())
                    && cookie.getValue() != null
                    && !cookie.getValue().isEmpty()) {
                return true;
            }
        }

        return false;
    }

    private boolean matchesExpectedApiKey(String providedApiKey) {
        if (providedApiKey == null || providedApiKey.isEmpty()) {
            return false;
        }

        return MessageDigest.isEqual(sha256(expectedApiKey), sha256(providedApiKey));
    }

    private byte[] sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 digest is not available", e);
        }
    }
}
