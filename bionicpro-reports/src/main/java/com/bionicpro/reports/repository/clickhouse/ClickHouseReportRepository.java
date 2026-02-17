package com.bionicpro.reports.repository.clickhouse;

import com.bionicpro.reports.model.entity.ReportLast30Days;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.Optional;

@Repository
public class ClickHouseReportRepository {

    private final DataSource clickhouseDataSource;

    public ClickHouseReportRepository(DataSource clickhouseDataSource) {
        this.clickhouseDataSource = clickhouseDataSource;
    }

    private ReportLast30Days mapResultSetToReport(ResultSet rs) throws SQLException {
        ReportLast30Days report = new ReportLast30Days();
        report.setUserId(rs.getInt("user_id"));
        report.setPeriodStart(rs.getDate("period_start").toLocalDate());
        report.setPeriodEnd(rs.getDate("period_end").toLocalDate());
        report.setProsthesisType(rs.getString("prosthesis_type"));
        report.setDaysWorn(rs.getShort("days_worn"));
        report.setAvgDailyWearHours(rs.getDouble("avg_daily_wear_hours"));
        report.setTotalUsageHours(rs.getDouble("total_usage_hours"));
        report.setTotalSteps(rs.getLong("total_steps"));
        report.setTotalGrasps(rs.getInt("total_grasps"));
        report.setAvgBatteryLevelPct(rs.getDouble("avg_battery_level_pct"));
        report.setMaxTemperatureC(rs.getDouble("max_temperature_c"));
        report.setErrorCount(rs.getInt("error_count"));
        report.setFallIncidents(rs.getShort("fall_incidents"));
        report.setPrimaryActivityPct(rs.getDouble("primary_activity_pct"));
        report.setProgressNote(rs.getString("progress_note"));
        // Note: data_calculated_at is DateTime in ClickHouse but LocalDateTime in entity
        // We'll handle the conversion
        java.sql.Timestamp timestamp = rs.getTimestamp("data_calculated_at");
        if (timestamp != null) {
            report.setDataCalculatedAt(timestamp.toLocalDateTime());
        }
        return report;
    }

    public Optional<ReportLast30Days> findById(Integer userId) {
        String sql = "SELECT * FROM crm_olap.report_last_30_days WHERE user_id = ?";
        
        try (Connection conn = clickhouseDataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, userId);
            
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    ReportLast30Days report = mapResultSetToReport(rs);
                    return Optional.of(report);
                } else {
                    return Optional.empty();
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error querying ClickHouse for report with user_id: " + userId, e);
        }
    }

    public boolean existsById(Integer userId) {
        String sql = "SELECT COUNT(*) as count FROM crm_olap.report_last_30_days WHERE user_id = ?";
        
        try (Connection conn = clickhouseDataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, userId);
            
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    int count = rs.getInt("count");
                    return count > 0;
                }
                return false;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error checking existence of report with user_id: " + userId, e);
        }
    }
}