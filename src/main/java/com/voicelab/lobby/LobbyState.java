package com.voicelab.lobby;

import com.voicelab.models.Pack;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Состояние одного лобби в памяти сервера (день 13): игроки, ведущий, отметки «Готов», настройки, чат.
 * Все изменения — через синхронизированные методы: сообщения от разных игроков приходят в разных потоках.
 * Нарушение правил — LobbyException с текстом для игрока; проверяет сервер, а не страница.
 * Настройки хранятся и в таблице rooms (LobbyManager сохраняет их через RoomDAO), игроки и чат — только здесь.
 */
public class LobbyState {

    /** Роль в лобби: игрок записывает реплики, зритель (гость) смотрит и голосует. */
    public enum Role { PLAYER, SPECTATOR }

    /** Место игрока держится 60 с после обрыва связи — успеет переподключиться или перезагрузить страницу. */
    public static final long KEEP_PLACE_MS = 60_000;
    public static final int MAX_SPECTATORS = 8;
    public static final int CHAT_MAX = 300;
    public static final int CHAT_KEEP = 50;
    /** Не чаще одного сообщения в чат за 0,7 с от игрока. */
    public static final long CHAT_INTERVAL_MS = 700;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    /** Участник лобби. */
    public static final class Player {
        final int userId;
        final String username;
        final String avatar;
        final String color;
        final Role role;
        boolean ready;
        int connections;          // открытые вкладки этого игрока
        long disconnectedAt;      // когда пропала связь (0 — на связи)

        Player(User u, Role role) {
            this.userId = u.getId();
            this.username = u.getUsername();
            this.avatar = u.getAvatarKey();   // только значения из ProfileOptions — безопасны в разметке
            this.color = u.getColor();
            this.role = role;
        }

        public boolean isConnected() { return connections > 0; }
        public Role getRole() { return role; }
        public boolean isReady() { return ready; }
    }

    private final String code;
    private final int roomId;
    private final int ownerId;
    private Round.GameMode mode;
    private Integer packId;
    private String packTitle;
    private final RoleAssignmentService roles = new RoleAssignmentService();   // «По ролям»: кто кого озвучивает (день 18)
    private final Random random = new Random();
    private boolean streamerMode;
    private final int maxPlayers;

    private final Map<Integer, Player> players = new LinkedHashMap<>();   // порядок входа сохраняется
    private int hostId;
    private final Deque<String> chat = new ArrayDeque<>();                // готовые JSON-записи
    private final Set<Integer> kicked = new HashSet<>();
    private final Map<Integer, Long> lastChat = new HashMap<>();
    private boolean started;
    private int roundId;                  // раунд в таблице rounds, созданный при начале игры (день 14)

    public LobbyState(Room room, Pack pack) {
        this.code = room.getJoinCode();
        this.roomId = room.getId();
        this.ownerId = room.getOwnerId();
        this.mode = room.getGameMode();
        this.packId = room.getPackId();
        this.packTitle = pack == null ? null : pack.getTitle();
        this.roles.reset(pack);
        this.streamerMode = room.isStreamerMode();
        this.maxPlayers = room.getMaxPlayers();
    }

    // ======================== Вход, выход, связь ========================

    /**
     * Вход в лобби или возвращение на своё место (после перезагрузки страницы или обрыва связи).
     * Гость входит зрителем. Создатель лобби или первый вошедший игрок становится ведущим.
     */
    public synchronized void join(User user) {
        Player p = players.get(user.getId());
        if (p == null) {
            if (kicked.contains(user.getId())) throw new LobbyException("Ведущий исключил вас из этого лобби");
            Role role = user.isGuest() ? Role.SPECTATOR : Role.PLAYER;
            if (role == Role.PLAYER && count(Role.PLAYER) >= maxPlayers) throw new LobbyException("Лобби заполнено");
            if (role == Role.SPECTATOR && count(Role.SPECTATOR) >= MAX_SPECTATORS) throw new LobbyException("Мест для зрителей нет");
            p = new Player(user, role);
            players.put(p.userId, p);
            system(p.username + (role == Role.SPECTATOR ? " смотрит как зритель" : " вошёл в лобби"));
        }
        p.connections++;
        p.disconnectedAt = 0;
        if (p.role == Role.PLAYER && (hostId == 0 || (p.userId == ownerId && !players.containsKey(hostId)))) {
            hostId = p.userId;
        }
    }

    /** Вкладка игрока закрылась или пропала связь: место держится KEEP_PLACE_MS. */
    public synchronized void disconnected(int userId, long now) {
        Player p = players.get(userId);
        if (p == null) return;
        p.connections = Math.max(0, p.connections - 1);
        if (p.connections == 0) p.disconnectedAt = now;
    }

    /** Игрок сам вышел из лобби — место освобождается сразу. */
    public synchronized void leave(int userId) {
        Player p = players.remove(userId);
        if (p == null) return;
        roles.release(userId);
        system(p.username + " вышел из лобби");
        if (userId == hostId) passHost();
    }

    /**
     * Убирает тех, кто не вернулся за KEEP_PLACE_MS. @return true — состав изменился
     */
    public synchronized boolean sweep(long now) {
        boolean changed = false;
        for (Iterator<Player> it = players.values().iterator(); it.hasNext(); ) {
            Player p = it.next();
            if (!p.isConnected() && p.disconnectedAt > 0 && now - p.disconnectedAt >= KEEP_PLACE_MS) {
                it.remove();
                roles.release(p.userId);
                system(p.username + " не вернулся и покинул лобби");
                changed = true;
            }
        }
        if (changed && !players.containsKey(hostId)) passHost();
        return changed;
    }

    /** Ведущим становится следующий игрок по порядку входа (сначала тот, кто на связи). */
    private void passHost() {
        int next = 0;
        for (Player p : players.values()) {
            if (p.role != Role.PLAYER) continue;
            if (p.isConnected()) { next = p.userId; break; }
            if (next == 0) next = p.userId;
        }
        hostId = next;
        if (next != 0) system("Ведущий теперь " + players.get(next).username);
    }

    // ======================== Действия игроков ========================

    /** Игрок отметил «Готов» или снял отметку. */
    public synchronized void setReady(int userId, boolean ready) {
        Player p = member(userId);
        if (p.role == Role.SPECTATOR) throw new LobbyException("Зритель не участвует в записи — отметка «Готов» не нужна");
        if (started) throw new LobbyException("Игра уже началась");
        p.ready = ready;
    }

    /** Новые настройки ведущего; значения уже проверены LobbyManager. Отметки «Готов» сбрасываются, если сменились пак или режим. */
    public synchronized void applySettings(int userId, Round.GameMode mode, Pack pack, boolean streamerMode) {
        Integer packId = pack == null ? null : pack.getId();
        requireHost(userId, "Менять настройки может только ведущий");
        if (started) throw new LobbyException("Игра уже началась");
        boolean reset = mode != this.mode || !java.util.Objects.equals(packId, this.packId);
        this.mode = mode;
        this.packId = packId;
        this.packTitle = pack == null ? null : pack.getTitle();
        this.streamerMode = streamerMode;
        if (reset) {
            players.values().forEach(p -> p.ready = false);
            roles.reset(pack);
        }
    }

    // ======================== Роли «По ролям» (день 18) ========================

    /** Игрок берёт свободного персонажа (кто первый); зритель ролей не берёт. */
    public synchronized void claimRole(int userId, int characterId) {
        Player p = member(userId);
        requireRoles();
        if (p.role == Role.SPECTATOR) throw new LobbyException("Зритель не озвучивает персонажей");
        roles.claim(userId, characterId);
    }

    /** Игрок отказался от своей роли — она снова свободна. */
    public synchronized void releaseRole(int userId) {
        member(userId);
        requireRoles();
        roles.release(userId);
    }

    /** Ведущий отдаёт роль игроку лобби (targetId = null — роль свободна). */
    public synchronized void assignRole(int userId, int characterId, Integer targetId) {
        requireHost(userId, "Переназначать роли может только ведущий");
        requireRoles();
        if (targetId != null) {
            Player t = players.get(targetId);
            if (t == null) throw new LobbyException("Этого игрока нет в лобби");
            if (t.role == Role.SPECTATOR) throw new LobbyException("Зритель не озвучивает персонажей");
        }
        roles.assign(characterId, targetId);
    }

    /** Ведущий раздаёт роли случайно. */
    public synchronized void randomRoles(int userId) {
        requireHost(userId, "Раздать роли случайно может только ведущий");
        requireRoles();
        roles.random(recordingPlayers(), random);
    }

    /**
     * Роли раунда при начале игры: кто не выбрал — получает свободного персонажа; кому не хватило, смотрит зрителем.
     * @return ID персонажа → ID игрока
     */
    synchronized Map<Integer, Integer> rolesForStart() {
        roles.keepOnly(recordingPlayers());
        roles.fillFree(recordingPlayers());
        return roles.roles();
    }

    private void requireRoles() {
        if (mode != Round.GameMode.CHARACTER) throw new LobbyException("Роли выбирают только в режиме «По ролям»");
        if (started) throw new LobbyException("Игра уже началась — роли меняются между раундами");
        if (packId == null) throw new LobbyException("Сначала ведущий выбирает пак");
    }

    /** Исключить игрока: только ведущий и не себя; вернуться в это лобби исключённый не сможет. */
    public synchronized String kick(int userId, int targetId) {
        requireHost(userId, "Исключать игроков может только ведущий");
        if (targetId == userId) throw new LobbyException("Нельзя исключить самого себя");
        Player p = players.remove(targetId);
        if (p == null) throw new LobbyException("Этого игрока уже нет в лобби");
        roles.release(targetId);
        kicked.add(targetId);
        system("Ведущий исключил " + p.username);
        return p.username;
    }

    /**
     * Администратор убрал игрока (заблокирован, день 20): без проверки ведущего, место освобождается сразу.
     * @return false — игрока в лобби не было
     */
    public synchronized boolean removeByAdmin(int targetId) {
        Player p = players.remove(targetId);
        if (p == null) return false;
        roles.release(targetId);
        system(p.username + " заблокирован администратором и покинул лобби");
        if (targetId == hostId) passHost();
        return true;
    }

    /** Кратко для панели администратора: код, пак, ведущий, игроки, идёт ли раунд. */
    public synchronized java.util.Map<String, Object> summary() {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("code", code);
        m.put("roomId", roomId);
        m.put("mode", mode == Round.GameMode.CHARACTER ? "По ролям" : "Параллельный");
        m.put("pack", packTitle);
        Player host = players.get(hostId);
        m.put("host", host == null ? null : host.username);
        List<String> names = new ArrayList<>();
        int online = 0;
        for (Player p : players.values()) {
            names.add(p.username + (p.role == Role.SPECTATOR ? " (зритель)" : ""));
            if (p.isConnected()) online++;
        }
        m.put("players", names);
        m.put("online", online);
        m.put("started", started);
        m.put("roundId", roundId);
        return m;
    }

    /** Сообщение в чат лобби: не пустое, не длиннее предела и не чаще раза в 0,7 с от игрока. */
    public synchronized void chat(int userId, String text, long now) {
        Player p = member(userId);
        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty()) throw new LobbyException("Пустое сообщение");
        if (clean.length() > CHAT_MAX) throw new LobbyException("Сообщение — не больше " + CHAT_MAX + " символов");
        Long last = lastChat.get(userId);
        if (last != null && now - last < CHAT_INTERVAL_MS) throw new LobbyException("Не так быстро");
        lastChat.put(userId, now);
        // Текст хранится как есть, на странице выводится через textContent — HTML не выполнится
        add("{\"name\":" + JsonUtil.quote(p.username) + ",\"color\":" + JsonUtil.quote(p.color)
                + ",\"text\":" + JsonUtil.quote(clean) + ",\"time\":\"" + LocalTime.now().format(TIME) + "\"}");
    }

    /** Можно ли этому игроку начать игру сейчас; иначе LobbyException с причиной. */
    public synchronized void checkStart(int userId) {
        requireHost(userId, "Начать игру может только ведущий");
        String problem = startProblem();
        if (problem != null) throw new LobbyException(problem);
    }

    /** Игра началась: раунд создан в базе (LobbyManager.start), все переходят в студию записи. */
    public synchronized void markStarted(int roundId) {
        this.started = true;
        this.roundId = roundId;
        system("Игра началась: " + packTitle + ". Переходим в студию записи");
    }

    /** Раунд закончился — все возвращаются в лобби выбрать следующий пак; отметки «Готов» сбрасываются (день 17). */
    public synchronized void backToLobby() {
        started = false;
        roundId = 0;
        players.values().forEach(p -> p.ready = false);
        system("Раунд окончен — ведущий выбирает следующий пак");
    }

    /** Все участники лобби (игроки и зрители) — голосовать могут все. */
    public synchronized List<Integer> memberIds() {
        return new ArrayList<>(players.keySet());
    }

    /** Игроки (не зрители) в порядке входа — они участвуют в раунде. */
    public synchronized List<Integer> recordingPlayers() {
        return players.values().stream().filter(p -> p.role == Role.PLAYER).map(p -> p.userId).collect(Collectors.toList());
    }

    /** Почему нельзя начать (null — можно): нужен пак, не меньше двух игроков, все на связи и готовы. */
    public synchronized String startProblem() {
        if (started) return "Игра уже идёт";
        if (packId == null) return "Ведущий ещё не выбрал пак";
        List<Player> list = players.values().stream().filter(p -> p.role == Role.PLAYER).collect(Collectors.toList());
        if (list.size() < 2) return "Нужно хотя бы два игрока";
        // «По ролям» (день 18): лишние игроки смотрят зрителями, лишние персонажи звучат оригиналом — ограничений нет
        for (Player p : list) {
            if (!p.isConnected()) return p.username + " переподключается";
            if (!p.ready) return "Ждём, когда все будут готовы";
        }
        return null;
    }

    // ======================== Состояние для рассылки ========================

    /** Состояние лобби в JSON — одинаковое для всех участников; страница знает свой ID и сама решает, что показать. */
    public synchronized String toJson() {
        String list = players.values().stream().map(p -> "{\"id\":" + p.userId
                + ",\"name\":" + JsonUtil.quote(p.username) + ",\"avatar\":" + JsonUtil.quote(p.avatar)
                + ",\"color\":" + JsonUtil.quote(p.color) + ",\"role\":\"" + p.role + "\",\"ready\":" + p.ready
                + ",\"connected\":" + p.isConnected() + ",\"host\":" + (p.userId == hostId) + "}")
                .collect(Collectors.joining(","));
        String problem = startProblem();
        return "{\"type\":\"state\",\"code\":\"" + code + "\",\"hostId\":" + hostId
                + ",\"settings\":{\"mode\":\"" + mode + "\",\"packId\":" + packId + ",\"packTitle\":" + JsonUtil.quote(packTitle)
                + ",\"streamerMode\":" + streamerMode
                + ",\"maxPlayers\":" + maxPlayers + "}"
                + ",\"characters\":" + (mode == Round.GameMode.CHARACTER ? roles.toJson() : "[]")
                + ",\"players\":[" + list + "],\"chat\":[" + String.join(",", chat) + "]"
                + ",\"started\":" + started + ",\"roundId\":" + (roundId == 0 ? "null" : String.valueOf(roundId))
                + ",\"canStart\":" + (problem == null)
                + ",\"startProblem\":" + JsonUtil.quote(problem) + "}";
    }

    // ======================== Вспомогательные методы ========================

    private Player member(int userId) {
        Player p = players.get(userId);
        if (p == null) throw new LobbyException("Вы не в этом лобби");
        return p;
    }

    private void requireHost(int userId, String message) {
        member(userId);
        if (userId != hostId) throw new LobbyException(message);
    }

    private int count(Role role) {
        return (int) players.values().stream().filter(p -> p.role == role).count();
    }

    private void system(String text) {
        add("{\"system\":true,\"text\":" + JsonUtil.quote(text) + ",\"time\":\"" + LocalTime.now().format(TIME) + "\"}");
    }

    private void add(String json) {
        chat.addLast(json);
        while (chat.size() > CHAT_KEEP) chat.removeFirst();
    }

    public String getCode() { return code; }
    public int getRoomId() { return roomId; }
    public synchronized int getHostId() { return hostId; }
    public synchronized boolean isStarted() { return started; }
    public synchronized int getRoundId() { return roundId; }
    public synchronized Integer getPackId() { return packId; }
    public synchronized Round.GameMode getMode() { return mode; }
    public synchronized boolean isEmpty() { return players.isEmpty(); }
    /** Участник лобби или null. */
    public synchronized Player player(int userId) { return players.get(userId); }
    /** ID всех участников (игроков и зрителей) в порядке входа. */
    public synchronized List<Integer> playerIds() { return new ArrayList<>(players.keySet()); }

    /** Снимок настроек для сохранения в rooms. */
    public synchronized Room settingsInto(Room room) {
        room.setGameMode(mode);
        room.setPackId(packId);
        room.setStreamerMode(streamerMode);
        return room;
    }
}
