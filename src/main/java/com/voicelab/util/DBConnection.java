package com.voicelab.util;

import com.mysql.cj.jdbc.MysqlDataSource;
import org.apache.tomcat.jdbc.pool.DataSource;
import org.apache.tomcat.jdbc.pool.PoolProperties;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Подключение к базе данных MySQL voicelab_db.
 * Все DAO-классы получают соединение только через этот класс,
 * поэтому адрес, логин и пароль меняются в одном месте.
 * <p>
 * Соединения берутся из пула (tomcat-jdbc из lib Tomcat): открыть новое соединение с MySQL — это рукопожатие,
 * вход и пять служебных запросов драйвера, а страница итогов раунда раньше открывала их 27 подряд.
 * Закрытие соединения в try-with-resources возвращает его в пул.
 */
public final class DBConnection {

    // MySQL Server 8 (MySQL Workbench). Отдельный пользователь voicelab создаётся
    // в конце database/setup.sql — так в коде не хранится пароль от root.
    // allowPublicKeyRetrieval нужен для входа в MySQL 8 без SSL.
    // cacheServerConfiguration и useLocalSessionState — драйвер не спрашивает настройки сервера заново.
    private static final String URL = System.getProperty("voicelab.db.url",
            "jdbc:mysql://localhost:3306/voicelab_db"
                    + "?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Europe/Minsk"
                    + "&useSSL=false&allowPublicKeyRetrieval=true"
                    + "&cacheServerConfiguration=true&useLocalSessionState=true");
    private static final String USER = System.getProperty("voicelab.db.user", "voicelab");
    private static final String PASSWORD = System.getProperty("voicelab.db.password", "voicelab123");

    /** Столько соединений одновременно; потоков Tomcat по умолчанию 200, но запросы к базе короткие. */
    private static final int MAX_ACTIVE = 30;

    private static volatile DataSource pool;

    private DBConnection() {
    }

    /** Берёт соединение из пула. Закрывать его нужно через try-with-resources — так оно вернётся в пул. */
    public static Connection getConnection() throws SQLException {
        DataSource p = pool;
        if (p == null) {
            synchronized (DBConnection.class) {
                if (pool == null) pool = create();
                p = pool;
            }
        }
        return p.getConnection();
    }

    private static DataSource create() {
        // Источник соединений драйвера MySQL создаётся здесь, в коде приложения: драйвер лежит в WEB-INF/lib,
        // и пул из lib Tomcat сам бы его не нашёл
        MysqlDataSource mysql = new MysqlDataSource();
        mysql.setURL(URL);
        mysql.setUser(USER);
        mysql.setPassword(PASSWORD);

        PoolProperties p = new PoolProperties();
        p.setDataSource(mysql);
        p.setMaxActive(MAX_ACTIVE);
        p.setMaxIdle(10);
        p.setMinIdle(2);
        p.setInitialSize(2);
        p.setMaxWait(10_000);                       // все заняты дольше 10 с — ошибка, а не вечное ожидание
        // MySQL сам закрывает соединения, простоявшие 8 часов: перед выдачей соединение проверяется (не чаще раза в 30 с)
        p.setTestOnBorrow(true);
        p.setValidationQuery("SELECT 1");
        p.setValidationInterval(30_000);
        p.setTimeBetweenEvictionRunsMillis(60_000);
        p.setMinEvictableIdleTimeMillis(5 * 60_000);
        // Транзакции (PackDAO, RoomDAO) выключают автофиксацию: в пул соединение возвращается с откатом и автофиксацией
        p.setDefaultAutoCommit(true);
        p.setRollbackOnReturn(true);
        p.setJdbcInterceptors("ConnectionState;StatementFinalizer");
        return new DataSource(p);
    }

    /** Закрывает пул при остановке приложения — иначе Tomcat предупреждает об «утёкших» соединениях и потоке. */
    @WebListener
    public static class Lifecycle implements ServletContextListener {
        @Override
        public void contextDestroyed(ServletContextEvent e) {
            synchronized (DBConnection.class) {
                if (pool != null) pool.close(true);
                pool = null;
            }
        }
    }
}
