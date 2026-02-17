package com.bionicpro.reports.service;

import com.bionicpro.reports.model.dto.ReportResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportStorageService {

    private final S3Client s3Client;
    private final ObjectMapper objectMapper;
    
    @Value("${s3.bucket-name:reports}")
    private String bucketName;
    
    @Value("${cdn.base-url:http://nginx-cdn}")
    private String cdnBaseUrl;
    
    @Value("${cache.ttl.hours:24}")
    private int cacheTtlHours;

    /**
     * Store a report in S3 and return the CDN URL
     */
    public String storeReport(Integer userId, ReportResponse report) throws IOException {
        String key = generateReportKey(userId, "last30days", LocalDate.now());
        
        // Add metadata to the report
        ReportResponse enrichedReport = enrichReportWithMetadata(report);
        
        // Serialize report to JSON
        String json = objectMapper.writeValueAsString(enrichedReport);
        
        // Upload to S3
        s3Client.putObject(PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType("application/json")
                .metadata(generateMetadata(userId))
                .build(), RequestBody.fromString(json));
        
        log.info("Report stored in S3: bucket={}, key={}, userId={}", bucketName, key, userId);
        
        return generateCdnUrl(key);
    }

    /**
     * Get a report from S3 if it exists and is not expired
     */
    public Optional<ReportResponse> getReport(Integer userId) {
        String key = generateReportKey(userId, "last30days", LocalDate.now());
        
        try {
            // Check if object exists
            HeadObjectRequest headRequest = HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();
            
            HeadObjectResponse headResponse = s3Client.headObject(headRequest);
            
            // Check if report is expired (based on metadata or file age)
            if (isReportExpired(headResponse)) {
                log.debug("Report found but expired: userId={}, key={}", userId, key);
                return Optional.empty();
            }
            
            // Get the object
            GetObjectRequest getRequest = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();
            
            String json = s3Client.getObjectAsBytes(getRequest).asUtf8String();
            ReportResponse report = objectMapper.readValue(json, ReportResponse.class);
            
            log.debug("Report retrieved from S3 cache: userId={}, key={}", userId, key);
            return Optional.of(report);
            
        } catch (NoSuchKeyException e) {
            log.debug("Report not found in S3: userId={}, key={}", userId, key);
            return Optional.empty();
        } catch (S3Exception e) {
            log.error("Error accessing S3 for userId={}: {}", userId, e.getMessage(), e);
            return Optional.empty();
        } catch (IOException e) {
            log.error("Error deserializing report for userId={}: {}", userId, e.getMessage(), e);
            return Optional.empty();
        }
    }

    /**
     * Check if a report exists in S3 (without fetching the content)
     */
    public boolean reportExists(Integer userId) {
        String key = generateReportKey(userId, "last30days", LocalDate.now());
        
        try {
            HeadObjectRequest request = HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();
            
            HeadObjectResponse response = s3Client.headObject(request);
            return !isReportExpired(response);
            
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            log.error("Error checking report existence in S3 for userId={}: {}", userId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * Delete a report from S3 (cache invalidation)
     */
    public void deleteReport(Integer userId) {
        String key = generateReportKey(userId, "last30days", LocalDate.now());
        
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build());
            
            log.info("Report deleted from S3: userId={}, key={}", userId, key);
        } catch (S3Exception e) {
            log.error("Error deleting report from S3 for userId={}: {}", userId, e.getMessage(), e);
        }
    }

    /**
     * Generate S3 key for report storage
     * Format: {userId}/{reportType}/{date}.json
     */
    private String generateReportKey(Integer userId, String reportType, LocalDate date) {
        String dateStr = date.format(DateTimeFormatter.ISO_DATE);
        return String.format("%d/%s/%s.json", userId, reportType, dateStr);
    }

    /**
     * Generate CDN URL for accessing the report
     */
    private String generateCdnUrl(String key) {
        return String.format("%s/%s", cdnBaseUrl, key);
    }

    /**
     * Check if report is expired based on metadata
     */
    private boolean isReportExpired(HeadObjectResponse response) {
        try {
            // Check if metadata contains generation timestamp
            String generatedAtStr = response.metadata().get("generated-at");
            if (generatedAtStr != null) {
                LocalDateTime generatedAt = LocalDateTime.parse(generatedAtStr);
                LocalDateTime expiryTime = generatedAt.plusHours(cacheTtlHours);
                return LocalDateTime.now().isAfter(expiryTime);
            }
            
            // Fallback: check last modified time (convert Instant to LocalDateTime)
            java.time.Instant lastModifiedInstant = response.lastModified();
            LocalDateTime lastModified = lastModifiedInstant.atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
            LocalDateTime expiryTime = lastModified.plusHours(cacheTtlHours);
            return LocalDateTime.now().isAfter(expiryTime);
            
        } catch (Exception e) {
            log.warn("Error checking report expiration: {}", e.getMessage());
            return false; // Don't treat as expired if we can't determine
        }
    }

    /**
     * Add metadata to the report
     */
    private ReportResponse enrichReportWithMetadata(ReportResponse report) {
        // The report already has calculatedAt field, we can use that
        // No modification needed for now
        return report;
    }

    /**
     * Generate S3 metadata for the report
     */
    private java.util.Map<String, String> generateMetadata(Integer userId) {
        return java.util.Map.of(
                "generated-at", LocalDateTime.now().toString(),
                "user-id", userId.toString(),
                "report-type", "last30days",
                "cache-ttl-hours", String.valueOf(cacheTtlHours)
        );
    }
}