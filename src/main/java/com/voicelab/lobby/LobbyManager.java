package com.voicelab.lobby;

import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.Room;
import com.voicelab.models.Round;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;
import javax.websocket.Session;

/**
 * Все открытые лобби и подключения к ним (день 13). Одна копия на приложение.
 * Лобби загружается из таблицы rooms при первом подключении и живёт в памяти, пока в нём есть игроки.
 * После каждого изменения состояние рассылается всем подключённым (broadcast).
 * Раз в 5 секунд убираются игроки, которые не вернулись за 60 секунд после обрыва связи.
 */
public final class LobbyManager {

    private static final Logger LOG = Logger.getLogger(LobbyManager.class.getName());
    private static final LobbyManager INSTANCE = new LobbyManager();

    private final Map<String, LobbyState> lobbies = new ConcurrentHashMap<>();
    private final Map<String, Set<Session>> sessions = new ConcurrentHashMap<>();
    private final RoomDAO roomDAO = new RoomDAO();
    private final PackDAO packDAO = new PackDAO();
    private final RoundDAO roundDAO = new RoundDAO();
    private volatile ScheduledExecutorService sweeper;

    private LobbyManager() {
    }

    /** Единственный экземпляр на приложение. */
    public static LobbyManager get() {
        return INSTANCE;
    }

    // ======================== Лобби ========================

    /** Лобби по коду: из памяти или из таблицы rooms (только открытые комнаты). */
    public Optional<LobbyState> lobby(String code) throws SQLException {
        LobbyState state = lobbies.get(code);
        if (state != null) return Optional.of(state);
        Optional<Room> room = roomDAO.findByJoinCode(code).filter(Room::isActive);
        if (!room.isPresent()) return Optional.empty();
        Pack pack = room.get().getPackId() == null ? null : packDAO.findById(room.get().getPackId(), 0).orElse(null);
        startSweeper();
        return Optional.of(lobbies.computeIfAbsent(code, c -> new LobbyState(room.get(), pack)));
    }

    /**
     * Проверяет и применяет настройки ведущего и сохраняет их в rooms.
     * Пак — только опубликованный. Таймера и числа раундов нет: раунд идёт, пока все не озвучат свои реплики.
     */
    public void applySettings(LobbyState state, int userId, String mode, Integer packId,
                              boolean streamerMode) throws SQLException {
        Round.GameMode m;
        try {
            m = Round.GameMode.valueOf(mode);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new LobbyException("Неизвестный режим игры");
        }
        Pack pack = null;
        if (packId != null) {
            pack = packDAO.findById(packId, 0).filter(Pack::isPublished)
                    .orElseThrow(() -> new LobbyException("Такого пака нет в каталоге"));
        }
        state.applySettings(userId, m, pack, streamerMode);
        Optional<Room> room = roomDAO.findById(state.getRoomId());
        if (room.isPresent()) roomDAO.updateLobby(state.settingsInto(room.get()));
    }

    /**
     * Начало игры (день 14): в таблице rounds создаётся раунд в фазе «запись», в round_players — игроки раунда.
     * Параллельный режим — все игроки лобби. «По ролям» (день 18) — игроки с ролью из лобби (RoleAssignmentService),
     * персонаж записывается в round_players.character_id; игрок без роли смотрит раунд зрителем.
     * Синхронизация на лобби: двойное нажатие не создаст два раунда.
     * @return ID раунда — страницы переходят в студию /studio/{id}
     */
    public int start(LobbyState state, int userId) throws SQLException {
        synchronized (state) {
            state.checkStart(userId);
            Round round = new Round(state.getRoomId(), state.getPackId(), state.getMode());
            int roundId = roundDAO.create(round);
            if (state.getMode() == Round.GameMode.CHARACTER) {
                Map<Integer, Integer> roles = state.rolesForStart();
                for (Map.Entry<Integer, Integer> e : roles.entrySet()) roundDAO.addPlayer(roundId, e.getValue(), e.getKey());
            } else {
                for (int player : state.recordingPlayers()) roundDAO.addPlayer(roundId, player, null);
            }
            state.markStarted(roundId);
            return roundId;
        }
    }

    /** Убрать лобби из памяти (например, после проверки на /test/lobby). */
    public void forget(String code) {
        lobbies.remove(code);
        Set<Session> set = sessions.remove(code);
        if (set != null) set.forEach(s -> close(s, 1001, "Лобби закрыто"));
    }

    // ======================== Администратор (день 20) ========================

    /** Лобби, открытые сейчас (в памяти), — для вкладки «Лобби» панели администратора. */
    public java.util.List<LobbyState> all() {
        return new java.util.ArrayList<>(lobbies.values());
    }

    /**
     * Заблокированный пользователь уходит из всех лобби сразу: место освобождается, его вкладки получают
     * {"type":"blocked"} и закрываются с кодом 4403, остальным рассылается новое состояние.
     * @return из скольких лобби убран
     */
    public int removeEverywhere(int userId, String reason) {
        int count = 0;
        for (LobbyState state : lobbies.values()) {
            if (!state.removeByAdmin(userId)) continue;
            count++;
            RoundService.get().membersChanged(state.getRoundId());   // «По ролям»: его реплики — оригиналом
            for (Session s : sessionsOf(state.getCode(), userId)) {
                send(s, "{\"type\":\"blocked\",\"reason\":" + com.voicelab.util.JsonUtil.quote(reason) + "}");
                unregister(state.getCode(), s);
                close(s, 4403, "Аккаунт заблокирован");
            }
            broadcast(state);
        }
        return count;
    }

    /**
     * Принудительное закрытие лобби администратором: всем — {"type":"closedByAdmin"} и закрытие с кодом 4410,
     * комната получает статус FINISHED, идущий раунд завершается.
     * @return false — такого открытого лобби нет
     */
    public boolean closeByAdmin(String code) throws SQLException {
        LobbyState state = lobbies.get(code);
        if (state == null) return false;
        int roundId = state.getRoundId();
        if (roundId > 0) {
            Optional<Round> round = roundDAO.findById(roundId);
            if (round.isPresent() && round.get().getPhase() != Round.Phase.FINISHED) roundDAO.setPhase(roundId, Round.Phase.FINISHED, null);
            RoundService.get().forget(roundId);
        }
        roomDAO.updateStatus(state.getRoomId(), Room.Status.FINISHED);
        for (Session s : sessions.getOrDefault(code, Collections.emptySet())) {
            send(s, "{\"type\":\"closedByAdmin\"}");
        }
        lobbies.remove(code);
        Set<Session> set = sessions.remove(code);
        if (set != null) set.forEach(s -> close(s, 4410, "Лобби закрыто администратором"));
        return true;
    }

    // ======================== Подключения и рассылка ========================

    /** Запомнить подключение страницы к лобби (для рассылки). */
    public void register(String code, Session session) {
        sessions.computeIfAbsent(code, c -> ConcurrentHashMap.newKeySet()).add(session);
    }

    /** Забыть подключение (вкладка закрылась или игрок вышел). */
    public void unregister(String code, Session session) {
        Set<Session> set = sessions.get(code);
        if (set != null) set.remove(session);
    }

    /** Подключения одного игрока (несколько вкладок). */
    public Set<Session> sessionsOf(String code, int userId) {
        Set<Session> set = sessions.getOrDefault(code, Collections.emptySet());
        Set<Session> result = ConcurrentHashMap.newKeySet();
        for (Session s : set) {
            if (Integer.valueOf(userId).equals(s.getUserProperties().get("userId"))) result.add(s);
        }
        return result;
    }

    /** Разослать всем в лобби его текущее состояние. */
    public void broadcast(LobbyState state) {
        String json = state.toJson();
        for (Session s : sessions.getOrDefault(state.getCode(), Collections.emptySet())) {
            send(s, json);
        }
    }

    /** Разослать всем в лобби сообщение, своё для каждого игрока (например, кто из версий — его). */
    public void broadcastEach(String code, java.util.function.IntFunction<String> jsonFor) {
        for (Session s : sessions.getOrDefault(code, Collections.emptySet())) {
            Object id = s.getUserProperties().get("userId");
            if (id instanceof Integer) send(s, jsonFor.apply((Integer) id));
        }
    }

    /** Отправка одному подключению; разные потоки не должны писать в один сокет одновременно. */
    public static void send(Session s, String json) {
        if (!s.isOpen()) return;
        synchronized (s) {
            try {
                s.getBasicRemote().sendText(json);
            } catch (IOException | IllegalStateException e) {
                // соединение оборвалось в момент отправки — игрок переподключится и получит состояние заново
            }
        }
    }

    /** Закрыть подключение с кодом и причиной; уже закрытое пропускается. */
    public static void close(Session s, int code, String reason) {
        try {
            if (s.isOpen()) s.close(new javax.websocket.CloseReason(javax.websocket.CloseReason.CloseCodes.getCloseCode(code), reason));
        } catch (IOException ignored) {
            // уже закрыто
        }
    }

    // ======================== Уборка ========================

    /** Убирает не вернувшихся игроков во всех лобби; пустые лобби без подключений забываются. */
    public void sweep(long now) {
        for (LobbyState state : lobbies.values()) {
            try {
                if (state.sweep(now)) {
                    broadcast(state);
                    RoundService.get().membersChanged(state.getRoundId());   // «По ролям»: реплики ушедшего звучат оригиналом
                }
            } catch (RuntimeException e) {
                // сбой в одном лобби не мешает убрать остальные; в журнале — место ошибки
                LOG.log(java.util.logging.Level.WARNING, "[VoiceLab] Уборка лобби " + state.getCode(), e);
            }
            if (state.isEmpty() && sessions.getOrDefault(state.getCode(), Collections.emptySet()).isEmpty()) {
                lobbies.remove(state.getCode(), state);
            }
        }
    }

    private void startSweeper() {
        if (sweeper != null) return;
        synchronized (this) {
            if (sweeper != null) return;
            sweeper = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "voicelab-lobby-sweeper");
                t.setDaemon(true);
                return t;
            });
            sweeper.scheduleWithFixedDelay(() -> {
                try {
                    sweep(System.currentTimeMillis());
                } catch (RuntimeException e) {
                    LOG.warning("[VoiceLab] Уборка лобби: " + e);
                }
            }, 5, 5, TimeUnit.SECONDS);
        }
    }

    private synchronized void stop() {
        if (sweeper != null) sweeper.shutdownNow();
        sweeper = null;
        lobbies.clear();
        sessions.clear();
    }

    /** Останавливает поток уборки при остановке приложения — иначе Tomcat предупреждает об «утёкшем» потоке. */
    @WebListener
    public static class Lifecycle implements ServletContextListener {
        @Override
        public void contextDestroyed(ServletContextEvent e) {
            get().stop();
        }
    }
}
