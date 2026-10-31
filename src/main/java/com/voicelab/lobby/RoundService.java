package com.voicelab.lobby;

import com.voicelab.dao.DubDAO;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.dao.VoteDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.PackLine;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
 * Ход раунда на сервере. Фаза меняется только здесь; каждое изменение рассылается всем в лобби по WebSocket ({"type":"round",...}).
 * Параллельный режим (день 17): запись → просмотр версий → голосование → итоги.
 *  - Запись заканчивается, когда все записали свои реплики (TakeController), или по кнопке ведущего — таймера нет.
 *  - Просмотр: версии игроков хотя бы с одним дублем, в случайном порядке, автор скрыт. Сервер назначает момент
 *    начала каждой версии (startAt) — у всех она запускается одновременно; следующую ставит ScheduledExecutorService.
 *  - Голосование: один голос за версию, за себя нельзя; голосуют игроки и зрители. Заканчивается, когда проголосовали
 *    все, у кого есть за кого голосовать, или по кнопке ведущего — таймера нет.
 *  - Итоги: места и очки (ScoreService) записываются в round_players.score; ведущий начинает следующий раунд или завершает игру.
 * «По ролям» (день 18): запись по очереди → совместный просмотр одной общей озвучки с реакциями → итоги, без голосования.
 *  - Очередь — реплики пака по порядку (line_order) у персонажей, которым достался игрок; ход у того, чей персонаж говорит.
 *  - Игрок хода записывает реплику (может переписать) и передаёт ход кнопкой «Дальше»; таймера на реплику нет —
 *    застрявшую реплику ведущий пропускает, и она звучит оригиналом. Реплики вышедшего игрока пропускаются сами.
 *  - Начало записи игрока хода рассылается всем (turn.startAt): у остальных видео идёт вместе с ним, и они слышат
 *    уже записанные реплики партнёров.
 */
public final class RoundService {

    private static final Logger LOG = Logger.getLogger(RoundService.class.getName());
    private static final RoundService INSTANCE = new RoundService();
    /** Пауза перед версией — успеть загрузить дубли и приготовиться. */
    static final long LEAD_MS = 2500;
    /** Пауза между версиями после конца сцены. */
    static final long GAP_MS = 1500;
    /** Реакции на совместном просмотре (рисуются значками из icons.svg, не эмодзи — правило дизайна). */
    public static final List<String> REACTIONS = Arrays.asList("laugh", "fire", "clap", "heart", "wow");
    /** Не чаще одной реакции за 0,4 с от игрока. */
    static final long REACTION_INTERVAL_MS = 400;

    /** Состояние раунда, которого нет в базе: порядок версий, время их начала, очередь реплик «По ролям». */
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
        // ===== «По ролям» (день 18) =====
        boolean joint;                                  // одна общая озвучка, без голосования
        List<Integer> queue = new ArrayList<>();        // ID реплик по порядку диалога
        Map<Integer, Integer> owner = new HashMap<>();  // ID реплики → ID игрока, чей персонаж её говорит
        int turn;                                       // номер текущей реплики в очереди
        long turnStartAt;                               // когда игрок хода начал запись (0 — не записывает)
        Set<Integer> skipped = new HashSet<>();         // пропущенные реплики — звучат оригиналом
        Map<String, Integer> reactions = new LinkedHashMap<>();
        Map<Integer, Long> lastReaction = new HashMap<>();

        Live(int roundId, String code, int roomId, Round.Phase phase) {
            this.roundId = roundId;
            this.code = code;
            this.roomId = roomId;
            this.phase = phase;
        }

        Integer currentLine() { return turn < queue.size() ? queue.get(turn) : null; }
    }

    private final Map<Integer, Live> live = new ConcurrentHashMap<>();
    private final RoundDAO roundDAO = new RoundDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final VoteDAO voteDAO = new VoteDAO();
    private final UserDAO userDAO = new UserDAO();
    private final DubDAO dubDAO = new DubDAO();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "voicelab-round-timer");
        t.setDaemon(true);
        return t;
    });

    private RoundService() {
    }

    /** Единственный экземпляр на приложение. */
    public static RoundService get() {
        return INSTANCE;
    }

    // ======================== Переходы фаз ========================

    /** Запись закончена (все записали, очередь пройдена или ведущий нажал «Завершить запись») — начинается просмотр. */
    public void recordingDone(int roundId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (l.phase != Round.Phase.RECORDING) return;
            Round round = roundDAO.findById(roundId).get();
            Pack pack = packDAO.findById(round.getPackId(), 0).get();
            List<Take> takes = jointTakes(l, takeDAO.findByRound(roundId));
            // игрок без единого дубля в просмотр не попадает
            List<Integer> authors = roundDAO.findPlayers(roundId).keySet().stream()
                    .filter(u -> takes.stream().anyMatch(t -> t.getUserId() == u)).collect(Collectors.toList());
            Collections.shuffle(authors);
            l.order = authors;
            l.versionMs = Math.round(pack.getClipLength() * 1000);
            l.turnStartAt = 0;
            // смотреть и выбирать не из чего — сразу итоги; «По ролям» смотрят общую озвучку, если в ней есть хоть один дубль
            if (l.joint ? authors.isEmpty() : authors.size() < 2) {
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
        if (l.index >= versions(l)) {
            if (l.joint) {                          // «По ролям» — без голосования, сразу итоги
                results(l);
                return;
            }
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
            if (l.joint) throw new LobbyException("В режиме «По ролям» голосования нет — озвучка общая");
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
        RoundProgress progress = new RoundProgress(round, pack, players, takeDAO.findByRound(l.roundId));
        Set<Integer> complete = progress.all().stream().filter(RoundProgress.PlayerProgress::isDone).map(p -> p.userId).collect(Collectors.toSet());
        // «По ролям» голосов нет — очко получает каждый, кто озвучил все реплики своего персонажа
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

    // ======================== «По ролям»: запись по очереди (день 18) ========================

    /**
     * Можно ли игроку записать (или переписать) эту реплику: только текущую в очереди и только своему персонажу.
     * Вызывается TakeController до сохранения дубля. В параллельном режиме ограничений очереди нет.
     */
    public void checkTurn(int roundId, int userId, int lineId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (!l.joint) return;
            Integer cur = l.currentLine();
            if (l.phase != Round.Phase.RECORDING || cur == null) throw new LobbyException("Запись в этом раунде закончилась");
            if (cur != lineId) {
                int at = l.queue.indexOf(lineId);
                throw new LobbyException(at >= 0 && at < l.turn ? "Ход уже перешёл дальше — эту реплику больше не переписать"
                        : "Сейчас очередь другой реплики");
            }
            if (l.owner.get(cur) != userId) throw new LobbyException("Сейчас говорит персонаж другого игрока");
        }
    }

    /** Игрок хода начал запись: у остальных видео пойдёт вместе с ним. */
    public void turnStarted(int roundId, int userId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            requireTurn(l, userId, "Сейчас не ваша реплика");
            l.turnStartAt = System.currentTimeMillis();
            broadcast(l);
        }
    }

    /** Дубль текущей реплики сохранён (TakeController): все сразу получают его, ход пока у того же игрока. */
    public void takeSaved(int roundId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (!l.joint) return;
            l.turnStartAt = 0;
            broadcast(l);
        }
    }

    /** Игрок хода передаёт ход дальше («Дальше») — после этого свою реплику он уже не перепишет. */
    public void passTurn(int roundId, int userId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            requireTurn(l, userId, "Передать ход может только тот, чья сейчас реплика");
            if (!takeDAO.find(roundId, userId, l.currentLine()).isPresent()) {
                throw new LobbyException("Сначала запишите реплику — или попросите ведущего её пропустить");
            }
            l.turn++;
            advance(l);
        }
    }

    /** Ведущий пропускает текущую реплику — она звучит оригинальным голосом. */
    public void skipLine(int roundId, int userId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (!l.joint || l.phase != Round.Phase.RECORDING || l.currentLine() == null) throw new LobbyException("Сейчас нечего пропускать");
            requireHost(l, userId, "Пропустить реплику может только ведущий");
            l.skipped.add(l.currentLine());
            advance(l);
        }
    }

    /**
     * Состав лобби изменился (игрок вышел, исключён или не вернулся за 60 с): его ещё не записанные реплики пропускаются
     * и звучат оригиналом — раунд не останавливается.
     */
    public void membersChanged(int roundId) {
        if (roundId == 0) return;
        try {
            Live l = load(roundId);
            synchronized (l) {
                LobbyState lobby = LobbyManager.get().lobby(l.code).orElse(null);
                List<Integer> members = lobby == null ? Collections.emptyList() : lobby.memberIds();
                if (l.joint && l.phase == Round.Phase.RECORDING) {
                    for (int i = l.turn; i < l.queue.size(); i++) {
                        if (!members.contains(l.owner.get(l.queue.get(i)))) l.skipped.add(l.queue.get(i));
                    }
                    advance(l);
                } else if (l.phase == Round.Phase.RECORDING) {
                    // параллельный режим (день 22): ушедший игрок больше не держит запись — ждём только оставшихся
                    // раунд или пак могли удалить, пока лобби открыто (удаление пака удаляет и его раунды) — ждать нечего
                    Round round = roundDAO.findById(roundId).orElse(null);
                    Pack pack = round == null ? null : packDAO.findById(round.getPackId(), 0).orElse(null);
                    if (pack == null) return;
                    Map<Integer, Integer> present = new HashMap<>(roundDAO.findPlayers(roundId));
                    present.keySet().retainAll(members);
                    if (!present.isEmpty() && new RoundProgress(round, pack, present, takeDAO.findByRound(roundId)).isAllDone()) {
                        recordingDone(roundId);
                    }
                } else if (l.phase == Round.Phase.VOTING && votedCount(l) >= requiredVoters(l).size()) {
                    results(l);          // ушёл последний, кто не голосовал (день 22) — итоги сразу
                }
            }
        } catch (SQLException | LobbyException e) {
            LOG.warning("[VoiceLab] Раунд " + roundId + ": " + e);
        }
    }

    /** Ход переходит к следующей не пропущенной реплике; очередь пройдена — запись закончена. */
    private void advance(Live l) throws SQLException {
        while (l.turn < l.queue.size() && l.skipped.contains(l.queue.get(l.turn))) l.turn++;
        l.turnStartAt = 0;
        if (l.currentLine() == null) recordingDone(l.roundId);
        else broadcast(l);
    }

    private void requireTurn(Live l, int userId, String message) {
        if (!l.joint || l.phase != Round.Phase.RECORDING || l.currentLine() == null) throw new LobbyException("Сейчас не запись по очереди");
        if (l.owner.get(l.currentLine()) != userId) throw new LobbyException(message);
    }

    /** Дубли общей озвучки: только реплики очереди их владельцев, кроме пропущенных (в параллельном режиме — все). */
    private static List<Take> jointTakes(Live l, List<Take> takes) {
        if (!l.joint) return takes;
        return takes.stream().filter(t -> l.queue.contains(t.getLineId()) && !l.skipped.contains(t.getLineId())
                && Integer.valueOf(t.getUserId()).equals(l.owner.get(t.getLineId()))).collect(Collectors.toList());
    }

    // ======================== Реакции на совместном просмотре (день 18) ========================

    /** Реакция зрителя или игрока: всем приходит {"type":"reaction"}, счётчик — в итогах. */
    public void react(int roundId, int userId, String kind) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            if (l.phase != Round.Phase.REVIEW && l.phase != Round.Phase.RESULTS) throw new LobbyException("Реакции — во время просмотра");
            if (!REACTIONS.contains(kind)) throw new LobbyException("Неизвестная реакция");
            LobbyState lobby = LobbyManager.get().lobby(l.code).orElse(null);
            if (lobby == null || lobby.player(userId) == null) throw new LobbyException("Реагировать могут только участники лобби");
            long now = System.currentTimeMillis();
            Long last = l.lastReaction.get(userId);
            if (last != null && now - last < REACTION_INTERVAL_MS) throw new LobbyException("Не так быстро");
            l.lastReaction.put(userId, now);
            l.reactions.merge(kind, 1, Integer::sum);
            String json = "{\"type\":\"reaction\",\"roundId\":" + roundId + ",\"kind\":\"" + kind + "\","
                    + person(userId) + ",\"count\":" + l.reactions.get(kind) + "}";
            LobbyManager.get().broadcastEach(l.code, u -> json);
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
                .append(",\"host\":").append(hostOf(l)).append(",\"joint\":").append(l.joint)
                .append(",\"versions\":").append(versions(l))
                .append(",\"mine\":").append(l.joint ? (l.order.contains(userId) ? 0 : -1) : l.order.indexOf(userId));
        if (l.joint && l.phase == Round.Phase.RECORDING) {
            Integer cur = l.currentLine();
            List<Take> takes = jointTakes(l, takeDAO.findByRound(l.roundId));
            sb.append(",\"turn\":{\"index\":").append(l.turn).append(",\"total\":").append(l.queue.size())
                    .append(",\"lineId\":").append(cur).append(",\"player\":").append(cur == null ? null : l.owner.get(cur))
                    .append(",\"startAt\":").append(l.turnStartAt)
                    .append(",\"recorded\":").append(cur != null && takes.stream().anyMatch(t -> t.getLineId() == cur)).append('}')
                    .append(",\"queue\":").append(queueJson(l, takes)).append(",\"dub\":").append(versionJson(takes));
        }
        if (l.phase == Round.Phase.REVIEW || l.phase == Round.Phase.VOTING) {
            // дубли всех версий — без имён авторов: студия заранее загружает следующую версию
            List<Take> takes = takeDAO.findByRound(l.roundId);
            sb.append(",\"index\":").append(l.index).append(",\"startAt\":").append(l.startAt)
                    .append(",\"versionMs\":").append(l.versionMs).append(",\"takes\":[");
            if (l.joint) {
                sb.append(versionJson(jointTakes(l, takes)));       // одна общая озвучка: дубли всех игроков
            } else {
                for (int i = 0; i < l.order.size(); i++) {
                    int author = l.order.get(i);
                    if (i > 0) sb.append(',');
                    sb.append(versionJson(takes.stream().filter(t -> t.getUserId() == author).collect(Collectors.toList())));
                }
            }
            sb.append(']');
        }
        if (l.phase == Round.Phase.VOTING) {
            Optional<Integer> myTarget = Optional.of(voteDAO.findTarget(l.roundId, userId)).filter(t -> t > 0);
            sb.append(",\"myVote\":").append(myTarget.map(l.order::indexOf).orElse(-1))
                    .append(",\"voted\":").append(votedCount(l)).append(",\"voters\":").append(requiredVoters(l).size());
        }
        if (l.phase == Round.Phase.RESULTS) {
            sb.append(",\"results\":").append(resultsJson(l));
            if (l.joint) sb.append(",\"saved\":").append(dubDAO.isSaved(userId, l.roundId));
        }
        return sb.append('}').toString();
    }

    /** Версия для просмотра: дубли с задержкой микрофона автора (у общей озвучки авторы разные). */
    private String versionJson(List<Take> takes) throws SQLException {
        Map<Integer, Integer> latency = new HashMap<>();
        StringBuilder sb = new StringBuilder("{\"latencyMs\":0,\"takes\":[");
        for (int i = 0; i < takes.size(); i++) {
            Take t = takes.get(i);
            if (!latency.containsKey(t.getUserId())) {
                Integer ms = userDAO.findById(t.getUserId()).map(User::getLatencyMs).orElse(null);
                latency.put(t.getUserId(), ms == null ? 0 : ms);
            }
            if (i > 0) sb.append(',');
            sb.append("{\"lineId\":").append(t.getLineId()).append(",\"url\":").append(JsonUtil.quote(t.getFileUrl()))
                    .append(",\"effect\":\"").append(t.getEffect()).append("\",\"offsetMs\":").append(t.getOffsetMs())
                    .append(",\"latencyMs\":").append(latency.get(t.getUserId())).append('}');
        }
        return sb.append("]}").toString();
    }

    /** Очередь реплик для студии: чья реплика и что с ней (записана, пропущена, сейчас, впереди). */
    private static String queueJson(Live l, List<Take> takes) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < l.queue.size(); i++) {
            int line = l.queue.get(i);
            String status = l.skipped.contains(line) ? "skipped" : i == l.turn ? "current"
                    : i < l.turn ? (takes.stream().anyMatch(t -> t.getLineId() == line) ? "done" : "skipped") : "waiting";
            if (i > 0) sb.append(',');
            sb.append("{\"lineId\":").append(line).append(",\"player\":").append(l.owner.get(line))
                    .append(",\"status\":\"").append(status).append("\"}");
        }
        return sb.append(']').toString();
    }

    /** Общая озвучка «По ролям» для пересмотра на странице итогов: {"latencyMs":0,"takes":[...]}. */
    public String dubJson(int roundId) throws SQLException {
        Live l = load(roundId);
        synchronized (l) {
            return versionJson(jointTakes(l, takeDAO.findByRound(roundId)));
        }
    }

    /**
     * Что сводить в файл (день 19): общая озвучка «По ролям» (userId = null) или версия одного игрока в параллельном режиме.
     * Тот же формат, что у просмотра: {"latencyMs":0,"takes":[{lineId,url,effect,offsetMs,latencyMs}]}.
     */
    public String exportJson(int roundId, Integer userId) throws SQLException {
        return userId == null ? dubJson(roundId) : versionJson(takeDAO.findByPlayer(roundId, userId));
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
        Map<Integer, Integer> players = roundDAO.findPlayers(l.roundId);
        List<Take> takes = takeDAO.findByRound(l.roundId);
        RoundProgress progress = new RoundProgress(round, pack, players, takes);
        Set<Integer> complete = progress.all().stream().filter(RoundProgress.PlayerProgress::isDone).map(p -> p.userId).collect(Collectors.toSet());
        String podium = ScoreService.rank(order, votes, complete).stream().map(e -> "{" + person(e.userId)
                + ",\"place\":" + e.place + ",\"votes\":" + e.votes + ",\"points\":" + scores.getOrDefault(e.userId, 0)
                + ",\"complete\":" + e.complete + ",\"version\":" + (l.order.indexOf(e.userId) + 1) + "}").collect(Collectors.joining(","));
        String board = roundDAO.leaderboard(l.roomId).entrySet().stream().map(e -> "{" + person(e.getKey())
                + ",\"total\":" + e.getValue()[0] + ",\"rounds\":" + e.getValue()[1] + "}").collect(Collectors.joining(","));
        StringBuilder sb = new StringBuilder("{\"podium\":[").append(podium).append("],\"leaderboard\":[").append(board).append(']');
        if (l.joint) {
            // кто кого озвучивал: персонаж без игрока звучал оригиналом
            Map<Integer, Integer> byCharacter = new HashMap<>();
            players.forEach((u, c) -> { if (c != null) byCharacter.put(c, u); });
            List<Take> dub = jointTakes(l, takes);
            sb.append(",\"cast\":[");
            List<PackCharacter> chars = pack.getCharacters();
            for (int i = 0; i < chars.size(); i++) {
                PackCharacter c = chars.get(i);
                Integer u = byCharacter.get(c.getId());
                Set<Integer> ids = pack.getLines().stream().filter(n -> n.getCharacterId() == c.getId()).map(PackLine::getId).collect(Collectors.toSet());
                long voiced = dub.stream().filter(t -> ids.contains(t.getLineId())).count();
                if (i > 0) sb.append(',');
                sb.append("{\"character\":").append(JsonUtil.quote(c.getName())).append(",\"color\":").append(JsonUtil.quote(c.getColor()))
                        .append(",\"lines\":").append(ids.size()).append(",\"voiced\":").append(voiced)
                        .append(",\"player\":").append(u == null ? "null" : "{" + person(u) + "}").append('}');
            }
            sb.append("],\"reactions\":{").append(l.reactions.entrySet().stream().map(e -> "\"" + e.getKey() + "\":" + e.getValue())
                    .collect(Collectors.joining(","))).append('}');
            sb.append(",\"dub\":").append(versionJson(dub));
        }
        return sb.append('}').toString();
    }

    // ======================== Вспомогательные методы ========================

    private static int versions(Live l) {
        return l.joint ? (l.order.isEmpty() ? 0 : 1) : l.order.size();
    }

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

    /**
     * Раунд в памяти; после перезапуска сервера восстанавливается из базы (порядок версий — заново, по ID).
     * «По ролям»: очередь — заново по паку и ролям из round_players, ход — у первой реплики без дубля.
     */
    private Live load(int roundId) throws SQLException {
        Live l = live.get(roundId);
        if (l != null) return l;
        Round round = roundDAO.findById(roundId).orElseThrow(() -> new LobbyException("Раунд не найден"));
        Room room = roomDAO.findById(round.getRoomId()).orElseThrow(() -> new LobbyException("Лобби раунда не найдено"));
        Live fresh = new Live(roundId, room.getJoinCode(), room.getId(), round.getPhase());
        List<Take> takes = takeDAO.findByRound(roundId);
        Map<Integer, Integer> players = roundDAO.findPlayers(roundId);
        if (round.getGameMode() == Round.GameMode.CHARACTER) {
            fresh.joint = true;
            Map<Integer, Integer> byCharacter = new HashMap<>();
            players.forEach((u, c) -> { if (c != null) byCharacter.put(c, u); });
            for (PackLine line : packDAO.findById(round.getPackId(), 0).map(Pack::getLines).orElse(Collections.emptyList())) {
                Integer u = byCharacter.get(line.getCharacterId());
                if (u == null) continue;                   // персонаж без игрока — звучит оригиналом
                fresh.queue.add(line.getId());
                fresh.owner.put(line.getId(), u);
            }
            while (fresh.turn < fresh.queue.size()) {
                int line = fresh.queue.get(fresh.turn);
                if (takes.stream().noneMatch(t -> t.getLineId() == line && t.getUserId() == fresh.owner.get(line))) break;
                fresh.turn++;
            }
        }
        if (round.getPhase() != Round.Phase.RECORDING) {
            List<Take> shown = jointTakes(fresh, takes);
            fresh.order = players.keySet().stream()
                    .filter(u -> shown.stream().anyMatch(t -> t.getUserId() == u)).collect(Collectors.toList());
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
