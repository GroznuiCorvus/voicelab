package com.voicelab.dao;

import com.voicelab.models.Export;
import com.voicelab.models.Pack;
import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO готовых озвучек (день 19): таблица exports и лайки export_likes.
 * Архивы дня 1 (round_id = NULL) в списки и лимит файлов не попадают. Кто что может (смотреть, удалить, поделиться),
 * проверяет ExportController; здесь — только запросы.
 */
public class ExportDAO {

    /** Озвучка с паком, владельцем, автором версии и лайками; ? — кто смотрит (для отметки «мой лайк»). */
    private static final String SELECT = "SELECT e.*, r.pack_id, p.title AS pack_title, p.source_type, p.video_url, p.poster_url, u.username AS owner_name, "
            + "v.username AS version_name, "
            + "(SELECT COUNT(*) FROM export_likes l WHERE l.export_id = e.id) AS likes, "
            + "EXISTS (SELECT 1 FROM export_likes l WHERE l.export_id = e.id AND l.user_id = ?) AS liked "
            + "FROM exports e JOIN rounds r ON r.id = e.round_id JOIN packs p ON p.id = r.pack_id "
            + "JOIN users u ON u.id = e.user_id LEFT JOIN users v ON v.id = e.version_of ";

    // ===== Создание и изменение =====

    /** @return ID новой записи */
    public int create(Export e) throws SQLException {
        String sql = "INSERT INTO exports (room_id, user_id, round_id, version_of, audio_url, file_format, kind, file_size, duration_ms) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, e.getRoomId());
            ps.setInt(2, e.getUserId());
            ps.setInt(3, e.getRoundId());
            if (e.getVersionOf() == null) ps.setNull(4, Types.INTEGER);
            else ps.setInt(4, e.getVersionOf());
            ps.setString(5, e.getFileUrl());
            ps.setString(6, e.getFormat().name());
            ps.setString(7, e.getKind().name());
            ps.setLong(8, e.getFileSize());
            ps.setInt(9, e.getDurationMs());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    /** Ключ ссылки «Поделиться»; ставится один раз — повторное нажатие отдаёт ту же ссылку. */
    public boolean setShareKey(int id, String key) throws SQLException {
        return update("UPDATE exports SET share_key = ? WHERE id = ? AND share_key IS NULL", key, id);
    }

    public boolean setPublic(int id, boolean visible) throws SQLException {
        return update("UPDATE exports SET is_public = ? WHERE id = ?", visible, id);
    }

    public boolean delete(int id) throws SQLException {
        return update("DELETE FROM exports WHERE id = ?", id);
    }

    /** Поставить или убрать лайк. @return лайков у озвучки после изменения */
    public int like(int userId, int exportId, boolean on) throws SQLException {
        update(on ? "INSERT IGNORE INTO export_likes (user_id, export_id) VALUES (?, ?)"
                : "DELETE FROM export_likes WHERE user_id = ? AND export_id = ?", userId, exportId);
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM export_likes WHERE export_id = ?")) {
            ps.setInt(1, exportId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    // ===== Поиск =====

    public Optional<Export> findById(int id, int viewerId) throws SQLException {
        List<Export> list = findMany(SELECT + "WHERE e.id = ?", viewerId, id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public Optional<Export> findByShareKey(String key) throws SQLException {
        List<Export> list = findMany(SELECT + "WHERE e.share_key = ?", 0, key);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /** Файлы пользователя, новые сверху. */
    public List<Export> findByUser(int userId) throws SQLException {
        return findMany(SELECT + "WHERE e.user_id = ? ORDER BY e.created_at DESC, e.id DESC", userId, userId);
    }

    /** Файлы пользователя из одного раунда — список на странице итогов. */
    public List<Export> findByRound(int roundId, int userId) throws SQLException {
        return findMany(SELECT + "WHERE e.round_id = ? AND e.user_id = ? ORDER BY e.id DESC", userId, roundId, userId);
    }

    /** Сколько файлов хранит пользователь (не больше Export.LIMIT_PER_USER). */
    public int countByUser(int userId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM exports WHERE user_id = ? AND round_id IS NOT NULL")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /**
     * Галерея лучших озвучек недели: показанные владельцем в галерее за последние days дней, больше лайков — выше.
     * Из каталога должен быть и пак (скрытый администратором пак уводит из галереи и его озвучки).
     */
    public List<Export> gallery(int viewerId, int days, int limit) throws SQLException {
        return findMany(SELECT + "WHERE e.is_public = TRUE AND p.status = 'PUBLISHED' AND e.created_at >= NOW() - INTERVAL ? DAY "
                + "ORDER BY likes DESC, e.created_at DESC, e.id DESC LIMIT ?", viewerId, days, limit);
    }

    /** Файлы озвучек всех раундов пака — удалить с диска вместе с паком: каскад в базе файлы не трогает. */
    public List<String> findFilesByPack(int packId) throws SQLException {
        List<String> files = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT e.audio_url FROM exports e JOIN rounds r ON r.id = e.round_id WHERE r.pack_id = ?")) {
            ps.setInt(1, packId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) files.add(rs.getString(1));
            }
        }
        return files;
    }

    // ===== Общее =====

    private boolean update(String sql, Object... params) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            return ps.executeUpdate() > 0;
        }
    }

    private List<Export> findMany(String sql, Object... params) throws SQLException {
        List<Export> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(map(rs));
            }
        }
        return result;
    }

    private static Export map(ResultSet rs) throws SQLException {
        Export e = new Export();
        e.setId(rs.getInt("id"));
        e.setRoomId(rs.getInt("room_id"));
        e.setUserId(rs.getInt("user_id"));
        e.setRoundId(rs.getInt("round_id"));
        int version = rs.getInt("version_of");
        e.setVersionOf(rs.wasNull() ? null : version);
        e.setFileUrl(rs.getString("audio_url"));
        e.setFormat(Export.Format.valueOf(rs.getString("file_format")));
        e.setKind(Export.Kind.valueOf(rs.getString("kind")));
        e.setFileSize(rs.getLong("file_size"));
        e.setDurationMs(rs.getInt("duration_ms"));
        e.setShareKey(rs.getString("share_key"));
        e.setPublicInGallery(rs.getBoolean("is_public"));
        Timestamp created = rs.getTimestamp("created_at");
        e.setCreatedAt(created != null ? created.toLocalDateTime() : null);
        e.setPackId(rs.getInt("pack_id"));
        e.setPackTitle(rs.getString("pack_title"));
        Pack p = new Pack();                       // превью карточки — по тем же правилам, что в каталоге
        p.setSourceType(Pack.SourceType.valueOf(rs.getString("source_type")));
        p.setVideoUrl(rs.getString("video_url"));
        p.setPosterUrl(rs.getString("poster_url"));
        e.setThumbnailUrl(p.getThumbnailUrl());
        e.setOwnerName(rs.getString("owner_name"));
        e.setVersionName(rs.getString("version_name"));
        e.setLikes(rs.getInt("likes"));
        e.setLiked(rs.getBoolean("liked"));
        return e;
    }
}
