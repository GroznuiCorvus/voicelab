package com.voicelab.dao;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * DAO сохранённых озвучек (день 18): таблица saved_dubs.
 * Общая озвучка раунда «По ролям» попадает во вкладку «Мои озвучки» того, кто нажал «Сохранить в мои озвучки».
 * Кто и когда может сохранить (участник раунда, после записи), проверяет DubController.
 */
public class DubDAO extends BaseDAO {

    /**
     * @param userId кто сохраняет
     * @param roundId раунд «По ролям»
     * @return true — сохранено сейчас, false — уже была сохранена
     * @throws SQLException ошибка базы данных
     */
    public boolean save(int userId, int roundId) throws SQLException {
        return update("INSERT IGNORE INTO saved_dubs (user_id, round_id) VALUES (?, ?)", userId, roundId) == 1;
    }

    /**
     * @param userId чья озвучка
     * @param roundId раунд
     * @return true — была сохранена и убрана
     * @throws SQLException ошибка базы данных
     */
    public boolean remove(int userId, int roundId) throws SQLException {
        return update("DELETE FROM saved_dubs WHERE user_id = ? AND round_id = ?", userId, roundId) == 1;
    }

    /**
     * @param userId игрок
     * @param roundId раунд
     * @return сохранена ли озвучка у игрока
     * @throws SQLException ошибка базы данных
     */
    public boolean isSaved(int userId, int roundId) throws SQLException {
        return count("SELECT COUNT(*) FROM saved_dubs WHERE user_id = ? AND round_id = ?", userId, roundId) > 0;
    }

    /**
     * Озвучки пользователя, последние сверху.
     * @param userId игрок
     * @return ID раунда → ID пака
     * @throws SQLException ошибка базы данных
     */
    public Map<Integer, Integer> savedRounds(int userId) throws SQLException {
        Map<Integer, Integer> result = new LinkedHashMap<>();
        for (int[] row : query("SELECT d.round_id, r.pack_id FROM saved_dubs d JOIN rounds r ON r.id = d.round_id "
                + "WHERE d.user_id = ? ORDER BY d.saved_at DESC, d.round_id DESC", rs -> new int[]{rs.getInt(1), rs.getInt(2)}, userId)) {
            result.put(row[0], row[1]);
        }
        return result;
    }
}
