package com.voicelab.lobby;

import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.dao.VoteDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.RoundProgress;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.models.Vote;
import com.voicelab.util.JsonUtil;

import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

/**
 * Ход раунда параллельного режима на сервере (день 17): запись → просмотр версий → голосование → итоги.
 * Фаза меняется только здесь; каждое изменение рассылается всем в лобби по WebSocket ({"type":"round",...}).
 *  - Запись заканчивается, когда все записали свои реплики (TakeController), или по кнопке ведущего — таймера нет.
 *  - Просмотр: версии игроков хотя бы с одним дублем, в случайном порядке, автор скрыт. Сервер назначает момент
 *    начала каждой версии (startAt) — у всех она запускается одновременно; следующую ставит ScheduledExecutorService.
 *  - Голосование: один голос за версию, за себя нельзя; голосуют игроки и зрители. Заканчивается, когда проголосовали
 *    все, у кого есть за кого голосовать, или по кнопке ведущего — таймера нет.
 *  - Итоги: места и очки (ScoreService) записываются в round_players.score; ведущий начинает следующий раунд или завершает игру.
 */
public final class RoundService {

    private static final Logger LOG = Logger.getLogger(RoundService.class.getName());
    private static final RoundService INSTANCE = new RoundService();
    /** Пауза перед версией — успеть загрузить дубли и приготовиться. */
    static final long LEAD_MS = 2500;
    /** Пауза между версиями после конца сцены. */
    static final long GAP_MS = 1500;

    /** Состояние раунда, которого нет в базе: порядок версий и время их начала. */
    static final class Live {
        final int roundId;
        final String code;
        final int roomId;
        Round.Phase phase;
        List<Integer> order = new ArrayList<>();       // авторы версий в порядке показа (имена скрыты до итогов)
        int index = -1;
        long startAt;
        long versionMs;
        ScheduledFuture<?> next;

        Live(int roundId, String code, int roomId, Round.Phase phase) {
            this.roundId = roundId;
            this.code = code;
            this.roomId = roomId;
            this.phase = phase;
        }
    }

    private final Map<Integer, Live> live = new ConcurrentHashMap<>();
    private final RoundDAO roundDAO = new RoundDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final VoteDAO voteDAO = new VoteDAO();
    private final UserDAO userDAO = new UserDAO();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "voicelab-round-timer");
        t.setDaemon(true);
        return t;
    });

    private RoundService() {
    }

    public static RoundService get() {
        return INSTANCE;
    }

    // ======================== Переходы фаз ========================

    /** Запись закончена (все записали или ведущий нажал «Завершить запись») — начинается просмотр версий. */
    public void recordingDone(int roundId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (l.phase != Round.Phase.RECORDING) return;
            Round round = roundDAO.findById(roundId).get();
            Pack pack = packDAO.findById(round.getPackId(), 0).get();
            List<Take> takes = takeDAO.findByRound(roundId);
            // игрок без единого дубля в просмотр не попадает
            List<Integer> authors = roundDAO.findPlayers(roundId).keySet().stream()
                    .filter(u -> takes.stream().anyMatch(t -> t.getUserId() == u)).collect(Collectors.toList());
            Collections.shuffle(authors);
            l.order = authors;
            l.versionMs = Math.round(pack.getClipLength() * 1000);
            if (authors.size() < 2) {               // смотреть и выбирать не из чего — сразу итоги
                results(l);
                return;
            }
            l.phase = Round.Phase.REVIEW;
            l.index = -1;
            showNext(l);
        }
    }

    /** Следующая версия (по таймеру или по кнопке ведущего «Следующая версия»); после последней — голосование. */
    public void nextVersion(int roundId, Integer hostCheck) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (l.phase != Round.Phase.REVIEW) return;
            if (hostCheck != null) requireHost(l, hostCheck, "Пропустить версию может только ведущий");
            showNext(l);
        }
    }

    private void showNext(Live l) throws SQLException {
        if (l.next != null) l.next.cancel(false);
        l.index++;
        if (l.index >= l.order.size()) {
            l.phase = Round.Phase.VOTING;
            roundDAO.setPhase(l.roundId, Round.Phase.VOTING, null);
            broadcast(l);
            return;
        }
        l.startAt = System.currentTimeMillis() + (l.index == 0 ? LEAD_MS : GAP_MS);
        long endsAt = l.startAt + l.versionMs;
        roundDAO.setPhase(l.roundId, Round.Phase.REVIEW, LocalDateTime.ofInstant(Instant.ofEpochMilli(endsAt), ZoneId.systemDefault()));
        final int roundId = l.roundId, index = l.index;
        l.next = timer.schedule(() -> {
            try {
                Live cur = live.get(roundId);
                if (cur != null) synchronized (cur) { if (cur.phase == Round.Phase.REVIEW && cur.index == index) showNext(cur); }
            } catch (Exception e) {
                LOG.warning("[VoiceLab] Раунд " + roundId + ": " + e);
            }
        }, endsAt - System.currentTimeMillis() + 300, TimeUnit.MILLISECONDS);
        broadcast(l);
    }

    /** Голос за версию (номер в порядке показа, с 0). За свою — нельзя; голосовать могут участники лобби. */
    public void vote(int roundId, int voterId, int version) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (l.phase != Round.Phase.VOTING) throw new LobbyException("Голосование ещё не началось или уже закончилось");
            LobbyState lobby = LobbyManager.get().lobby(l.code).orElse(null);
            if (lobby == null || lobby.player(voterId) == null) throw new LobbyException("Голосовать могут только участники лобби");
            if (version < 0 || version >= l.order.size()) throw new LobbyException("Нет такой версии");
            int target = l.order.get(version);
            if (target == voterId) throw new LobbyException("За свою версию голосовать нельзя");
            try {
                voteDAO.vote(new Vote(roundId, voterId, target));
            } catch (IllegalArgumentException e) {
                throw new LobbyException(e.getMessage());
            }
            if (votedCount(l) >= requiredVoters(l).size()) results(l);
            else broadcast(l);
        }
    }

    /** Ведущий подводит итоги досрочно (кто-то не голосует). */
    public void endVoting(int roundId, int userId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (l.phase != Round.Phase.VOTING) throw new LobbyException("Сейчас не голосование");
            requireHost(l, userId, "Подвести итоги может только ведущий");
            results(l);
        }
    }

    /** Ведущий завершает запись досрочно (кто-то не успевает или ушёл). */
    public void endRecording(int roundId, int userId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (l.phase != Round.Phase.RECORDING) throw new LobbyException("Запись уже закончилась");
            requireHost(l, userId, "Завершить запись может только ведущий");
        }
        recordingDone(roundId);
    }

    private void results(Live l) throws SQLException {
        if (l.next != null) l.next.cancel(false);
        Round round = roundDAO.findById(l.roundId).get();
        Pack pack = packDAO.findById(round.getPackId(), 0).get();
        Map<Integer, Integer> players = roundDAO.findPlayers(l.roundId);
        RoundProgress progress = new RoundProgress(round, pack, players.keySet(), takeDAO.findByRound(l.roundId));
        Set<Integer> complete = progress.all().stream().filter(RoundProgress.PlayerProgress::isDone).map(p -> p.userId).collect(Collectors.toSet());
        for (ScoreService.Entry e : ScoreService.rank(l.order, voteDAO.countByTarget(l.roundId), complete)) {
            if (e.points > 0) roundDAO.addScore(l.roundId, e.userId, e.points);
        }
        l.phase = Round.Phase.RESULTS;
        roundDAO.setPhase(l.roundId, Round.Phase.RESULTS, null);
        broadcast(l);
    }

    /** Ведущий: «Следующий раунд» — все возвращаются в лобби выбрать пак; «Завершить игру» — лобби закрывается. */
    public void finish(int roundId, int userId, boolean gameOver) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (l.phase != Round.Phase.RESULTS) throw new LobbyException("Сначала подведите итоги раунда");
            requireHost(l, userId, "Следующий раунд начинает ведущий");
            l.phase = Round.Phase.FINISHED;
            roundDAO.setPhase(l.roundId, Round.Phase.FINISHED, null);
            LobbyState lobby = LobbyManager.get().lobby(l.code).orElse(null);
            if (gameOver) roomDAO.updateStatus(l.roomId, Room.Status.FINISHED);
            if (lobby != null) {
                lobby.backToLobby();
                LobbyManager.get().broadcast(lobby);
            }
            LobbyManager.get().broadcastEach(l.code, u -> "{\"type\":\"round\",\"roundId\":" + l.roundId
                    + ",\"phase\":\"FINISHED\",\"gameOver\":" + gameOver + "}");
            live.remove(l.roundId);
            if (gameOver) LobbyManager.get().forget(l.code);
        }
    }

    // ======================== Состояние для страниц ========================

    /** Состояние раунда для игрока (у каждого своё: какая версия — его, за кого он голосовал). */
    public String stateFor(int roundId, int userId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            return json(l, userId);
        }
    }

    private void broadcast(Live l) {
        LobbyManager.get().broadcastEach(l.code, u -> {
            try {
                return json(l, u);
            } catch (SQLException e) {
                return "{\"type\":\"error\",\"message\":\"Ошибка базы данных\"}";
            }
        });
    }

    private String json(Live l, int userId) throws SQLException {
        StringBuilder sb = new StringBuilder("{\"type\":\"round\",\"roundId\":").append(l.roundId)
                .append(",\"phase\":\"").append(l.phase).append("\",\"serverNow\":").append(System.currentTimeMillis())
                .append(",\"host\":").append(hostOf(l)).append(",\"versions\":").append(l.order.size())
                .append(",\"mine\":").append(l.order.indexOf(userId));
        if (l.phase == Round.Phase.REVIEW || l.phase == Round.Phase.VOTING) {
            // дубли всех версий — без имён авторов: студия заранее загружает следующую версию
            List<Take> takes = takeDAO.findByRound(l.roundId);
            sb.append(",\"index\":").append(l.index).append(",\"startAt\":").append(l.startAt)
                    .append(",\"versionMs\":").append(l.versionMs).append(",\"takes\":[");
            for (int i = 0; i < l.order.size(); i++) {
                int author = l.order.get(i);
                Integer latency = userDAO.findById(author).map(User::getLatencyMs).orElse(null);
                if (i > 0) sb.append(',');
                sb.append("{\"latencyMs\":").append(latency == null ? 0 : latency).append(",\"takes\":")
                        .append(takes.stream().filter(t -> t.getUserId() == author).map(t -> "{\"lineId\":" + t.getLineId()
                                + ",\"url\":" + JsonUtil.quote(t.getFileUrl()) + ",\"effect\":\"" + t.getEffect()
                                + "\",\"offsetMs\":" + t.getOffsetMs() + "}").collect(Collectors.joining(",", "[", "]")))
                        .append('}');
            }
            sb.append(']');
        }
        if (l.phase == Round.Phase.VOTING) {
            Optional<Integer> myTarget = Optional.of(voteDAO.findTarget(l.roundId, userId)).filter(t -> t > 0);
            sb.append(",\"myVote\":").append(myTarget.map(l.order::indexOf).orElse(-1))
                    .append(",\"voted\":").append(votedCount(l)).append(",\"voters\":").append(requiredVoters(l).size());
        }
        if (l.phase == Round.Phase.RESULTS) sb.append(",\"results\":").append(resultsJson(l));
        return sb.append('}').toString();
    }

    /** Итоги раунда и таблица лидеров лобби — для студии и страницы results.jsp. */
    public String resultsJson(int roundId) throws SQLException {
        return resultsJson(load(roundId));
    }

    private String resultsJson(Live l) throws SQLException {
        Map<Integer, Integer> votes = voteDAO.countByTarget(l.roundId);
        Map<Integer, Integer> scores = roundDAO.scores(l.roundId);
        List<Integer> order = l.order.isEmpty() ? new ArrayList<>(scores.keySet()) : l.order;
        Round round = roundDAO.findById(l.roundId).get();
        Pack pack = packDAO.findById(round.getPackId(), 0).get();
        RoundProgress progress = new RoundProgress(round, pack, scores.keySet(), takeDAO.findByRound(l.roundId));
        Set<Integer> complete = progress.all().stream().filter(RoundProgress.PlayerProgress::isDone).map(p -> p.userId).collect(Collectors.toSet());
        String podium = ScoreService.rank(order, votes, complete).stream().map(e -> "{" + person(e.userId)
                + ",\"place\":" + e.place + ",\"votes\":" + e.votes + ",\"points\":" + scores.getOrDefault(e.userId, 0)
                + ",\"complete\":" + e.complete + ",\"version\":" + (l.order.indexOf(e.userId) + 1) + "}").collect(Collectors.joining(","));
        String board = roundDAO.leaderboard(l.roomId).entrySet().stream().map(e -> "{" + person(e.getKey())
                + ",\"total\":" + e.getValue()[0] + ",\"rounds\":" + e.getValue()[1] + "}").collect(Collectors.joining(","));
        return "{\"podium\":[" + podium + "],\"leaderboard\":[" + board + "]}";
    }

    // ======================== Вспомогательные методы ========================

    /** Кто должен проголосовать: участники лобби, у которых есть хотя бы одна чужая версия. */
    private Set<Integer> requiredVoters(Live l) throws SQLException {
        LobbyState lobby = LobbyManager.get().lobby(l.code).orElse(null);
        Set<Integer> result = new HashSet<>();
        if (lobby == null) return result;
        for (int m : lobby.memberIds()) {
            if (l.order.stream().anyMatch(a -> a != m)) result.add(m);
        }
        return result;
    }

    private int votedCount(Live l) throws SQLException {
        int n = 0;
        for (int m : requiredVoters(l)) if (voteDAO.findTarget(l.roundId, m) > 0) n++;
        return n;
    }

    private int hostOf(Live l) throws SQLException {
        return LobbyManager.get().lobby(l.code).map(LobbyState::getHostId).orElse(0);
    }

    private void requireHost(Live l, int userId, String message) throws SQLException {
        if (hostOf(l) != userId) throw new LobbyException(message);
    }

    private String person(int userId) {
        try {
            User u = userDAO.findById(userId).orElse(null);
            return "\"id\":" + userId + ",\"name\":" + JsonUtil.quote(u == null ? "?" : u.getUsername())
                    + ",\"avatar\":" + JsonUtil.quote(u == null ? "mic" : u.getAvatarKey())
                    + ",\"color\":" + JsonUtil.quote(u == null ? "#5b9dff" : u.getColor());
        } catch (SQLException e) {
            return "\"id\":" + userId + ",\"name\":\"?\"";
        }
    }

    /** Раунд в памяти; после перезапуска сервера восстанавливается из базы (порядок версий — заново, по ID). */
    private Live load(int roundId) throws SQLException {
        Live l = live.get(roundId);
        if (l != null) return l;
        Round round = roundDAO.findById(roundId).orElseThrow(() -> new LobbyException("Раунд не найден"));
        Room room = roomDAO.findById(round.getRoomId()).orElseThrow(() -> new LobbyException("Лобби раунда не найдено"));
        Live fresh = new Live(roundId, room.getJoinCode(), room.getId(), round.getPhase());
        if (round.getPhase() != Round.Phase.RECORDING) {
            List<Take> takes = takeDAO.findByRound(roundId);
            fresh.order = roundDAO.findPlayers(roundId).keySet().stream()
                    .filter(u -> takes.stream().anyMatch(t -> t.getUserId() == u)).collect(Collectors.toList());
        }
        Live prev = live.putIfAbsent(roundId, fresh);
        return prev != null ? prev : fresh;
    }

    /** Для проверочной страницы: автор версии (на страницах имена скрыты до итогов). */
    public int authorOf(int roundId, int version) throws SQLException {
        return load(roundId).order.get(version);
    }

    /** Для проверочной страницы: забыть раунд в памяти. */
    public void forget(int roundId) {
        Live l = live.remove(roundId);
        if (l != null && l.next != null) l.next.cancel(false);
    }

    /** Останавливает таймер версий при остановке приложения. */
    @WebListener
    public static class Lifecycle implements ServletContextListener {
        @Override
        public void contextDestroyed(ServletContextEvent e) {
            get().timer.shutdownNow();
        }
    }

}
