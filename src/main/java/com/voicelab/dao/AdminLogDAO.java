package com.voicelab.dao;

import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Журнал действий администратора (день 20): таблица admin_log — кто, что, когда и над чем сделал.
 * Записи только добавляются; изменить или удалить запись из приложения нельзя.
 */
public class AdminLogDAO extends BaseDAO {

    /** Что сделал администратор (столбец action) и как это называется в журнале. */
    public enum Action {
        BLOCK("Блокировка"), UNBLOCK("Разблокировка"), ROLE("Смена роли"), HIDE_PACK("Скрыт пак"),
        RESTORE_PACK("Пак восстановлен"), REJECT_REPORTS("Жалобы отклонены"), CLOSE_LOBBY("Лобби закрыто");

        public final String title;

        Action(String title) {
            this.title = title;
        }

        public String getTitle() { return title; }
        public String getName() { return name(); }
    }

    /** Над чем действие: пользователь, пак или лобби (столбец target_type). */
    public enum Target {
        USER, PACK, LOBBY
    }

    /**
     * Записать действие в журнал.
     * @param adminId кто сделал
     * @param action что сделал
     * @param target над чем
     * @param targetId ID пользователя, пака или комнаты
     * @param targetName логин, название или код на момент действия
     * @param details причина, срок, новая роль; может быть null
     * @throws SQLException ошибка базы данных
     */
    public void add(int adminId, Action action, Target target, int targetId, String targetName, String details) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("INSERT INTO admin_log (admin_id, action, target_type, target_id, target_name, details) "
                     + "VALUES (?, ?, ?, ?, ?, ?)")) {
            ps.setInt(1, adminId);
            ps.setString(2, action.name());
            ps.setString(3, target.name());
            ps.setInt(4, targetId);
            ps.setString(5, targetName.length() > 100 ? targetName.substring(0, 100) : targetName);
            ps.setString(6, details == null || details.length() <= 500 ? details : details.substring(0, 500));
            ps.executeUpdate();
        }
    }

    /**
     * Последние записи, новые сверху; action = null — все действия, text — часть имени цели или администратора.
     * Каждая запись — карта: time, admin, action, actionTitle, target, targetId, targetName, details.
     */
    public List<Map<String, Object>> latest(Action action, String text, int limit) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT l.*, u.username FROM admin_log l JOIN users u ON u.id = l.admin_id WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (action != null) {
            sql.append(" AND l.action = ?");
            params.add(action.name());
        }
        if (text != null && !text.isEmpty()) {
            sql.append(" AND (l.target_name LIKE ? OR u.username LIKE ?)");
            String like = "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY l.id DESC LIMIT ?");
        params.add(limit);
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    Timestamp t = rs.getTimestamp("created_at");
                    row.put("time", t == null ? "" : t.toLocalDateTime().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")));
                    row.put("admin", rs.getString("username"));
                    Action a = Action.valueOf(rs.getString("action"));
                    row.put("action", a.name());
                    row.put("actionTitle", a.title);
                    row.put("target", rs.getString("target_type"));
                    row.put("targetId", rs.getInt("target_id"));
                    row.put("targetName", rs.getString("target_name"));
                    row.put("details", rs.getString("details"));
                    rows.add(row);
                }
            }
        }
        return rows;
    }
}
