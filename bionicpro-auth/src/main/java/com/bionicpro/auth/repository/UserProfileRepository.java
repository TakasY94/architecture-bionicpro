package com.bionicpro.auth.repository;

import com.bionicpro.auth.model.entity.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {
    
    Optional<UserProfile> findByKeycloakUserId(String keycloakUserId);
    
    Optional<UserProfile> findByYandexUserId(String yandexUserId);
    
    Optional<UserProfile> findByEmail(String email);
    
    boolean existsByYandexUserId(String yandexUserId);
    
    boolean existsByKeycloakUserId(String keycloakUserId);
}