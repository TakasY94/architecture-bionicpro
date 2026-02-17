package com.bionicpro.auth.controller;

import com.bionicpro.auth.model.dto.LoginRequest;
import com.bionicpro.auth.model.dto.TokenResponse;
import com.bionicpro.auth.model.dto.YandexProfileResponse;
import com.bionicpro.auth.model.entity.UserProfile;
import com.bionicpro.auth.service.KeycloakAuthService;
import com.bionicpro.auth.service.YandexProfileService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final KeycloakAuthService keycloakAuthService;
    private final YandexProfileService yandexProfileService;
    private final ObjectMapper objectMapper;

    public AuthController(KeycloakAuthService keycloakAuthService,
                         YandexProfileService yandexProfileService,
                         ObjectMapper objectMapper) {
        this.keycloakAuthService = keycloakAuthService;
        this.yandexProfileService = yandexProfileService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/login")
    public ResponseEntity<String> login(@Valid @RequestBody LoginRequest loginRequest, HttpServletRequest request) {
        try {
            TokenResponse tokenResponse = keycloakAuthService.getTokens(loginRequest.getUsername(), loginRequest.getPassword());

            HttpSession session = request.getSession(true);
            session.setAttribute("access_token", tokenResponse.getAccess_token());
            String encryptedRefresh = keycloakAuthService.encrypt(tokenResponse.getRefresh_token());
            session.setAttribute("refresh_token_encrypted", encryptedRefresh);

            // Log for debugging
            System.out.println("Login: saved access_token in session " + session.getId() + ", token length: " + tokenResponse.getAccess_token().length());

            // Session rotation to prevent session fixation attack
            request.changeSessionId();
            
            // Return new session ID in response header
            return ResponseEntity.ok()
                .header("X-New-Session-Id", session.getId())
                .body("Login successful");
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.badRequest().body("Login failed: " + e.getMessage());
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<String> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            // Try to logout from Keycloak if we have a refresh token
            String encryptedRefresh = (String) session.getAttribute("refresh_token_encrypted");
            if (encryptedRefresh != null) {
                try {
                    String refreshToken = keycloakAuthService.decrypt(encryptedRefresh);
                    keycloakAuthService.logout(refreshToken);
                } catch (Exception e) {
                    // Log the error but continue with session invalidation
                    System.err.println("Failed to logout from Keycloak: " + e.getMessage());
                }
            }
            session.invalidate();
        }
        return ResponseEntity.ok("Logout successful");
    }

    @GetMapping("/protected")
    public ResponseEntity<String> protectedResource() {
        return ResponseEntity.ok("Protected resource accessed successfully");
    }

    @GetMapping("/validate")
    public ResponseEntity<String> validateSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return ResponseEntity.status(401).body("No valid session");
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
                    
                    return ResponseEntity.ok()
                        .header("X-New-Session-Id", session.getId())
                        .body("Session refreshed and valid");
                } catch (Exception e) {
                    session.invalidate();
                    return ResponseEntity.status(401).body("Session invalid");
                }
            } else {
                session.invalidate();
                return ResponseEntity.status(401).body("Session invalid");
            }
        }
        
        return ResponseEntity.ok("Session valid");
    }

    @GetMapping("/callback")
    public ResponseEntity<Map<String, Object>> callback(@RequestParam String code, @RequestParam(required = false) String code_verifier, HttpServletRequest request) {
        try {
            // Exchange authorization code for tokens
            String url = keycloakAuthService.getKeycloakUrl() + "/realms/" + keycloakAuthService.getRealm() + "/protocol/openid-connect/token";
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
            
            MultiValueMap<String, String> map = new LinkedMultiValueMap<>();
            map.add("grant_type", "authorization_code");
            map.add("client_id", keycloakAuthService.getClientId());
            map.add("client_secret", keycloakAuthService.getClientSecret());
            map.add("code", code);
            map.add("redirect_uri", "http://localhost:3000/callback");
            
            // Add PKCE code verifier if provided
            if (code_verifier != null && !code_verifier.isEmpty()) {
                map.add("code_verifier", code_verifier);
            }
            
            HttpEntity<MultiValueMap<String, String>> tokenRequest = new HttpEntity<>(map, headers);
            RestTemplate restTemplate = new RestTemplate();
            ResponseEntity<String> response = restTemplate.postForEntity(url, tokenRequest, String.class);
            
            if (response.getStatusCode().is2xxSuccessful()) {
                TokenResponse tokenResponse = keycloakAuthService.getObjectMapper().readValue(response.getBody(), TokenResponse.class);
                
                HttpSession session = request.getSession(true);
                session.setAttribute("access_token", tokenResponse.getAccess_token());
                String encryptedRefresh = keycloakAuthService.encrypt(tokenResponse.getRefresh_token());
                session.setAttribute("refresh_token_encrypted", encryptedRefresh);
                
                // Log for debugging
                System.out.println("Callback: saved access_token in session " + session.getId() + ", token length: " + tokenResponse.getAccess_token().length());
                
                // Extract user info from ID token to detect authentication source
                String idToken = tokenResponse.getId_token();
                Map<String, Object> idTokenClaims = decodeIdToken(idToken);
                
                String identityProvider = (String) idTokenClaims.get("identity_provider");
                String keycloakUserId = (String) idTokenClaims.get("sub");
                
                Map<String, Object> result = new HashMap<>();
                result.put("success", true);
                result.put("sessionId", session.getId());
                result.put("identityProvider", identityProvider);
                
                // If authenticated via Yandex, save profile data
                if ("yandex".equals(identityProvider)) {
                    // Store keycloak user ID in session for later use
                    session.setAttribute("keycloak_user_id", keycloakUserId);
                    
                    // Try to get Yandex profile data from user info endpoint
                    try {
                        Map<String, Object> yandexProfile = fetchYandexProfileFromKeycloak(keycloakUserId, tokenResponse.getAccess_token());
                        if (!yandexProfile.isEmpty() && yandexProfile.containsKey("id")) {
                            UserProfile savedProfile = yandexProfileService.saveOrUpdateYandexProfile(keycloakUserId, yandexProfile);
                            result.put("profileSaved", true);
                            result.put("profileId", savedProfile.getId().toString());
                        }
                    } catch (Exception e) {
                        System.err.println("Failed to save Yandex profile: " + e.getMessage());
                        result.put("profileSaved", false);
                        result.put("profileError", e.getMessage());
                    }
                }
                
                request.changeSessionId();
                result.put("newSessionId", session.getId());
                
                return ResponseEntity.ok()
                    .header("X-New-Session-Id", session.getId())
                    .body(result);
            } else {
                System.err.println("Keycloak token exchange failed: " + response.getStatusCode() + " - " + response.getBody());
                Map<String, Object> error = new HashMap<>();
                error.put("success", false);
                error.put("error", "Failed to exchange code for tokens");
                error.put("details", response.getBody());
                return ResponseEntity.badRequest().body(error);
            }
        } catch (Exception e) {
            e.printStackTrace();
            System.err.println("Callback error: " + e.getMessage());
            Map<String, Object> error = new HashMap<>();
            error.put("success", false);
            error.put("error", "Callback error: " + e.getMessage());
            return ResponseEntity.badRequest().body(error);
        }
    }

    /**
     * Decode JWT ID token to extract claims
     */
    private Map<String, Object> decodeIdToken(String idToken) {
        try {
            // JWT format: header.payload.signature
            String[] parts = idToken.split("\\.");
            if (parts.length < 2) {
                return Map.of();
            }
            
            String payload = parts[1];
            // Add padding if needed
            while (payload.length() % 4 != 0) {
                payload += "=";
            }
            
            byte[] decodedBytes = Base64.getUrlDecoder().decode(payload);
            String decodedString = new String(decodedBytes);
            
            return objectMapper.readValue(decodedString, Map.class);
        } catch (Exception e) {
            System.err.println("Failed to decode ID token: " + e.getMessage());
            return Map.of();
        }
    }

    /**
     * Fetch Yandex profile data from Keycloak user info endpoint
     */
    private Map<String, Object> fetchYandexProfileFromKeycloak(String keycloakUserId, String accessToken) {
        try {
            // Call Keycloak userinfo endpoint
            String userInfoUrl = keycloakAuthService.getKeycloakUrl() + "/realms/" +
                                keycloakAuthService.getRealm() + "/protocol/openid-connect/userinfo";
            
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(accessToken);
            
            HttpEntity<Void> entity = new HttpEntity<>(headers);
            RestTemplate restTemplate = new RestTemplate();
            ResponseEntity<Map> response = restTemplate.exchange(
                userInfoUrl, HttpMethod.GET, entity, Map.class);
            
            if (response.getStatusCode().is2xxSuccessful()) {
                Map<String, Object> userInfo = response.getBody();
                
                // Extract Yandex-specific attributes that were mapped by identity provider
                Map<String, Object> yandexProfile = new HashMap<>();
                
                // Check if user has Yandex attributes
                if (userInfo.containsKey("yandexId")) {
                    yandexProfile.put("id", userInfo.get("yandexId"));
                }
                if (userInfo.containsKey("email")) {
                    yandexProfile.put("default_email", userInfo.get("email"));
                }
                if (userInfo.containsKey("given_name") || userInfo.containsKey("firstName")) {
                    yandexProfile.put("first_name",
                        userInfo.getOrDefault("given_name", userInfo.get("firstName")));
                }
                if (userInfo.containsKey("family_name") || userInfo.containsKey("lastName")) {
                    yandexProfile.put("last_name",
                        userInfo.getOrDefault("family_name", userInfo.get("lastName")));
                }
                if (userInfo.containsKey("name")) {
                    yandexProfile.put("display_name", userInfo.get("name"));
                }
                
                return yandexProfile;
            }
        } catch (Exception e) {
            System.err.println("Failed to fetch Yandex profile from Keycloak: " + e.getMessage());
        }
        
        return Map.of();
    }

    /**
     * Get Yandex profile for current user
     */
    @GetMapping("/yandex/profile")
    public ResponseEntity<?> getYandexProfile(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return ResponseEntity.status(401).body(Map.of("error", "No valid session"));
        }
        
        String keycloakUserId = (String) session.getAttribute("keycloak_user_id");
        if (keycloakUserId == null) {
            // Try to get from ID token in session
            String accessToken = (String) session.getAttribute("access_token");
            if (accessToken != null) {
                try {
                    // Decode access token to get user ID
                    // This is simplified - in production use proper token introspection
                    Map<String, Object> tokenClaims = decodeIdToken(accessToken);
                    keycloakUserId = (String) tokenClaims.get("sub");
                } catch (Exception e) {
                    // Ignore
                }
            }
        }
        
        if (keycloakUserId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "User not authenticated via Yandex"));
        }
        
        Optional<UserProfile> profile = yandexProfileService.getProfileByKeycloakUserId(keycloakUserId);
        if (profile.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("error", "Profile not found"));
        }
        
        UserProfile userProfile = profile.get();
        YandexProfileResponse response = new YandexProfileResponse(
            userProfile.getId().toString(),
            userProfile.getKeycloakUserId(),
            userProfile.getYandexUserId(),
            userProfile.getEmail(),
            userProfile.getFirstName(),
            userProfile.getLastName(),
            userProfile.getDisplayName(),
            userProfile.getAvatarUrl(),
            userProfile.getPhoneNumber(),
            userProfile.getBirthdate(),
            userProfile.getGender(),
            userProfile.getCreatedAt(),
            userProfile.getUpdatedAt()
        );
        
        return ResponseEntity.ok(response);
    }

    /**
     * Check if current user has Yandex profile
     */
    @GetMapping("/yandex/profile/exists")
    public ResponseEntity<Map<String, Object>> checkYandexProfileExists(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Map<String, Object> result = new HashMap<>();
        
        if (session == null) {
            result.put("exists", false);
            result.put("reason", "No session");
            return ResponseEntity.ok(result);
        }
        
        String keycloakUserId = (String) session.getAttribute("keycloak_user_id");
        if (keycloakUserId == null) {
            result.put("exists", false);
            result.put("reason", "Not Yandex authenticated");
            return ResponseEntity.ok(result);
        }
        
        boolean exists = yandexProfileService.profileExists(keycloakUserId);
        result.put("exists", exists);
        result.put("keycloakUserId", keycloakUserId);
        
        return ResponseEntity.ok(result);
    }

    /**
     * Get current user's JWT access token from session.
     * Used by frontend to authenticate with other services (e.g., reports).
     * If the token is expired, attempt to refresh it using the refresh token stored in session.
     */
    @GetMapping("/token")
    public ResponseEntity<Map<String, Object>> getToken(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Map<String, Object> result = new HashMap<>();
        
        if (session == null) {
            result.put("error", "No active session");
            return ResponseEntity.status(401).body(result);
        }
        
        String accessToken = (String) session.getAttribute("access_token");
        if (accessToken == null || accessToken.isBlank()) {
            result.put("error", "No access token in session");
            return ResponseEntity.status(401).body(result);
        }
        
        // Check if token is expired (simple check - decode JWT and compare expiry)
        try {
            // Decode JWT without validation (just to get expiry)
            String[] parts = accessToken.split("\\.");
            if (parts.length >= 2) {
                String payload = parts[1];
                // Add padding if needed
                while (payload.length() % 4 != 0) {
                    payload += "=";
                }
                byte[] decodedBytes = Base64.getUrlDecoder().decode(payload);
                String decodedString = new String(decodedBytes);
                Map<String, Object> claims = objectMapper.readValue(decodedString, Map.class);
                Long exp = claims.get("exp") != null ? ((Number) claims.get("exp")).longValue() : null;
                if (exp != null) {
                    long now = System.currentTimeMillis() / 1000;
                    if (exp < now) {
                        // Token expired, try to refresh using refresh token
                        String encryptedRefresh = (String) session.getAttribute("refresh_token_encrypted");
                        if (encryptedRefresh != null) {
                            try {
                                String refreshToken = keycloakAuthService.decrypt(encryptedRefresh);
                                TokenResponse newTokens = keycloakAuthService.refreshTokens(refreshToken);
                                session.setAttribute("access_token", newTokens.getAccess_token());
                                String newEncryptedRefresh = keycloakAuthService.encrypt(newTokens.getRefresh_token());
                                session.setAttribute("refresh_token_encrypted", newEncryptedRefresh);
                                accessToken = newTokens.getAccess_token();
                                System.out.println("Token refreshed via /auth/token endpoint");
                            } catch (Exception e) {
                                System.err.println("Failed to refresh token: " + e.getMessage());
                                // Continue with expired token - will fail later
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            // If decoding fails, just proceed with the token as is
            System.err.println("Failed to decode token for expiry check: " + e.getMessage());
        }
        
        result.put("access_token", accessToken);
        result.put("token_type", "Bearer");
        return ResponseEntity.ok(result);
    }
}
