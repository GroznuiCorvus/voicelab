package com.voicelab.dao;

import com.voicelab.models.User;
import com.voicelab.util.DBConnection;
import com.voicelab.util.PasswordUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO (Data Access Object) для таблицы users.
 * Все SQL-запросы к учётным записям находятся только здесь.
 * Используются PreparedStatement — это защищает от SQL-инъекций.
 */
public class UserDAO {

    private static final String COLUMNS =
            "id, username, email, password_hash, role_type, voice_tags, created_at, avatar, player_color";

    // ======================== CREATE ========================

    /**
     * Регистрирует пользователя: хеширует пароль и сохраняет запись.
     * @return ID новой записи
     */
    public int create(User user, String rawPassword) throws SQLException {
        user.setPasswordHash(PasswordUtil.hash(rawPassword));
        return createHashed(user);
    }

    /**
     * Сохраняет пользователя, у которого пароль уже захеширован
     * (регистрация после подтверждения email: хэш хранился в PendingRegistration).
     * @return ID новой записи
     */
    public int createHashed(User user) throws SQLException {
        String sql = "INSERT INTO users (username, email, password_hash, role_type, voice_tags, avatar, player_color) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getPasswordHash());
            ps.setString(4, user.getRoleType().name());
            ps.setString(5, user.getVoiceTags());
            ps.setString(6, user.getAvatar());
            ps.setString(7, user.getPlayerColor());
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    user.setId(keys.getInt(1));
                }
            }
        }
        return user.getId();
    }

    // ======================== READ ========================

    public Optional<User> findById(int id) throws SQLException {
        return findOne("SELECT " + COLUMNS + " FROM users WHERE id = ?", id);
    }

    public Optional<User> findByUsername(String username) throws SQLException {
        return findOne("SELECT " + COLUMNS + " FROM users WHERE username = ?", username);
    }

    public Optional<User> findByEmail(String email) throws SQLException {
        return findOne("SELECT " + COLUMNS + " FROM users WHERE email = ?", email);
    }

    /** Все пользователи (для админ-панели), новые сверху. */
    public List<User> findAll() throws SQLException {
        return findMany("SELECT " + COLUMNS + " FROM users ORDER BY created_at DESC, id DESC");
    }

    /** Пользователи с определённой ролью, например все администраторы. */
    public List<User> findByRole(User.Role role) throws SQLException {
        return findMany("SELECT " + COLUMNS + " FROM users WHERE role_type = ? ORDER BY username",
                role.name());
    }

    /** Поиск актёров по голосовому тегу (например «баритон») — для подбора на роль. */
    public List<User> searchByVoiceTag(String tag) throws SQLException {
        return findMany("SELECT " + COLUMNS + " FROM users WHERE voice_tags LIKE ? ORDER BY username",
                "%" + tag + "%");
    }

    public boolean existsByUsername(String username) throws SQLException {
        return findByUsername(username).isPresent();
    }

    public boolean existsByEmail(String email) throws SQLException {
        return findByEmail(email).isPresent();
    }

    public int count() throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM users");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    // ======================== AUTHENTICATION ========================

    /**
     * Вход в систему: логином можно указать username или email.
     * @return пользователь, если логин и пароль верны; пустой Optional — если нет
     */
    public Optional<User> authenticate(String login, String rawPassword) throws SQLException {
        if (login == null || login.trim().isEmpty() || rawPassword == null) {
            return Optional.empty();
        }
        String value = login.trim();
        Optional<User> user = value.contains("@") ? findByEmail(value) : findByUsername(value);
        if (user.isPresent() && PasswordUtil.verify(rawPassword, user.get().getPasswordHash())) {
            return user;
        }
        return Optional.empty();
    }

    // ======================== UPDATE ========================

    /** Изменяет профиль: логин, email, роль и голосовые теги (пароль меняется отдельно). */
    public boolean update(User user) throws SQLException {
        String sql = "UPDATE users SET username = ?, email = ?, role_type = ?, voice_tags = ? WHERE id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getRoleType().name());
            ps.setString(4, user.getVoiceTags());
            ps.setInt(5, user.getId());
            return ps.executeUpdate() == 1;
        }
    }

    /** Профиль игрока (день 8): аватар, цвет и голосовые теги. */
    public boolean updateProfile(int userId, String avatar, String playerColor, String voiceTags) throws SQLException {
        String sql = "UPDATE users SET avatar = ?, player_color = ?, voice_tags = ? WHERE id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, avatar);
            ps.setString(2, playerColor);
            ps.setString(3, voiceTags);
            ps.setInt(4, userId);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean updatePassword(int userId, String newRawPassword) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE users SET password_hash = ? WHERE id = ?")) {
            ps.setString(1, PasswordUtil.hash(newRawPassword));
            ps.setInt(2, userId);
            return ps.executeUpdate() == 1;
        }
    }

    /** Смена роли — используется администратором. */
    public boolean updateRole(int userId, User.Role role) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE users SET role_type = ? WHERE id = ?")) {
            ps.setString(1, role.name());
            ps.setInt(2, userId);
            return ps.executeUpdate() == 1;
        }
    }

    // ======================== DELETE ========================

    /** Удаляет пользователя. Его комнаты удалятся каскадно (ON DELETE CASCADE в БД). */
    public boolean delete(int id) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM users WHERE id = ?")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    // ======================== Вспомогательные методы ========================

    private Optional<User> findOne(String sql, Object param) throws SQLException {
        List<User> list = findMany(sql, param);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    private List<User> findMany(String sql, Object... params) throws SQLException {
        List<User> result = new ArrayList<>();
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

    /** Преобразует строку таблицы users в объект User. */
    private User mapRow(ResultSet rs) throws SQLException {
        Timestamp created = rs.getTimestamp("created_at");
        User user = new User(
                rs.getInt("id"),
                rs.getString("username"),
                rs.getString("email"),
                rs.getString("password_hash"),
                User.Role.valueOf(rs.getString("role_type")),
                rs.getString("voice_tags"),
                created != null ? created.toLocalDateTime() : null
        );
        user.setAvatar(rs.getString("avatar"));
        user.setPlayerColor(rs.getString("player_color"));
        return user;
    }
}
