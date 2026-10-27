package com.voicelab.service;

import com.voicelab.dao.NotificationDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.models.Notification;

import java.sql.SQLException;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import javax.websocket.Session;

/**
 * Уведомления игрокам (день 20). Одна копия на приложение.
 * Уведомление сохраняется в таблице notifications и сразу уходит во все открытые вкладки получателя
 * по WebSocket /ws/notifications (NotificationWebSocket): {"type":"notification","item":{…},"unread":3}.
 * Кого не было на сайте, увидит уведомление под колокольчиком при следующем входе.
 */
public final class NotificationService {

    private static final Logger LOG = Logger.getLogger(NotificationService.class.getName());
    private static final NotificationService INSTANCE = new NotificationService();
    private static final long INVITE_INTERVAL_MS = 30_000;     // одного и того же игрока — не чаще раза в 30 с

    private final NotificationDAO dao = new NotificationDAO();
    private final Map<Integer, Set<Session>> sockets = new ConcurrentHashMap<>();
    private final Map<String, Long> lastInvite = new ConcurrentHashMap<>();

    private NotificationService() {
    }

    /** Единственный экземпляр на приложение. */
    public static NotificationService get() {
        return INSTANCE;
    }

    // ======================== Отправка ========================

    /** Сохранить и сразу доставить. @return сохранённое уведомление */
    public Notification send(int userId, Notification.Type type, String text, String link) throws SQLException {
        Notification n = dao.create(new Notification(userId, type, text, link));
        push(userId, "{\"type\":\"notification\",\"item\":" + n.toJson() + ",\"unread\":" + dao.unread(userId) + "}");
        return n;
    }

    /** То же, но ошибка базы не мешает основному действию (лайк, модерация) — она только пишется в журнал. */
    public void sendQuietly(int userId, Notification.Type type, String text, String link) {
        try {
            send(userId, type, text, link);
        } catch (SQLException e) {
            LOG.warning("[VoiceLab] Уведомление не сохранено: " + e);
        }
    }

    /**
     * Приглашение в лобби: одного и того же игрока из одного лобби — не чаще раза в 30 с.
     * @return false — слишком часто
     */
    public boolean invite(int fromId, String fromName, int toId, String code, String title) throws SQLException {
        String key = fromId + ":" + toId + ":" + code;
        long now = System.currentTimeMillis();
        Long last = lastInvite.get(key);
        if (last != null && now - last < INVITE_INTERVAL_MS) return false;
        lastInvite.put(key, now);
        send(toId, Notification.Type.INVITE, fromName + " зовёт вас в лобби " + title, "/lobby/" + code);
        return true;
    }

    // ======================== Подключения ========================

    /** Вкладка пользователя подключилась — доставлять ей уведомления. */
    public void register(int userId, Session s) {
        sockets.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(s);
    }

    /** Вкладка закрылась. */
    public void unregister(int userId, Session s) {
        Set<Session> set = sockets.get(userId);
        if (set != null) set.remove(s);
    }

    /** Закрыть все вкладки пользователя (заблокирован администратором): страница уйдёт на вход. */
    public void disconnect(int userId, String reason) {
        Set<Session> set = sockets.remove(userId);
        if (set == null) return;
        for (Session s : set) {
            LobbyManager.send(s, "{\"type\":\"blocked\",\"reason\":" + com.voicelab.util.JsonUtil.quote(reason) + "}");
            LobbyManager.close(s, 4403, "Аккаунт заблокирован");
        }
    }

    /** Сколько вкладок пользователя на связи (для проверок). */
    public int connections(int userId) {
        return sockets.getOrDefault(userId, Collections.emptySet()).size();
    }

    private void push(int userId, String json) {
        for (Session s : sockets.getOrDefault(userId, Collections.emptySet())) LobbyManager.send(s, json);
    }
}
