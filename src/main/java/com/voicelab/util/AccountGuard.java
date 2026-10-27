package com.voicelab.util;

import com.voicelab.dao.UserDAO;
import com.voicelab.models.User;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Блокировки и смена роли действуют сразу, а не со следующего входа (день 20).
 * Пользователь лежит в HttpSession с момента входа; AuthController.currentUser на каждом запросе
 * сверяет его с этим списком: заблокированного выпускает из сессии, новую роль подставляет.
 * Так выходят из всех сессий сразу, даже из сессий, которые Tomcat восстановил после перезапуска.
 * Список блокировок загружается из базы при первом обращении; дальше его ведёт AdminController.
 */
public final class AccountGuard {

    private static final Logger LOG = Logger.getLogger(AccountGuard.class.getName());
    private static final Map<Integer, LocalDateTime> BLOCKED = new ConcurrentHashMap<>();
    private static final Map<Integer, User.Role> ROLES = new ConcurrentHashMap<>();
    private static volatile boolean loaded;

    private AccountGuard() {
    }

    /** Заблокирован ли пользователь сейчас. */
    public static boolean isBlocked(int userId) {
        load();
        LocalDateTime until = BLOCKED.get(userId);
        if (until == null) return false;
        if (until.isAfter(LocalDateTime.now())) return true;
        BLOCKED.remove(userId, until);          // срок прошёл
        return false;
    }

    /** Администратор заблокировал пользователя до момента until. */
    public static void blocked(int userId, LocalDateTime until) {
        load();
        BLOCKED.put(userId, until);
    }

    /** Блокировка снята. */
    public static void unblocked(int userId) {
        load();
        BLOCKED.remove(userId);
    }

    /** Администратор сменил роль — в открытых сессиях она поменяется на следующем запросе. */
    public static void roleChanged(int userId, User.Role role) {
        ROLES.put(userId, role);
    }

    /**
     * Пользователь из сессии с учётом решений администратора.
     * @return null — заблокирован (сессию надо закрыть); иначе тот же объект, роль обновлена
     */
    public static User check(User user) {
        if (user == null) return null;
        if (isBlocked(user.getId())) return null;
        User.Role role = ROLES.get(user.getId());
        if (role != null && role != user.getRoleType()) user.setRoleType(role);
        return user;
    }

    private static void load() {
        if (loaded) return;
        synchronized (AccountGuard.class) {
            if (loaded) return;
            try {
                BLOCKED.putAll(new UserDAO().findBlocked());
                loaded = true;
            } catch (SQLException e) {
                LOG.warning("[VoiceLab] Не удалось загрузить блокировки: " + e);
            }
        }
    }
}
