package com.voicelab.dao;

import com.voicelab.models.Round;
import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * DAO для раундов (день 10): таблицы rounds и round_players.
 * Сам ход раунда будет на 15-й день, здесь — хранение. Таймера нет: запись заканчивается,
 * когда все игроки озвучили свои реплики.
 */
public class RoundDAO {

    private static final String SELECT =
            "SELECT id, room_id, pack_id, game_mode, phase, phase_ends_at, created_at FROM rounds ";

    // ======================== CREATE ========================

    /** Начинает раунд в лобби: фаза «запись». @return ID раунда */
    public int create(Round round) throws SQLException {
        String sql = "INSERT INTO rounds (room_id, pack_id, game_mode, phase, phase_ends_at) VALUES (?, ?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, round.getRoomId());
            ps.setInt(2, round.getPackId());
            ps.setString(3, round.getGameMode().name());
            ps.setString(4, round.getPhase().name());
            ps.setTimestamp(5, round.getPhaseEndsAt() == null ? null : Timestamp.valueOf(round.getPhaseEndsAt()));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    round.setId(keys.getInt(1));
                }
            }
        }
        return round.getId();
    }

    /**
     * Добавляет игрока в раунд. В режиме «По ролям» — с персонажем, в параллельном characterId = null.
     * Повторное добавление того же игрока меняет только персонажа.
     */
    public void addPlayer(int roundId, int userId, Integer characterId) throws SQLException {
        String sql = "INSERT INTO round_players (round_id, user_id, character_id) VALUES (?, ?, ?) AS new "
                + "ON DUPLICATE KEY UPDATE character_id = new.character_id";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, roundId);
            ps.setInt(2, userId);
            ps.setObject(3, characterId);
            ps.executeUpdate();
        }
    }

    // ======================== READ ========================

    public Optional<Round> findById(int id) throws SQLException {
        List<Round> list = findMany(SELECT + "WHERE id = ?", id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /** Раунды лобби, последний — первым. */
    public List<Round> findByRoom(int roomId) throws SQLException {
        return findMany(SELECT + "WHERE room_id = ? ORDER BY created_at DESC, id DESC", roomId);
    }

    /** Игроки раунда: ID игрока → ID персонажа (null в параллельном режиме), в порядке входа. */
    public Map<Integer, Integer> findPlayers(int roundId) throws SQLException {
        Map<Integer, Integer> players = new LinkedHashMap<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT user_id, character_id FROM round_players WHERE round_id = ? ORDER BY user_id")) {
            ps.setInt(1, roundId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    players.put(rs.getInt("user_id"), (Integer) rs.getObject("character_id"));
                }
            }
        }
        return players;
    }

    /**
     * Таблица лидеров лобби (день 17): сумма очков каждого игрока за раунды этой комнаты, дошедшие до итогов.
     * @return ID игрока → [очки, раундов сыграно], от лидера
     */
    public Map<Integer, int[]> leaderboard(int roomId) throws SQLException {
        Map<Integer, int[]> result = new LinkedHashMap<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT rp.user_id, SUM(rp.score) AS total, COUNT(*) AS rounds FROM round_players rp "
                             + "JOIN rounds r ON r.id = rp.round_id WHERE r.room_id = ? AND r.phase IN ('RESULTS', 'FINISHED') "
                             + "GROUP BY rp.user_id ORDER BY total DESC, rp.user_id")) {
            ps.setInt(1, roomId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.put(rs.getInt("user_id"), new int[]{rs.getInt("total"), rs.getInt("rounds")});
            }
        }
        return result;
    }

    /** Очки игрока за раунд (итоги). */
    public Map<Integer, Integer> scores(int roundId) throws SQLException {
        Map<Integer, Integer> result = new LinkedHashMap<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT user_id, score FROM round_players WHERE round_id = ?")) {
            ps.setInt(1, roundId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.put(rs.getInt(1), rs.getInt(2));
            }
        }
        return result;
    }

    // ======================== UPDATE ========================

    /** Переход к следующей фазе; endsAt — необязательное время окончания фазы (null — фаза идёт, пока все не закончат). */
    public boolean setPhase(int roundId, Round.Phase phase, LocalDateTime endsAt) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE rounds SET phase = ?, phase_ends_at = ? WHERE id = ?")) {
            ps.setString(1, phase.name());
            ps.setTimestamp(2, endsAt == null ? null : Timestamp.valueOf(endsAt));
            ps.setInt(3, roundId);
            return ps.executeUpdate() == 1;
        }
    }

    /** Добавляет игроку очки (итоги раунда). */
    public boolean addScore(int roundId, int userId, int points) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "UPDATE round_players SET score = score + ? WHERE round_id = ? AND user_id = ?")) {
            ps.setInt(1, points);
            ps.setInt(2, roundId);
            ps.setInt(3, userId);
            return ps.executeUpdate() == 1;
        }
    }

    // ======================== DELETE ========================

    /** Удаляет раунд: игроки, дубли и голоса удалятся каскадно. */
    public boolean delete(int roundId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM rounds WHERE id = ?")) {
            ps.setInt(1, roundId);
            return ps.executeUpdate() == 1;
        }
    }

    // ======================== Вспомогательные методы ========================

    private List<Round> findMany(String sql, Object... params) throws SQLException {
        List<Round> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Round r = new Round(rs.getInt("room_id"), rs.getInt("pack_id"),
                            Round.GameMode.valueOf(rs.getString("game_mode")));
                    r.setId(rs.getInt("id"));
                    r.setPhase(Round.Phase.valueOf(rs.getString("phase")));
                    Timestamp ends = rs.getTimestamp("phase_ends_at");
                    r.setPhaseEndsAt(ends != null ? ends.toLocalDateTime() : null);
                    Timestamp created = rs.getTimestamp("created_at");
                    r.setCreatedAt(created != null ? created.toLocalDateTime() : null);
                    result.add(r);
                }
            }
        }
        return result;
    }
}
