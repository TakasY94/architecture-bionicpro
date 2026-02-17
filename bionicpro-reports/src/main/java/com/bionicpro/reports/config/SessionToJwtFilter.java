package com.bionicpro.reports.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;

/**
 * Фильтр, который извлекает JWT токен из сессии (атрибут "access_token")
 * и устанавливает аутентификацию в SecurityContext.
 * Это позволяет reports-сервису работать с сессионной аутентификацией от auth-сервиса.
 */
public class SessionToJwtFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SessionToJwtFilter.class);
    private final JwtDecoder jwtDecoder;

    public SessionToJwtFilter(JwtDecoder jwtDecoder) {
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        // Логируем куки для отладки
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            Arrays.stream(cookies).forEach(c -> log.debug("Cookie: {} = {}", c.getName(), c.getValue()));
        }

        // Проверяем, есть ли уже аутентификация (например, от OAuth2 Resource Server)
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            HttpSession session = request.getSession(false);
            log.debug("SessionToJwtFilter: session={}, sessionId={}", session, session != null ? session.getId() : "null");
            if (session != null) {
                String accessToken = (String) session.getAttribute("access_token");
                log.debug("SessionToJwtFilter: accessToken present? {}", accessToken != null);
                if (accessToken != null && !accessToken.isBlank()) {
                    try {
                        // Декодируем JWT
                        Jwt jwt = jwtDecoder.decode(accessToken);
                        log.debug("SessionToJwtFilter: JWT decoded, subject={}", jwt.getSubject());
                        // Создаём JwtAuthenticationToken
                        JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt);
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                        log.debug("SessionToJwtFilter: authentication set");
                    } catch (Exception e) {
                        // Если токен невалиден, просто пропускаем — возможно, аутентификация через заголовок
                        log.debug("Failed to decode JWT from session", e);
                    }
                } else {
                    log.debug("SessionToJwtFilter: no access_token in session");
                }
            } else {
                log.debug("SessionToJwtFilter: no session found");
            }
        } else {
            log.debug("SessionToJwtFilter: already authenticated");
        }

        filterChain.doFilter(request, response);
    }
}