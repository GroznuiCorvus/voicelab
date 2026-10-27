package com.voicelab.dao;

import com.voicelab.models.Notification;
import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DAO уведомлений (день 20): таблица notifications. Отправляет уведомления NotificationService.
 */
public class NotificationDAO extends BaseDAO {

    /**
     * Сохранить уведомление.
     * @param n уведомление без ID
     * @return то же уведомление с ID и временем создания
     * @throws SQLException ошибка базы данных
     */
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
        n.setCreatedAt(LocalDateTime.now());
        return n;
    }

    /**
     * Последние уведомления пользователя, новые сверху.
     * @param userId получатель
     * @param limit сколько показать
     * @return уведомления
     * @throws SQLException ошибка базы данных
     */
    public List<Notification> latest(int userId, int limit) throws SQLException {
        return query("SELECT * FROM notifications WHERE user_id = ? ORDER BY id DESC LIMIT ?", NotificationDAO::mapRow, userId, limit);
    }

    /**
     * @param userId получатель
     * @return сколько непрочитанных
     * @throws SQLException ошибка базы данных
     */
    public int unread(int userId) throws SQLException {
        return count("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = FALSE", userId);
    }

    /**
     * Отметить прочитанными все уведомления пользователя или одно — только своё.
     * @param userId владелец уведомлений
     * @param id ID уведомления; 0 — все
     * @return сколько отмечено
     * @throws SQLException ошибка базы данных
     */
    public int markRead(int userId, int id) throws SQLException {
        return id > 0
                ? update("UPDATE notifications SET is_read = TRUE WHERE user_id = ? AND is_read = FALSE AND id = ?", userId, id)
                : update("UPDATE notifications SET is_read = TRUE WHERE user_id = ? AND is_read = FALSE", userId);
    }

    private static Notification mapRow(ResultSet rs) throws SQLException {
        Notification n = new Notification(rs.getInt("user_id"), Notification.Type.valueOf(rs.getString("type")),
                rs.getString("text"), rs.getString("link"));
        n.setId(rs.getInt("id"));
        n.setRead(rs.getBoolean("is_read"));
        Timestamp t = rs.getTimestamp("created_at");
        n.setCreatedAt(t == null ? null : t.toLocalDateTime());
        return n;
    }
}
