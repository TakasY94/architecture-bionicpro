package com.bionicpro.reports.model.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CachedReportResponse {
    
    public enum CacheStatus {
        HIT, MISS, EXPIRED
    }
    
    private ReportResponse report;
    private CacheMetadata cacheMetadata;
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CacheMetadata {
        private CacheStatus cacheStatus;
        private String cdnUrl;
        
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
        private LocalDateTime generatedAt;
        
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
        private LocalDateTime expiresAt;
        
        private Long generationTimeMs;
        private String storageLocation; // "S3" or "DATABASE"
    }
}