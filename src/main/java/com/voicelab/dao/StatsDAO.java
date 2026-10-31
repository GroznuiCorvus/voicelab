package com.voicelab.dao;

import com.voicelab.models.PlayerStats;
import com.voicelab.models.WeeklyLeader;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Статистика игроков: профиль (раунды, победы, очки, голоса, лайки — для значков) и лидеры недели на главной.
 * Всё считается по уже существующим таблицам; учитываются только раунды с итогами.
 */
public class StatsDAO extends BaseDAO {

    /** Раунд с подведёнными итогами. */
    private static final String DONE = "r.phase IN ('RESULTS', 'FINISHED')";

    /**
     * Победы: для каждого параллельного раунда — голоса за каждого автора и максимум в раунде (оконная функция MySQL 8);
     * победа у тех, у кого голосов столько же, сколько у лидера.
     */
    private static final String WINS = "SELECT COUNT(*) FROM (SELECT v.target_id, COUNT(*) AS c, "
            + "MAX(COUNT(*)) OVER (PARTITION BY v.round_id) AS mx FROM votes v JOIN rounds r ON r.id = v.round_id "
            + "WHERE " + DONE + " AND r.game_mode = 'PARALLEL' GROUP BY v.round_id, v.target_id) w "
            + "WHERE w.target_id = ? AND w.c = w.mx";

    /** Статистика одного игрока одним запросом. */
    public PlayerStats stats(int userId) throws SQLException {
        String sql = "SELECT "
                + "(SELECT COUNT(*) FROM round_players rp JOIN rounds r ON r.id = rp.round_id WHERE rp.user_id = ? AND " + DONE + ") AS rounds, "
                + "(" + WINS + ") AS wins, "
                + "(SELECT COALESCE(SUM(rp.score), 0) FROM round_players rp JOIN rounds r ON r.id = rp.round_id WHERE rp.user_id = ? AND " + DONE + ") AS points, "
                + "(SELECT COUNT(*) FROM takes WHERE user_id = ?) AS takes, "
                + "(SELECT COUNT(*) FROM votes v JOIN rounds r ON r.id = v.round_id WHERE v.target_id = ? AND " + DONE + ") AS votes, "
                + "(SELECT COUNT(*) FROM pack_likes l JOIN packs p ON p.id = l.pack_id WHERE p.author_id = ? AND l.user_id <> ?) "
                + " + (SELECT COUNT(*) FROM export_likes l JOIN exports e ON e.id = l.export_id WHERE e.user_id = ? AND l.user_id <> ?) AS likes, "
                + "(SELECT COUNT(*) FROM packs WHERE author_id = ? AND status = 'PUBLISHED') AS packs, "
                + "(SELECT COUNT(*) FROM round_players rp JOIN rounds r ON r.id = rp.round_id WHERE rp.user_id = ? AND " + DONE
                + " AND r.game_mode = 'CHARACTER') AS role_rounds, "
                + "(SELECT COUNT(DISTINCT effect) FROM takes WHERE user_id = ? AND effect <> 'NONE') AS effects";
        return queryOne(sql, rs -> new PlayerStats(rs.getInt("rounds"), rs.getInt("wins"), rs.getInt("points"), rs.getInt("takes"),
                        rs.getInt("votes"), rs.getInt("likes"), rs.getInt("packs"), rs.getInt("role_rounds"), rs.getInt("effects")),
                userId, userId, userId, userId, userId, userId, userId, userId, userId, userId, userId, userId)
                .orElseThrow(() -> new SQLException("Статистика не посчитана"));
    }

    /**
     * Лидеры недели: больше всего очков в раундах, начатых за последние days дней; при равенстве — больше раундов.
     * Заблокированные игроки и игроки без очков в список не попадают.
     * @param days  за сколько дней
     * @param limit сколько игроков
     */
    public List<WeeklyLeader> weeklyLeaders(int days, int limit) throws SQLException {
        String sql = "SELECT u.id, u.username, u.avatar, u.player_color, SUM(rp.score) AS points, COUNT(*) AS rounds "
                + "FROM round_players rp JOIN rounds r ON r.id = rp.round_id JOIN users u ON u.id = rp.user_id "
                + "WHERE " + DONE + " AND r.created_at >= NOW() - INTERVAL ? DAY "
                + "AND (u.blocked_until IS NULL OR u.blocked_until < NOW()) "
                + "GROUP BY u.id, u.username, u.avatar, u.player_color HAVING points > 0 "
                + "ORDER BY points DESC, rounds DESC, u.id LIMIT ?";
        return query(sql, rs -> new WeeklyLeader(rs.getInt("id"), rs.getString("username"), rs.getString("avatar"),
                rs.getString("player_color"), rs.getInt("points"), rs.getInt("rounds")), days, limit);
    }

    /** Игрок недели — первый из лидеров; пусто, если за неделю никто не набрал очков. */
    public Optional<WeeklyLeader> playerOfWeek(int days) throws SQLException {
        List<WeeklyLeader> top = weeklyLeaders(days, 1);
        return top.isEmpty() ? Optional.empty() : Optional.of(top.get(0));
    }
}
