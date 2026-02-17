package com.bionicpro.reports.controller;

import com.bionicpro.reports.model.dto.CachedReportResponse;
import com.bionicpro.reports.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/me")
    public ResponseEntity<CachedReportResponse> getMyReport() {
        CachedReportResponse report = reportService.getReportForCurrentUser();
        return ResponseEntity.ok(report);
    }

    @GetMapping("/{userId}")
    public ResponseEntity<CachedReportResponse> getUserReport(@PathVariable Integer userId) {
        CachedReportResponse report = reportService.getReportForUser(userId);
        return ResponseEntity.ok(report);
    }
    
    @PostMapping("/{userId}/invalidate-cache")
    public ResponseEntity<Void> invalidateCache(@PathVariable Integer userId) {
        reportService.invalidateCache(userId);
        return ResponseEntity.ok().build();
    }
}