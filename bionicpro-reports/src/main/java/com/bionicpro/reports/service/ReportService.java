package com.bionicpro.reports.service;

import com.bionicpro.reports.model.dto.CachedReportResponse;
import com.bionicpro.reports.model.dto.ReportResponse;
import com.bionicpro.reports.model.entity.Client;
import com.bionicpro.reports.model.entity.ReportLast30Days;
import com.bionicpro.reports.repository.clickhouse.ClickHouseClientRepository;
import com.bionicpro.reports.repository.clickhouse.ClickHouseReportRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {


    private final UserService userService;
    private final ReportStorageService reportStorageService;
    private final ClickHouseClientRepository clickHouseClientRepository;
    private final ClickHouseReportRepository clickHouseReportRepository;

    public CachedReportResponse getReportForCurrentUser() {
        long startTime = System.currentTimeMillis();
        
        String email = userService.getCurrentUserEmail()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User email not found in token"));

        Client client = clickHouseClientRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client not found for email: " + email));

        return getReportWithCache(client.getUserId(), startTime);
    }

    public CachedReportResponse getReportForUser(Integer userId) {
        long startTime = System.currentTimeMillis();
        // Additional authorization check could be added here (e.g., admin only)
        return getReportWithCache(userId, startTime);
    }

    private CachedReportResponse getReportWithCache(Integer userId, long startTime) {
        CachedReportResponse.CacheStatus cacheStatus;
        ReportResponse report;
        String cdnUrl = null;
        String storageLocation = "DATABASE";
        
        // 1. Check S3 cache first
        Optional<ReportResponse> cachedReport = reportStorageService.getReport(userId);
        
        if (cachedReport.isPresent()) {
            // Cache hit
            cacheStatus = CachedReportResponse.CacheStatus.HIT;
            report = cachedReport.get();
            storageLocation = "S3";
            log.debug("Cache HIT for userId={}", userId);
        } else {
            // Cache miss - generate from database
            cacheStatus = CachedReportResponse.CacheStatus.MISS;
            ReportLast30Days dbReport = clickHouseReportRepository.findById(userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found for user ID: " + userId));

            report = mapToResponse(dbReport);

            // Store in S3 for future requests
            try {
                cdnUrl = reportStorageService.storeReport(userId, report);
                storageLocation = "S3"; // Now stored in S3
                log.debug("Cache MISS for userId={}, stored in S3", userId);
            } catch (IOException e) {
                log.error("Failed to store report in S3 for userId={}: {}", userId, e.getMessage(), e);
                // Continue without S3 storage - report is still generated from DB
            }
        }
        
        long generationTime = System.currentTimeMillis() - startTime;
        
        // Build response with cache metadata
        return CachedReportResponse.builder()
                .report(report)
                .cacheMetadata(CachedReportResponse.CacheMetadata.builder()
                        .cacheStatus(cacheStatus)
                        .cdnUrl(cdnUrl)
                        .generatedAt(LocalDateTime.now())
                        .expiresAt(LocalDateTime.now().plusHours(24)) // 24h TTL
                        .generationTimeMs(generationTime)
                        .storageLocation(storageLocation)
                        .build())
                .build();
    }

    private Optional<Object> findById(Integer userId) {
        return null;
    }

    private ReportResponse mapToResponse(ReportLast30Days report) {
        return ReportResponse.builder()
                .period(ReportResponse.Period.builder()
                        .start(report.getPeriodStart())
                        .end(report.getPeriodEnd())
                        .build())
                .daysWorn(report.getDaysWorn() != null ? report.getDaysWorn() : 0)
                .totalDays(30) // fixed as per requirement
                .averageDailyWearHours(report.getAvgDailyWearHours() != null ? report.getAvgDailyWearHours() : 0.0)
                .totalUsageHours(report.getTotalUsageHours() != null ? report.getTotalUsageHours() : 0.0)
                .totalSteps(report.getTotalSteps() != null ? report.getTotalSteps() : 0L)
                .averageBatteryLevel(report.getAvgBatteryLevelPct() != null ? report.getAvgBatteryLevelPct() : 0.0)
                .maxTemperature(report.getMaxTemperatureC() != null ? report.getMaxTemperatureC() : 0.0)
                .errorCount(report.getErrorCount() != null ? report.getErrorCount() : 0)
                .errorSeverity("non-critical") // could be derived from error codes
                .fallIncidents(report.getFallIncidents() != null ? report.getFallIncidents() : 0)
                .prosthesisType(report.getProsthesisType())
                .progressNote(report.getProgressNote())
                .calculatedAt(report.getDataCalculatedAt())
                .build();
    }
    
    /**
     * Invalidate cache for a user (admin function)
     */
    public void invalidateCache(Integer userId) {
        reportStorageService.deleteReport(userId);
        log.info("Cache invalidated for userId={}", userId);
    }
}