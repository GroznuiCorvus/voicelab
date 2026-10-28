package com.voicelab.dao;

import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Общая основа DAO (день 23): выполнение запросов и перебор результатов. Раньше каждый DAO повторял один и тот же
 * код — открыть соединение, подставить параметры, пройти по строкам; теперь DAO описывает только SQL
 * и преобразование строки в объект ({@link RowMapper}). Параметры всегда подставляются через PreparedStatement.
 */
public abstract class BaseDAO {

    /**
     * Преобразование текущей строки результата в объект.
     * @param <T> модель
     */
    @FunctionalInterface
    protected interface RowMapper<T> {
        /**
         * @param rs результат, курсор на нужной строке
         * @return объект модели
         * @throws SQLException ошибка чтения столбца
         */
        T map(ResultSet rs) throws SQLException;
    }

    /**
     * Все строки запроса.
     * @param <T> модель
     * @param sql запрос с параметрами «?»
     * @param mapper строка → объект
     * @param params значения параметров по порядку
     * @return объекты в порядке строк
     * @throws SQLException ошибка базы данных
     */
    protected <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        List<T> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = prepare(con, sql, params);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) result.add(mapper.map(rs));
        }
        return result;
    }

    /**
     * Первая строка запроса.
     * @param <T> модель
     * @param sql запрос с параметрами «?»
     * @param mapper строка → объект
     * @param params значения параметров по порядку
     * @return объект или пустой Optional, если строк нет
     * @throws SQLException ошибка базы данных
     */
    protected <T> Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        List<T> list = query(sql, mapper, params);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /**
     * INSERT, UPDATE или DELETE.
     * @param sql запрос с параметрами «?»
     * @param params значения параметров по порядку
     * @return сколько строк изменено
     * @throws SQLException ошибка базы данных
     */
    protected int update(String sql, Object... params) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = prepare(con, sql, params)) {
            return ps.executeUpdate();
        }
    }

    /**
     * Одно число — например, SELECT COUNT(*).
     * @param sql запрос с параметрами «?»
     * @param params значения параметров по порядку
     * @return значение первого столбца первой строки (0, если строк нет)
     * @throws SQLException ошибка базы данных
     */
    protected int count(String sql, Object... params) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = prepare(con, sql, params);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /**
     * Экранирует % и _ для LIKE: «100%» ищет именно «100%», а не всё подряд.
     * @param text текст поиска
     * @return текст, в котором символы шаблона LIKE стали обычными
     */
    protected static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static PreparedStatement prepare(Connection con, String sql, Object... params) throws SQLException {
        PreparedStatement ps = con.prepareStatement(sql);
        try {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
        } catch (SQLException e) {
            ps.close();
            throw e;
        }
        return ps;
    }
}
