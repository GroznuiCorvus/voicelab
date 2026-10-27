package com.voicelab.controllers;

import com.voicelab.dao.NotificationDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.models.User;
import com.voicelab.service.NotificationService;

import java.sql.SQLException;
import javax.websocket.CloseReason;
import javax.websocket.EndpointConfig;
import javax.websocket.OnClose;
import javax.websocket.OnError;
import javax.websocket.OnMessage;
import javax.websocket.OnOpen;
import javax.websocket.Session;
import javax.websocket.server.ServerEndpoint;

/**
 * Уведомления в реальном времени (день 20): ws://…/VoiceLab/ws/notifications.
 * Каждая страница вошедшего игрока держит одно такое подключение (notifications.js). При подключении сервер
 * присылает число непрочитанных {"type":"unread","unread":2}, дальше — новые уведомления по мере появления.
 * Пользователь берётся из HttpSession тем же способом, что в лобби (LobbyWebSocket.SessionConfigurator);
 * без входа или заблокированный — закрытие с кодом 4401.
 */
@ServerEndpoint(value = "/ws/notifications", configurator = LobbyWebSocket.SessionConfigurator.class)
public class NotificationWebSocket {

    private User user;

    /** Подключение вкладки: регистрация для доставки и число непрочитанных. */
    @OnOpen
    public void open(Session session, EndpointConfig config) {
        user = (User) config.getUserProperties().remove("handshakeUser");
        if (user == null) {
            LobbyManager.close(session, 4401, "Нужен вход");
            return;
        }
        NotificationService.get().register(user.getId(), session);
        try {
            LobbyManager.send(session, "{\"type\":\"unread\",\"unread\":" + new NotificationDAO().unread(user.getId()) + "}");
        } catch (SQLException e) {
            LobbyManager.close(session, 1011, "Ошибка базы данных");
        }
    }

    /** Страница сообщений не присылает — подключение только для доставки. */
    @OnMessage
    public void message(Session session, String text) {
        // ничего
    }

    /** Вкладка закрылась — больше не доставляем ей уведомления. */
    @OnClose
    public void close(Session session, CloseReason reason) {
        if (user != null) NotificationService.get().unregister(user.getId(), session);
    }

    /** Ошибка соединения — как закрытие вкладки. */
    @OnError
    public void error(Session session, Throwable t) {
        if (user != null) NotificationService.get().unregister(user.getId(), session);
    }
}
