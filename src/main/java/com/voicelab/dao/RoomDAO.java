package com.voicelab.dao;

import com.voicelab.models.Media;
import com.voicelab.models.Room;
import com.voicelab.util.DBConnection;
import com.voicelab.util.LobbyCodeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO для таблицы rooms — комнаты (виртуальные студии), с 10-го дня — игровые лобби.
 * Логин владельца подставляется через JOIN с users. Код входа выдаётся при создании (LobbyCodeUtil).
 * Все запросы через PreparedStatement.
 */
public class RoomDAO {

    private static final String SELECT =
            "SELECT r.id, r.title, r.description, r.privacy_type, r.owner_id, r.status, r.created_at, "
                    + "r.join_code, r.game_mode, r.round_seconds, r.max_players, r.pack_id, r.streamer_mode, r.round_count, "
                    + "u.username AS owner_username "
                    + "FROM rooms r JOIN users u ON u.id = r.owner_id ";

    private static final String ORDER = " ORDER BY r.created_at DESC, r.id DESC";

    private final MediaDAO mediaDAO = new MediaDAO();

    // ======================== CREATE ========================

    /** Создаёт комнату без видео. @return ID новой комнаты */
    public int create(Room room) throws SQLException {
        try (Connection con = DBConnection.getConnection()) {
            return insert(con, room);
        }
    }

    /**
     * Создаёт комнату вместе с видео в одной транзакции:
     * если видео не сохранится, комната тоже не появится в базе.
     * @return ID новой комнаты
     */
    public int createWithMedia(Room room, Media media) throws SQLException {
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                int roomId = insert(con, room);
                media.setRoomId(roomId);
                mediaDAO.create(con, media);
                con.commit();
                return roomId;
            } catch (SQLException | RuntimeException e) {
                con.rollback();
                room.setId(0);
                throw e;
            }
        }
    }

    // ======================== READ ========================

    public Optional<Room> findById(int id) throws SQLException {
        List<Room> list = findMany(SELECT + "WHERE r.id = ?", id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /** Лобби по коду входа (код приводится к заглавным буквам). Удалённые комнаты не находятся. */
    public Optional<Room> findByJoinCode(String code) throws SQLException {
        String normalized = LobbyCodeUtil.normalize(code);
        if (!LobbyCodeUtil.isValid(normalized)) {
            return Optional.empty();
        }
        List<Room> list = findMany(SELECT + "WHERE r.join_code = ? AND r.status <> 'DELETED'", normalized);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /** Все комнаты, включая удалённые (для администратора и проверочных страниц). */
    public List<Room> findAll() throws SQLException {
        return findMany(SELECT + ORDER);
    }

    /** Комнаты с указанным статусом, например вкладка «Активные комнаты». */
    public List<Room> findByStatus(Room.Status status) throws SQLException {
        return findMany(SELECT + "WHERE r.status = ?" + ORDER, status.name());
    }

    /** Комнаты, созданные пользователем («Мои комнаты» в сайдбаре). */
    public List<Room> findByOwner(int ownerId) throws SQLException {
        return findMany(SELECT + "WHERE r.owner_id = ? AND r.status <> 'DELETED'" + ORDER, ownerId);
    }

    /**
     * Комнаты, которые пользователь видит на дашборде:
     * все открытые + свои закрытые. Удалённые не показываются.
     */
    public List<Room> findVisibleTo(int userId) throws SQLException {
        return findMany(SELECT + "WHERE r.status <> 'DELETED' "
                + "AND (r.privacy_type = 'PUBLIC' OR r.owner_id = ?)" + ORDER, userId);
    }

    /**
     * Динамический поиск для дашборда (строка поиска + фильтры-чипсы).
     * Любой параметр может быть null — тогда фильтр не применяется.
     * @param text    часть названия или описания
     * @param privacy фильтр по приватности
     * @param status  фильтр по статусу (если null — показываются все, кроме удалённых)
     */
    public List<Room> search(String text, Room.Privacy privacy, Room.Status status) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT).append("WHERE 1 = 1");
        List<Object> params = new ArrayList<>();

        if (text != null && !text.trim().isEmpty()) {
            sql.append(" AND (r.title LIKE ? OR r.description LIKE ?)");
            String like = "%" + text.trim() + "%";
            params.add(like);
            params.add(like);
        }
        if (privacy != null) {
            sql.append(" AND r.privacy_type = ?");
            params.add(privacy.name());
        }
        if (status != null) {
            sql.append(" AND r.status = ?");
            params.add(status.name());
        } else {
            sql.append(" AND r.status <> 'DELETED'");
        }
        sql.append(ORDER);
        return findMany(sql.toString(), params.toArray());
    }

    public int count() throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM rooms");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    // ======================== UPDATE ========================

    /** Изменяет название, описание, приватность и статус. Владелец не меняется. */
    public boolean update(Room room) throws SQLException {
        String sql = "UPDATE rooms SET title = ?, description = ?, privacy_type = ?, status = ? WHERE id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, room.getTitle());
            ps.setString(2, room.getDescription());
            ps.setString(3, room.getPrivacyType().name());
            ps.setString(4, room.getStatus().name());
            ps.setInt(5, room.getId());
            return ps.executeUpdate() == 1;
        }
    }

    /** Настройки лобби, которые меняет ведущий (день 13): режим, таймер раунда, число раундов, пак, режим стримера. */
    public boolean updateLobby(Room room) throws SQLException {
        String sql = "UPDATE rooms SET game_mode = ?, round_seconds = ?, round_count = ?, pack_id = ?, streamer_mode = ? WHERE id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, room.getGameMode().name());
            ps.setInt(2, room.getRoundSeconds());
            ps.setInt(3, room.getRoundCount());
            ps.setObject(4, room.getPackId());
            ps.setBoolean(5, room.isStreamerMode());
            ps.setInt(6, room.getId());
            return ps.executeUpdate() == 1;
        }
    }

    /** Смена статуса: завершить озвучку, восстановить комнату и т.п. */
    public boolean updateStatus(int roomId, Room.Status status) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE rooms SET status = ? WHERE id = ?")) {
            ps.setString(1, status.name());
            ps.setInt(2, roomId);
            return ps.executeUpdate() == 1;
        }
    }

    // ======================== DELETE ========================

    /**
     * Обычное удаление: комната получает статус DELETED и пропадает из списков,
     * но остаётся в базе (бэкап, по ТЗ). Восстановить — updateStatus(id, ACTIVE).
     */
    public boolean softDelete(int roomId) throws SQLException {
        return updateStatus(roomId, Room.Status.DELETED);
    }

    /**
     * Окончательное удаление (принудительное удаление администратором).
     * Видео, роли, события и экспорты комнаты удалятся каскадно.
     */
    public boolean delete(int roomId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM rooms WHERE id = ?")) {
            ps.setInt(1, roomId);
            return ps.executeUpdate() == 1;
        }
    }

    // ======================== Вспомогательные методы ========================

    /** Сколько раз пробовать новый код, если случайный совпал с уже занятым. */
    private static final int CODE_ATTEMPTS = 5;

    private int insert(Connection con, Room room) throws SQLException {
        for (int attempt = 1; ; attempt++) {
            room.setJoinCode(LobbyCodeUtil.generate());
            try {
                return insertWithCode(con, room);
            } catch (SQLIntegrityConstraintViolationException e) {
                // Занятый код (UNIQUE join_code) — берём другой; остальные ошибки пробрасываем
                if (attempt >= CODE_ATTEMPTS || e.getMessage() == null || !e.getMessage().contains("join_code")) {
                    throw e;
                }
            }
        }
    }

    private int insertWithCode(Connection con, Room room) throws SQLException {
        String sql = "INSERT INTO rooms (title, description, privacy_type, owner_id, status, join_code, "
                + "game_mode, round_seconds, max_players, pack_id, streamer_mode, round_count) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, room.getTitle());
            ps.setString(2, room.getDescription());
            ps.setString(3, room.getPrivacyType().name());
            ps.setInt(4, room.getOwnerId());
            ps.setString(5, (room.getStatus() == null ? Room.Status.ACTIVE : room.getStatus()).name());
            ps.setString(6, room.getJoinCode());
            ps.setString(7, room.getGameMode().name());
            ps.setInt(8, room.getRoundSeconds());
            ps.setInt(9, room.getMaxPlayers());
            ps.setObject(10, room.getPackId());
            ps.setBoolean(11, room.isStreamerMode());
            ps.setInt(12, room.getRoundCount());
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    room.setId(keys.getInt(1));
                }
            }
        }
        return room.getId();
    }

    private List<Room> findMany(String sql, Object... params) throws SQLException {
        List<Room> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
        }
        return result;
    }

    /** Преобразует строку результата (rooms + логин владельца) в объект Room. */
    private Room mapRow(ResultSet rs) throws SQLException {
        Timestamp created = rs.getTimestamp("created_at");
        Room room = new Room(
                rs.getInt("id"),
                rs.getString("title"),
                rs.getString("description"),
                Room.Privacy.valueOf(rs.getString("privacy_type")),
                rs.getInt("owner_id"),
                Room.Status.valueOf(rs.getString("status")),
                created != null ? created.toLocalDateTime() : null
        );
        room.setOwnerUsername(rs.getString("owner_username"));
        room.setJoinCode(rs.getString("join_code"));
        room.setGameMode(com.voicelab.models.Round.GameMode.valueOf(rs.getString("game_mode")));
        room.setRoundSeconds(rs.getInt("round_seconds"));
        room.setMaxPlayers(rs.getInt("max_players"));
        room.setPackId((Integer) rs.getObject("pack_id"));
        room.setStreamerMode(rs.getBoolean("streamer_mode"));
        room.setRoundCount(rs.getInt("round_count"));
        return room;
    }
}
