package com.voicelab.dao;

import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * DAO сохранённых озвучек (день 18): таблица saved_dubs.
 * Общая озвучка раунда «По ролям» попадает во вкладку «Мои озвучки» того, кто нажал «Сохранить в мои озвучки».
 * Кто и когда может сохранить (участник раунда, после записи), проверяет DubController.
 */
public class DubDAO {

    /** @return true — сохранено сейчас, false — уже была сохранена */
    public boolean save(int userId, int roundId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("INSERT IGNORE INTO saved_dubs (user_id, round_id) VALUES (?, ?)")) {
            ps.setInt(1, userId);
            ps.setInt(2, roundId);
            return ps.executeUpdate() == 1;
        }
    }

    /** @return true — была сохранена и убрана */
    public boolean remove(int userId, int roundId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM saved_dubs WHERE user_id = ? AND round_id = ?")) {
            ps.setInt(1, userId);
            ps.setInt(2, roundId);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean isSaved(int userId, int roundId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT 1 FROM saved_dubs WHERE user_id = ? AND round_id = ?")) {
            ps.setInt(1, userId);
            ps.setInt(2, roundId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Озвучки пользователя, последние сверху: ID раунда → ID пака. */
    public Map<Integer, Integer> savedRounds(int userId) throws SQLException {
        Map<Integer, Integer> result = new LinkedHashMap<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT d.round_id, r.pack_id FROM saved_dubs d "
                     + "JOIN rounds r ON r.id = d.round_id WHERE d.user_id = ? ORDER BY d.saved_at DESC, d.round_id DESC")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.put(rs.getInt("round_id"), rs.getInt("pack_id"));
            }
        }
        return result;
    }
}
