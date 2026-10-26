package com.voicelab.dao;

import com.voicelab.models.Notification;
import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO уведомлений (день 20): таблица notifications. Отправляет уведомления NotificationService.
 */
public class NotificationDAO {

    /** @return уведомление с ID и временем создания */
    public Notification create(Notification n) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("INSERT INTO notifications (user_id, type, text, link) VALUES (?, ?, ?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, n.getUserId());
            ps.setString(2, n.getType().name());
            ps.setString(3, n.getText());
            ps.setString(4, n.getLink());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                n.setId(keys.getInt(1));
            }
        }
        n.setCreatedAt(java.time.LocalDateTime.now());
        return n;
    }

    /** Последние уведомления пользователя, новые сверху. */
    public List<Notification> latest(int userId, int limit) throws SQLException {
        List<Notification> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM notifications WHERE user_id = ? ORDER BY id DESC LIMIT ?")) {
            ps.setInt(1, userId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Notification n = new Notification(rs.getInt("user_id"), Notification.Type.valueOf(rs.getString("type")),
                            rs.getString("text"), rs.getString("link"));
                    n.setId(rs.getInt("id"));
                    n.setRead(rs.getBoolean("is_read"));
                    Timestamp t = rs.getTimestamp("created_at");
                    n.setCreatedAt(t == null ? null : t.toLocalDateTime());
                    result.add(n);
                }
            }
        }
        return result;
    }

    public int unread(int userId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = FALSE")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Отметить прочитанными все уведомления пользователя или одно (id > 0) — только своё. */
    public int markRead(int userId, int id) throws SQLException {
        String sql = "UPDATE notifications SET is_read = TRUE WHERE user_id = ? AND is_read = FALSE" + (id > 0 ? " AND id = ?" : "");
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            if (id > 0) ps.setInt(2, id);
            return ps.executeUpdate();
        }
    }
}
