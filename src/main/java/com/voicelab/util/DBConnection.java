package com.voicelab.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Подключение к базе данных MySQL voicelab_db.
 * Все DAO-классы получают соединение только через этот класс,
 * поэтому адрес, логин и пароль меняются в одном месте.
 */
public final class DBConnection {

    // MySQL Server 8 (MySQL Workbench). Отдельный пользователь voicelab создаётся
    // в конце database/setup.sql — так в коде не хранится пароль от root.
    // allowPublicKeyRetrieval нужен для входа в MySQL 8 без SSL.
    private static final String URL = System.getProperty("voicelab.db.url",
            "jdbc:mysql://localhost:3306/voicelab_db"
                    + "?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Europe/Minsk"
                    + "&useSSL=false&allowPublicKeyRetrieval=true");
    private static final String USER = System.getProperty("voicelab.db.user", "voicelab");
    private static final String PASSWORD = System.getProperty("voicelab.db.password", "voicelab123");

    static {
        try {
            // Внутри Tomcat драйвер нужно загрузить явно, иначе DriverManager его не найдёт
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(
                    "Драйвер MySQL не найден. Проверь зависимость mysql-connector-j в pom.xml", e);
        }
    }

    private DBConnection() {
    }

    /** Открывает новое соединение. Закрывать его нужно через try-with-resources. */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
}
