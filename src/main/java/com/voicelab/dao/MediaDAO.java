package com.voicelab.dao;

import com.voicelab.models.Media;
import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * DAO для таблицы media_content — видео комнаты (YouTube-ссылка или загруженный файл).
 * Все запросы через PreparedStatement.
 */
public class MediaDAO extends BaseDAO {

    private static final String COLUMNS = "id, room_id, source_type, media_url, duration";

    // ======================== CREATE ========================

    /** Добавляет видео в комнату media.getRoomId(). @return ID новой записи */
    public int create(Media media) throws SQLException {
        try (Connection con = DBConnection.getConnection()) {
            return create(con, media);
        }
    }

    /**
     * То же, но на уже открытом соединении — чтобы RoomDAO мог создать
     * комнату и её видео в одной транзакции.
     */
    int create(Connection con, Media media) throws SQLException {
        String sql = "INSERT INTO media_content (room_id, source_type, media_url, duration) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, media.getRoomId());
            ps.setString(2, media.getSourceType().name());
            ps.setString(3, media.getMediaUrl());
            setDuration(ps, 4, media.getDuration());
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    media.setId(keys.getInt(1));
                }
            }
        }
        return media.getId();
    }

    // ======================== READ ========================

    /** Видео по ID. */
    public Optional<Media> findById(int id) throws SQLException {
        List<Media> list = findMany("SELECT " + COLUMNS + " FROM media_content WHERE id = ?", id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /** Все видео комнаты (обычно одно). */
    public List<Media> findByRoom(int roomId) throws SQLException {
        return findMany("SELECT " + COLUMNS + " FROM media_content WHERE room_id = ? ORDER BY id", roomId);
    }

    /** Основное видео комнаты — первое добавленное. Его показывает плеер в студии. */
    public Optional<Media> findMainByRoom(int roomId) throws SQLException {
        List<Media> list = findByRoom(roomId);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /**
     * Основные видео сразу нескольких комнат — для списка комнат одним запросом, а не запросом на каждую комнату.
     * @param roomIds ID комнат
     * @return ID комнаты → её первое видео (комнат без видео в карте нет)
     */
    public Map<Integer, Media> findMainByRooms(Collection<Integer> roomIds) throws SQLException {
        Map<Integer, Media> result = new HashMap<>();
        if (roomIds.isEmpty()) return result;
        String marks = String.join(",", Collections.nCopies(roomIds.size(), "?"));
        for (Media m : findMany("SELECT " + COLUMNS + " FROM media_content WHERE room_id IN (" + marks + ") ORDER BY id", roomIds.toArray())) {
            result.putIfAbsent(m.getRoomId(), m);
        }
        return result;
    }

    // ======================== UPDATE ========================

    /** Изменяет источник, ссылку и длительность видео. */
    public boolean update(Media media) throws SQLException {
        String sql = "UPDATE media_content SET source_type = ?, media_url = ?, duration = ? WHERE id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, media.getSourceType().name());
            ps.setString(2, media.getMediaUrl());
            setDuration(ps, 3, media.getDuration());
            ps.setInt(4, media.getId());
            return ps.executeUpdate() == 1;
        }
    }

    // ======================== DELETE ========================

    /** Удаляет видео. Назначенные на него роли удалятся каскадно. */
    public boolean delete(int id) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM media_content WHERE id = ?")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    // ======================== Вспомогательные методы ========================

    private List<Media> findMany(String sql, Object... params) throws SQLException {
        return query(sql, this::mapRow, params);
    }

    /** Длительность может быть неизвестна — тогда в БД пишется NULL. */
    private static void setDuration(PreparedStatement ps, int index, Integer duration) throws SQLException {
        if (duration == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, duration);
        }
    }

    private Media mapRow(ResultSet rs) throws SQLException {
        int duration = rs.getInt("duration");
        return new Media(
                rs.getInt("id"),
                rs.getInt("room_id"),
                Media.SourceType.valueOf(rs.getString("source_type")),
                rs.getString("media_url"),
                rs.wasNull() ? null : duration
        );
    }
}
