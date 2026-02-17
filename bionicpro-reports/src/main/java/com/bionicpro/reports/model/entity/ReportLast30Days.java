package com.bionicpro.reports.model.entity;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
public class ReportLast30Days {

    private Integer userId;

    private Client client;

    private LocalDate periodStart;

    private LocalDate periodEnd;

    private String prosthesisType;

    private Short daysWorn;

    private Double avgDailyWearHours;

    private Double totalUsageHours;

    private Long totalSteps;

    private Integer totalGrasps;

    private Double avgBatteryLevelPct;

    private Double maxTemperatureC;

    private Integer errorCount;

    private Short fallIncidents;

    private Double primaryActivityPct;

    private String progressNote;

    private LocalDateTime dataCalculatedAt;
}