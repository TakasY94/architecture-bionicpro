package com.bionicpro.auth.config;

import com.bionicpro.auth.model.dto.TokenResponse;
import com.bionicpro.auth.service.KeycloakAuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class SessionAuthFilter extends OncePerRequestFilter {

    private final KeycloakAuthService keycloakAuthService;

    public SessionAuthFilter(KeycloakAuthService keycloakAuthService) {
        this.keycloakAuthService = keycloakAuthService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        // Skip authentication for login, logout, and validate endpoints
        String requestURI = request.getRequestURI();
        if (requestURI.equals("/auth/login") || requestURI.equals("/auth/logout") || requestURI.equals("/auth/validate") || requestURI.equals("/auth/callback") || requestURI.equals("/auth/token")) {
            filterChain.doFilter(request, response);
            return;
        }

        HttpSession session = request.getSession(false);
        if (session == null) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        String accessToken = (String) session.getAttribute("access_token");
        if (accessToken == null || keycloakAuthService.isTokenExpired(accessToken)) {
            // Try to refresh token
            String encryptedRefresh = (String) session.getAttribute("refresh_token_encrypted");
            if (encryptedRefresh != null) {
                try {
                    String refreshToken = keycloakAuthService.decrypt(encryptedRefresh);
                    TokenResponse newTokens = keycloakAuthService.refreshTokens(refreshToken);
                    session.setAttribute("access_token", newTokens.getAccess_token());
                    String newEncryptedRefresh = keycloakAuthService.encrypt(newTokens.getRefresh_token());
                    session.setAttribute("refresh_token_encrypted", newEncryptedRefresh);

                    // Session rotation: change session ID to prevent fixation
                    request.changeSessionId();
                    response.setHeader("X-New-Session-Id", session.getId());

                    accessToken = newTokens.getAccess_token();
                } catch (Exception e) {
                    session.invalidate();
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
            } else {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
        }

        // Token is valid, proceed
        filterChain.doFilter(request, response);
    }
}