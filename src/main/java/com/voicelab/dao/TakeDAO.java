package com.voicelab.dao;

import com.voicelab.models.Take;
import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO для дублей (день 10): таблица takes.
 * На «раунд + игрок + реплика» хранится один дубль: запись поверх заменяет старый (UNIQUE и ON DUPLICATE KEY).
 */
public class TakeDAO {

    private static final String SELECT =
            "SELECT id, round_id, user_id, line_id, file_url, effect, duration_ms, offset_ms, created_at FROM takes ";

    /**
     * Сохраняет дубль. Если игрок уже записывал эту реплику в раунде — заменяет файл, эффект и длительность,
     * ID дубля остаётся прежним. @return ID дубля
     */
    public int save(Take take) throws SQLException {
        String sql = "INSERT INTO takes (round_id, user_id, line_id, file_url, effect, duration_ms, offset_ms) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?) AS new ON DUPLICATE KEY UPDATE "
                + "file_url = new.file_url, effect = new.effect, duration_ms = new.duration_ms, offset_ms = new.offset_ms, "
                + "created_at = CURRENT_TIMESTAMP, id = LAST_INSERT_ID(takes.id)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, take.getRoundId());
            ps.setInt(2, take.getUserId());
            ps.setInt(3, take.getLineId());
            ps.setString(4, take.getFileUrl());
            ps.setString(5, take.getEffect().name());
            ps.setInt(6, take.getDurationMs());
            ps.setInt(7, take.getOffsetMs());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    take.setId(keys.getInt(1));
                }
            }
        }
        return take.getId();
    }

    public Optional<Take> find(int roundId, int userId, int lineId) throws SQLException {
        List<Take> list = findMany(SELECT + "WHERE round_id = ? AND user_id = ? AND line_id = ?", roundId, userId, lineId);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /** Все дубли раунда — для просмотра версий: по игрокам, внутри — по порядку реплик. */
    public List<Take> findByRound(int roundId) throws SQLException {
        return findMany(SELECT + "WHERE round_id = ? ORDER BY user_id, line_id", roundId);
    }

    /** Дубли одного игрока в раунде — его версия сцены. */
    public List<Take> findByPlayer(int roundId, int userId) throws SQLException {
        return findMany(SELECT + "WHERE round_id = ? AND user_id = ? ORDER BY line_id", roundId, userId);
    }

    /** Файлы всех дублей пака (по всем раундам) — удалить с диска вместе с паком: каскад в базе файлы не трогает. */
    public List<String> findFilesByPack(int packId) throws SQLException {
        List<String> files = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT t.file_url FROM takes t JOIN rounds r ON r.id = t.round_id WHERE r.pack_id = ?")) {
            ps.setInt(1, packId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) files.add(rs.getString(1));
            }
        }
        return files;
    }

    /** Сменить эффект дубля без перезаписи (день 16). */
    public boolean updateEffect(int takeId, Take.Effect effect) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE takes SET effect = ? WHERE id = ?")) {
            ps.setString(1, effect.name());
            ps.setInt(2, takeId);
            return ps.executeUpdate() == 1;
        }
    }

    public Optional<Take> findById(int takeId) throws SQLException {
        List<Take> list = findMany(SELECT + "WHERE id = ?", takeId);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public boolean delete(int takeId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM takes WHERE id = ?")) {
            ps.setInt(1, takeId);
            return ps.executeUpdate() == 1;
        }
    }

    private List<Take> findMany(String sql, Object... params) throws SQLException {
        List<Take> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Take t = new Take(rs.getInt("round_id"), rs.getInt("user_id"), rs.getInt("line_id"),
                            rs.getString("file_url"), rs.getInt("duration_ms"));
                    t.setId(rs.getInt("id"));
                    t.setEffect(Take.Effect.valueOf(rs.getString("effect")));
                    t.setOffsetMs(rs.getInt("offset_ms"));
                    Timestamp created = rs.getTimestamp("created_at");
                    t.setCreatedAt(created != null ? created.toLocalDateTime() : null);
                    result.add(t);
                }
            }
        }
        return result;
    }
}
