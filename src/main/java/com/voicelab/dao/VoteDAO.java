package com.voicelab.dao;

import com.voicelab.models.Vote;
import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * DAO для голосов (день 10): таблица votes.
 * За себя голосовать нельзя — это проверяется здесь и ещё раз в базе ({@code CHECK voter_id <> target_id}).
 * Голосовать можно только за игрока этого раунда; повторный голос меняет выбор (один голос за раунд).
 * С 17-го дня голосуют и зрители лобби — кто может голосовать, проверяет RoundService; здесь — за кого.
 */
public class VoteDAO extends BaseDAO {

    /**
     * Голос игрока за версию другого игрока.
     * @throws IllegalArgumentException голос за себя или за того, кто не играл в раунде
     */
    public void vote(Vote vote) throws SQLException {
        if (vote.getVoterId() == vote.getTargetId()) {
            throw new IllegalArgumentException("За свою версию голосовать нельзя");
        }
        try (Connection con = DBConnection.getConnection()) {
            // Голоса получают только игроки этого раунда (голосовать может и зритель лобби)
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT COUNT(*) FROM round_players WHERE round_id = ? AND user_id = ?")) {
                ps.setInt(1, vote.getRoundId());
                ps.setInt(2, vote.getTargetId());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    if (rs.getInt(1) != 1) {
                        throw new IllegalArgumentException("Голосовать можно только за игрока этого раунда");
                    }
                }
            }
            String sql = "INSERT INTO votes (round_id, voter_id, target_id) VALUES (?, ?, ?) AS new "
                    + "ON DUPLICATE KEY UPDATE target_id = new.target_id, created_at = CURRENT_TIMESTAMP";
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, vote.getRoundId());
                ps.setInt(2, vote.getVoterId());
                ps.setInt(3, vote.getTargetId());
                ps.executeUpdate();
            }
        }
    }

    /** За кого игрок проголосовал в раунде (0 — ещё не голосовал). */
    public int findTarget(int roundId, int voterId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT target_id FROM votes WHERE round_id = ? AND voter_id = ?")) {
            ps.setInt(1, roundId);
            ps.setInt(2, voterId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** Итоги голосования: ID игрока → число голосов за него, от большего к меньшему. */
    public Map<Integer, Integer> countByTarget(int roundId) throws SQLException {
        Map<Integer, Integer> result = new LinkedHashMap<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT target_id, COUNT(*) AS n FROM votes "
                     + "WHERE round_id = ? GROUP BY target_id ORDER BY n DESC, target_id")) {
            ps.setInt(1, roundId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getInt("target_id"), rs.getInt("n"));
                }
            }
        }
        return result;
    }

    /** Сколько игроков уже проголосовало — голосование заканчивается, когда проголосовали все. */
    public int countVoters(int roundId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM votes WHERE round_id = ?")) {
            ps.setInt(1, roundId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }
}
