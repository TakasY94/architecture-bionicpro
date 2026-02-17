package com.bionicpro.auth.service;

import com.bionicpro.auth.model.entity.UserProfile;
import com.bionicpro.auth.repository.UserProfileRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

@Service
public class YandexProfileService {
    
    private final UserProfileRepository userProfileRepository;
    private final KeycloakAuthService keycloakAuthService;
    private final ObjectMapper objectMapper;
    
    public YandexProfileService(UserProfileRepository userProfileRepository,
                               KeycloakAuthService keycloakAuthService,
                               ObjectMapper objectMapper) {
        this.userProfileRepository = userProfileRepository;
        this.keycloakAuthService = keycloakAuthService;
        this.objectMapper = objectMapper;
    }
    

    @Transactional
    public UserProfile saveOrUpdateYandexProfile(String keycloakUserId, Map<String, Object> yandexProfileData) {
        String yandexUserId = (String) yandexProfileData.get("id");
        if (yandexUserId == null) {
            throw new IllegalArgumentException("Yandex profile data must contain 'id' field");
        }
        
        Optional<UserProfile> existingProfile = userProfileRepository.findByYandexUserId(yandexUserId);
        UserProfile userProfile;
        
        if (existingProfile.isPresent()) {
            userProfile = existingProfile.get();
            if (!userProfile.getKeycloakUserId().equals(keycloakUserId)) {
                userProfile.setKeycloakUserId(keycloakUserId);
            }
        } else {
            userProfile = new UserProfile(keycloakUserId, yandexUserId);
        }
        
        updateProfileFromYandexData(userProfile, yandexProfileData);
        
        try {
            userProfile.setRawProfileData(objectMapper.writeValueAsString(yandexProfileData));
        } catch (JsonProcessingException e) {
            userProfile.setRawProfileData("{\"error\": \"Failed to serialize profile data\"}");
        }
        
        return userProfileRepository.save(userProfile);
    }
    
    /**
     * Update profile fields from Yandex data
     */
    private void updateProfileFromYandexData(UserProfile profile, Map<String, Object> yandexData) {
        profile.setEmail((String) yandexData.get("default_email"));
        profile.setFirstName((String) yandexData.get("first_name"));
        profile.setLastName((String) yandexData.get("last_name"));
        profile.setDisplayName((String) yandexData.get("display_name"));
        
        String avatarId = (String) yandexData.get("default_avatar_id");
        if (avatarId != null && !avatarId.isEmpty()) {
            profile.setAvatarUrl("https://avatars.yandex.net/get-yapic/" + avatarId + "/islands-200");
        }
        
        profile.setPhoneNumber((String) yandexData.get("default_phone"));
        
        String birthdateStr = (String) yandexData.get("birthday");
        if (birthdateStr != null && !birthdateStr.isEmpty()) {
            try {
                profile.setBirthdate(java.time.LocalDate.parse(birthdateStr));
            } catch (Exception e) {
                System.err.println("Failed to parse birthdate: " + birthdateStr);
            }
        }
        
        profile.setGender((String) yandexData.get("sex"));
    }
    
    /**
     * Get user profile by Keycloak user ID
     */
    public Optional<UserProfile> getProfileByKeycloakUserId(String keycloakUserId) {
        return userProfileRepository.findByKeycloakUserId(keycloakUserId);
    }
    
    /**
     * Get user profile by Yandex user ID
     */
    public Optional<UserProfile> getProfileByYandexUserId(String yandexUserId) {
        return userProfileRepository.findByYandexUserId(yandexUserId);
    }
    
    /**
     * Check if user profile exists for Keycloak user ID
     */
    public boolean profileExists(String keycloakUserId) {
        return userProfileRepository.existsByKeycloakUserId(keycloakUserId);
    }
    
    /**
     * Delete user profile by Keycloak user ID
     */
    @Transactional
    public void deleteProfile(String keycloakUserId) {
        userProfileRepository.findByKeycloakUserId(keycloakUserId)
            .ifPresent(userProfileRepository::delete);
    }
    
    /**
     * Create a UserProfile from Yandex OAuth response
     */
    public UserProfile createProfileFromYandexOAuth(String keycloakUserId, Map<String, Object> yandexUserInfo) {
        return saveOrUpdateYandexProfile(keycloakUserId, yandexUserInfo);
    }
}