package com.bionicpro.reports.repository.clickhouse;

import com.bionicpro.reports.model.entity.Client;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.Optional;

@Repository
public class ClickHouseClientRepository {

    private final DataSource clickhouseDataSource;

    public ClickHouseClientRepository(DataSource clickhouseDataSource) {
        this.clickhouseDataSource = clickhouseDataSource;
    }

    private Client mapResultSetToClient(ResultSet rs) throws SQLException {
        Client client = new Client();
        client.setUserId(rs.getInt("user_id"));
        client.setUserName(rs.getString("user_name"));
        client.setEmail(rs.getString("email"));
        client.setAge(rs.getInt("age")); // nullable
        client.setProsthesisType(rs.getString("prosthesis_type"));
        client.setRegistrationDate(rs.getDate("registration_date").toLocalDate());
        // created_at is DateTime in ClickHouse, but LocalDateTime in entity
        java.sql.Timestamp createdAt = rs.getTimestamp("created_at");
        if (createdAt != null) {
            client.setCreatedAt(createdAt.toLocalDateTime());
        }
        return client;
    }

    public Optional<Client> findByEmail(String email) {
        String sql = "SELECT * FROM crm_olap.clients WHERE email = ?";
        
        try (Connection conn = clickhouseDataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setString(1, email);
            
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    Client client = mapResultSetToClient(rs);
                    return Optional.of(client);
                } else {
                    return Optional.empty();
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error querying ClickHouse for client with email: " + email, e);
        }
    }

    public Optional<Client> findById(Integer userId) {
        String sql = "SELECT * FROM crm_olap.clients WHERE user_id = ?";
        
        try (Connection conn = clickhouseDataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, userId);
            
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    Client client = mapResultSetToClient(rs);
                    return Optional.of(client);
                } else {
                    return Optional.empty();
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error querying ClickHouse for client with user_id: " + userId, e);
        }
    }
}