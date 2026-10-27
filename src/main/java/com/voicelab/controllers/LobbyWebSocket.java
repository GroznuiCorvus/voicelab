package com.voicelab.controllers;

import com.voicelab.lobby.LobbyException;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.LobbyState;
import com.voicelab.lobby.RoundService;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.User;
import com.voicelab.service.NotificationService;
import com.voicelab.util.AccountGuard;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.LobbyCodeUtil;
import com.voicelab.util.RateLimiter;

import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import javax.servlet.http.HttpSession;
import javax.websocket.CloseReason;
import javax.websocket.EndpointConfig;
import javax.websocket.HandshakeResponse;
import javax.websocket.OnClose;
import javax.websocket.OnError;
import javax.websocket.OnMessage;
import javax.websocket.OnOpen;
import javax.websocket.Session;
import javax.websocket.server.HandshakeRequest;
import javax.websocket.server.PathParam;
import javax.websocket.server.ServerEndpoint;
import javax.websocket.server.ServerEndpointConfig;

/**
 * WebSocket лобби (день 13): ws://…/VoiceLab/ws/lobby/{код}. Реализация WebSocket встроена в Tomcat 9.
 * Пользователь берётся из HttpSession при подключении — без входа подключиться нельзя.
 * Сообщения от страницы — JSON: {"type":"ready","ready":true}, {"type":"settings",...}, {"type":"kick","id":5},
 * {"type":"chat","text":"..."}, {"type":"leave"}, {"type":"start"}. Вход (join) происходит при подключении.
 * Ход раунда (день 17, RoundService): {"type":"vote","version":1}, а у ведущего — {"type":"endRecording"},
 * {"type":"nextVersion"}, {"type":"endVoting"}, {"type":"nextRound"}, {"type":"finishGame"}; сервер рассылает {"type":"round",...}.
 * «По ролям» (день 18): в лобби — {"type":"claimRole","character":7}, {"type":"releaseRole"}, у ведущего
 * {"type":"assignRole","character":7,"player":5|null} и {"type":"randomRoles"}; в студии — {"type":"turnStart"},
 * {"type":"passTurn"}, у ведущего {"type":"skipLine"}; на просмотре — {"type":"react","kind":"laugh"}.
 * После каждого изменения всем рассылается состояние лобби ({"type":"state",...}); ошибка — только автору ({"type":"error"}).
 * Коды закрытия: 4401 — нет входа, 4404 — лобби не найдено, 4409 — нельзя войти (заполнено, исключён), 4403 — исключён ведущим.
 */
@ServerEndpoint(value = "/ws/lobby/{code}", configurator = LobbyWebSocket.SessionConfigurator.class)
public class LobbyWebSocket {

    private static final Logger LOG = Logger.getLogger(LobbyWebSocket.class.getName());
    private static final int MAX_MESSAGE = 4096;

    /** Передаёт пользователя из HttpSession в свойства WebSocket-сессии во время рукопожатия (handshake). */
    public static class SessionConfigurator extends ServerEndpointConfig.Configurator {
        @Override
        public void modifyHandshake(ServerEndpointConfig config, HandshakeRequest request, HandshakeResponse response) {
            HttpSession http = (HttpSession) request.getHttpSession();
            Object user = http == null ? null : http.getAttribute(AuthController.SESSION_USER);
            // заблокированный администратором (день 20) подключиться не может — как без входа
            if (user != null && AccountGuard.check((User) user) != null) config.getUserProperties().put("handshakeUser", user);
        }
    }

    /** Не больше 30 сообщений за 5 секунд от одного подключения (день 21); лишние отклоняются. */
    private static final int BURST = 30;
    private static final long BURST_MS = 5000;

    private LobbyState state;
    private User user;
    private final RateLimiter flood = new RateLimiter(BURST, BURST_MS);

    /** Подключение к лобби: вход или возвращение на своё место, рассылка состава, текущая фаза раунда. */
    @OnOpen
    public void open(Session session, EndpointConfig config, @PathParam("code") String code) {
        // Tomcat даёт каждому подключению свою копию свойств, заполненных при рукопожатии
        user = (User) config.getUserProperties().remove("handshakeUser");
        session.setMaxTextMessageBufferSize(MAX_MESSAGE);
        if (user == null) {
            LobbyManager.close(session, 4401, "Нужен вход");
            return;
        }
        try {
            String normalized = LobbyCodeUtil.normalize(code);
            Optional<LobbyState> found = LobbyCodeUtil.isValid(normalized) ? LobbyManager.get().lobby(normalized) : Optional.empty();
            if (!found.isPresent()) {
                LobbyManager.close(session, 4404, "Лобби не найдено");
                return;
            }
            state = found.get();
            state.join(user);
            session.getUserProperties().put("userId", user.getId());
            LobbyManager.get().register(state.getCode(), session);
            LobbyManager.get().broadcast(state);
            // игра идёт (например, перезагрузили студию) — сразу текущая фаза раунда
            if (state.getRoundId() > 0) LobbyManager.send(session, RoundService.get().stateFor(state.getRoundId(), user.getId()));
        } catch (LobbyException e) {
            LobbyManager.send(session, error(e.getMessage()));
            LobbyManager.close(session, 4409, e.getMessage());
            state = null;
        } catch (SQLException e) {
            LOG.warning("[VoiceLab] Лобби " + code + ": " + e);
            LobbyManager.close(session, 1011, "Ошибка базы данных");
        }
    }

    /** Сообщение от страницы (JSON с полем type); неверное или слишком частое получает ответ с ошибкой. */
    @OnMessage
    @SuppressWarnings("unchecked")
    public void message(Session session, String text) {
        if (state == null || user == null) return;
        if (!flood.tryAcquire("")) {
            LobbyManager.send(session, error("Слишком много сообщений — подождите несколько секунд"));
            return;
        }
        try {
            Object parsed = JsonUtil.parse(text);
            if (!(parsed instanceof Map)) throw new LobbyException("Неверное сообщение");
            Map<String, Object> m = (Map<String, Object>) parsed;
            int me = user.getId();
            switch (String.valueOf(m.get("type"))) {
                case "ready":
                    state.setReady(me, Boolean.TRUE.equals(m.get("ready")));
                    break;
                case "settings":
                    LobbyManager.get().applySettings(state, me, (String) m.get("mode"), number(m.get("packId")),
                            Boolean.TRUE.equals(m.get("streamerMode")));
                    break;
                case "kick": {
                    int target = intOf(m.get("id"));
                    state.kick(me, target);
                    RoundService.get().membersChanged(state.getRoundId());
                    for (Session s : LobbyManager.get().sessionsOf(state.getCode(), target)) {
                        LobbyManager.send(s, "{\"type\":\"kicked\"}");
                        LobbyManager.close(s, 4403, "Вас исключили из лобби");
                    }
                    break;
                }
                case "chat":
                    state.chat(me, m.get("text") instanceof String ? (String) m.get("text") : "", System.currentTimeMillis());
                    break;
                case "leave":
                    state.leave(me);
                    RoundService.get().membersChanged(state.getRoundId());   // «По ролям»: его реплики — оригиналом
                    for (Session s : LobbyManager.get().sessionsOf(state.getCode(), me)) {
                        LobbyManager.get().unregister(state.getCode(), s);
                        LobbyManager.close(s, 1000, "Вы вышли из лобби");
                    }
                    break;
                case "invite": {
                    // «Пригласить» (день 20): любой участник лобби зовёт игрока по логину — тому приходит уведомление
                    if (state.player(me) == null) throw new LobbyException("Вы не в этом лобби");
                    int target = intOf(m.get("id"));
                    User invited = new UserDAO().findById(target).orElseThrow(() -> new LobbyException("Игрок не найден"));
                    if (target == me) throw new LobbyException("Себя приглашать не нужно");
                    if (invited.isBlocked()) throw new LobbyException("Этот игрок заблокирован");
                    if (state.player(target) != null) throw new LobbyException(invited.getUsername() + " уже в лобби");
                    Map<String, Object> info = state.summary();
                    String title = info.get("pack") == null ? state.getCode() : state.getCode() + " (пак «" + info.get("pack") + "»)";
                    if (!NotificationService.get().invite(me, user.getUsername(), target, state.getCode(), title)) {
                        throw new LobbyException(invited.getUsername() + " уже приглашён — повторить можно через 30 с");
                    }
                    LobbyManager.send(session, "{\"type\":\"invited\",\"name\":" + JsonUtil.quote(invited.getUsername()) + "}");
                    return;
                }
                case "start":
                    LobbyManager.get().start(state, me);   // раунд в базе; страницы перейдут в студию
                    break;
                case "claimRole":
                    state.claimRole(me, intOf(m.get("character")));
                    break;
                case "releaseRole":
                    state.releaseRole(me);
                    break;
                case "assignRole":
                    state.assignRole(me, intOf(m.get("character")), number(m.get("player")));
                    break;
                case "randomRoles":
                    state.randomRoles(me);
                    break;
                case "turnStart":
                    RoundService.get().turnStarted(round(), me);
                    return;
                case "passTurn":
                    RoundService.get().passTurn(round(), me);
                    return;
                case "skipLine":
                    RoundService.get().skipLine(round(), me);
                    return;
                case "react":
                    RoundService.get().react(round(), me, String.valueOf(m.get("kind")));
                    return;
                case "vote":
                    RoundService.get().vote(round(), me, intOf(m.get("version")));
                    return;                                  // RoundService сам разослал состояние раунда
                case "endRecording":
                    RoundService.get().endRecording(round(), me);
                    return;
                case "nextVersion":
                    RoundService.get().nextVersion(round(), me);
                    return;
                case "endVoting":
                    RoundService.get().endVoting(round(), me);
                    return;
                case "nextRound":
                case "finishGame":
                    RoundService.get().finish(round(), me, "finishGame".equals(m.get("type")));
                    return;
                default:
                    throw new LobbyException("Неизвестное действие");
            }
            LobbyManager.get().broadcast(state);
        } catch (LobbyException | IllegalArgumentException | ClassCastException e) {
            LobbyManager.send(session, error(e instanceof LobbyException ? e.getMessage() : "Неверное сообщение"));
        } catch (SQLException e) {
            LOG.warning("[VoiceLab] Лобби " + state.getCode() + ": " + e);
            LobbyManager.send(session, error("Ошибка базы данных, попробуйте ещё раз"));
        }
    }

    /** Вкладка закрылась или пропала связь: место игрока держится 60 секунд. */
    @OnClose
    public void close(Session session, CloseReason reason) {
        if (state == null || user == null) return;
        LobbyManager.get().unregister(state.getCode(), session);
        state.disconnected(user.getId(), System.currentTimeMillis());
        LobbyManager.get().broadcast(state);
    }

    /** Ошибка соединения — как закрытие вкладки. */
    @OnError
    public void error(Session session, Throwable error) {
        // обрыв сети приходит сюда и затем в @OnClose — отдельно обрабатывать не нужно
        LOG.fine("[VoiceLab] WebSocket лобби: " + error);
    }

    /** Раунд, который сейчас идёт в этом лобби. */
    private int round() {
        int id = state.getRoundId();
        if (id == 0) throw new LobbyException("Сейчас нет раунда");
        return id;
    }

    private static String error(String message) {
        return "{\"type\":\"error\",\"message\":" + JsonUtil.quote(message) + "}";
    }

    private static Integer number(Object o) {
        return o instanceof Double ? (int) Math.round((Double) o) : null;
    }

    private static int intOf(Object o) {
        Integer n = number(o);
        if (n == null) throw new LobbyException("Не указано число");
        return n;
    }
}
