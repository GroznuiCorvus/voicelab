package com.voicelab.controllers;

import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyException;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.RoundService;
import com.voicelab.models.Pack;
import com.voicelab.models.PackLine;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.RoundProgress;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.util.FileSignature;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.UploadStorage;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.io.InputStream;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;

/**
 * Дубли реплик из студии записи (день 15).
 *   POST /api/takes          — дубль одной реплики: roundId, lineId, durationMs, offsetMs, file (WebM/Opus из MediaRecorder)
 *   GET  /api/rounds/{id}    — ход записи: фаза раунда и кто сколько записал (студия опрашивает раз в 3 с)
 *   POST /api/latency        — задержка микрофона по калибровке хлопком (ms), сохраняется в профиле
 *   POST /api/takes/effect   — сменить эффект своего дубля без перезаписи: takeId, effect (день 16)
 * Проверки дубля: раунд в фазе записи, реплика досталась этому игроку, файл — WebM не больше 5 МБ, длительность
 * соответствует реплике. Повторная запись заменяет прежний дубль (одна запись на реплику), старый файл удаляется.
 * Таймера нет: когда все игроки записали все свои реплики, раунд переходит к просмотру версий, и запись закрывается.
 * «По ролям» (день 18): записать можно только текущую реплику очереди (RoundService.checkTurn), а запись
 * заканчивается, когда очередь пройдена, — ход передаёт сам игрок, поэтому allDone здесь не закрывает запись.
 */
@WebServlet(urlPatterns = {"/api/takes", "/api/takes/effect", "/api/rounds/*", "/api/latency"})
@MultipartConfig(fileSizeThreshold = 256 * 1024, maxFileSize = 5L * 1024 * 1024, maxRequestSize = 6L * 1024 * 1024)
public class TakeController extends HttpServlet {

    private static final Logger LOG = Logger.getLogger(TakeController.class.getName());
    /** Запись короче — это случайное нажатие, а не реплика. */
    static final int MIN_TAKE_MS = 300;
    /** Запас записи после конца реплики и до её начала (как в recorder.js) плюс погрешность браузера. */
    static final int SPARE_MS = 3000;
    static final int MAX_OFFSET_MS = 2000;
    static final int MAX_LATENCY_MS = 1000;

    private final RoundDAO roundDAO = new RoundDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final UserDAO userDAO = new UserDAO();

    // ======================== GET /api/rounds/{id} — ход записи ========================

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = AuthController.currentUser(req);
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        if (!"/api/rounds".equals(req.getServletPath()) || !path.matches("^/\\d{1,9}$")) {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Не найдено");
            return;
        }
        try {
            Optional<Round> round = roundDAO.findById(Integer.parseInt(path.substring(1)));
            if (!round.isPresent()) {
                error(resp, HttpServletResponse.SC_NOT_FOUND, "Раунд не найден");
                return;
            }
            Map<Integer, Integer> players = roundDAO.findPlayers(round.get().getId());
            if (!players.containsKey(user.getId()) && !inLobby(round.get(), user)) {
                error(resp, HttpServletResponse.SC_FORBIDDEN, "Вы не участвуете в этом раунде");
                return;
            }
            Pack pack = packDAO.findById(round.get().getPackId(), 0).orElseThrow(() -> new SQLException("нет пака раунда"));
            RoundProgress progress = new RoundProgress(round.get(), pack, players, takeDAO.findByRound(round.get().getId()));
            json(resp, "{\"phase\":\"" + round.get().getPhase() + "\",\"allDone\":" + progress.isAllDone()
                    + ",\"players\":" + progress.playersJson() + "}");
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    // ======================== POST ========================

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = AuthController.currentUser(req);
        try {
            if ("/api/latency".equals(req.getServletPath())) {
                saveLatency(req, resp, user);
            } else if ("/api/takes/effect".equals(req.getServletPath())) {
                changeEffect(req, resp, user);
            } else if ("/api/takes".equals(req.getServletPath())) {
                saveTake(req, resp, user);
            } else {
                error(resp, HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Только GET");
            }
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    private void saveTake(HttpServletRequest req, HttpServletResponse resp, User user)
            throws IOException, ServletException, SQLException {
        // ===== Файл: размер проверяется до остальных параметров — большой запрос Tomcat отклоняет по Content-Length =====
        Part part;
        try {
            part = req.getPart("file");
        } catch (IllegalStateException e) {
            error(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "Дубль больше " + UploadStorage.Kind.TAKE.maxMegabytes() + " МБ");
            return;
        }
        Integer roundId = id(req.getParameter("roundId"));
        Integer lineId = id(req.getParameter("lineId"));
        Integer duration = id(req.getParameter("durationMs"));
        Integer offset = id(req.getParameter("offsetMs"));
        Take.Effect effect = effect(req.getParameter("effect"));
        if (effect == null) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Неизвестный эффект голоса");
            return;
        }
        if (roundId == null || lineId == null || duration == null || part == null || part.getSize() == 0) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Нет дубля: нужны раунд, реплика, длительность и файл");
            return;
        }

        // ===== Раунд и роль =====
        Optional<Round> found = roundDAO.findById(roundId);
        if (!found.isPresent()) {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Раунд не найден");
            return;
        }
        Round round = found.get();
        Map<Integer, Integer> players = roundDAO.findPlayers(roundId);
        if (!players.containsKey(user.getId())) {
            error(resp, HttpServletResponse.SC_FORBIDDEN, "Вы не участвуете в записи этого раунда");
            return;
        }
        if (round.getPhase() != Round.Phase.RECORDING) {
            error(resp, HttpServletResponse.SC_CONFLICT, "Запись в этом раунде закончилась — все уже озвучили свои реплики");
            return;
        }
        Pack pack = packDAO.findById(round.getPackId(), 0).orElseThrow(() -> new SQLException("нет пака раунда"));
        PackLine line = pack.getLines().stream().filter(l -> l.getId() == lineId).findFirst().orElse(null);
        if (line == null) {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Такой реплики нет в паке раунда");
            return;
        }
        RoundProgress progress = new RoundProgress(round, pack, players, takeDAO.findByRound(roundId));
        if (!progress.of(user.getId()).lines.contains(lineId)) {
            error(resp, HttpServletResponse.SC_FORBIDDEN, "Эта реплика досталась другому игроку");
            return;
        }
        try {
            RoundService.get().checkTurn(roundId, user.getId(), lineId);   // «По ролям»: только реплика текущего хода
        } catch (LobbyException e) {
            error(resp, HttpServletResponse.SC_CONFLICT, e.getMessage());
            return;
        }

        // ===== Длительность и смещение: запись — от чуть раньше начала реплики до 0,3 с после конца =====
        int lineMs = (int) Math.round((line.getEndTime() - line.getStartTime()) * 1000);
        int off = offset == null ? 0 : offset;
        if (duration < MIN_TAKE_MS || duration > lineMs + SPARE_MS || off > MAX_OFFSET_MS) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Длительность дубля не подходит к реплике (" + lineMs / 1000.0 + " с)");
            return;
        }

        // ===== Тип файла: WebM по расширению, типу и сигнатуре =====
        UploadStorage.Kind kind = UploadStorage.Kind.TAKE;
        String ext = FileSignature.extension(part.getSubmittedFileName());
        String mime = part.getContentType() == null ? "" : part.getContentType().toLowerCase(Locale.ROOT);
        if (part.getSize() > kind.maxBytes) {
            error(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "Дубль больше " + kind.maxMegabytes() + " МБ");
            return;
        }
        byte[] head = new byte[FileSignature.HEAD_BYTES];
        int read;
        try (InputStream in = part.getInputStream()) {
            read = in.readNBytes(head, 0, head.length);
        }
        if (!kind.allows(ext) || !(mime.startsWith("audio/webm") || mime.startsWith("video/webm"))
                || !FileSignature.detect(head, read).filter("webm"::equals).isPresent()) {
            error(resp, HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, "Дубль должен быть записью WebM из студии");
            return;
        }

        // ===== Сохранение: повторная запись заменяет прежний дубль =====
        Optional<Take> previous = takeDAO.find(roundId, user.getId(), lineId);
        String url;
        try (InputStream in = part.getInputStream()) {
            url = UploadStorage.save(kind, ext, in);
        } finally {
            part.delete();
        }
        Take take = new Take(roundId, user.getId(), lineId, url, duration);
        take.setOffsetMs(off);
        take.setEffect(effect);
        int takeId = takeDAO.save(take);
        if (previous.isPresent() && !url.equals(previous.get().getFileUrl())) {
            try {
                UploadStorage.delete(previous.get().getFileUrl());
            } catch (IOException e) {
                LOG.warning("[VoiceLab] Не удалось удалить старый дубль " + previous.get().getFileUrl() + ": " + e);
            }
        }

        // ===== Все записали свои реплики — раунд переходит к просмотру версий; «По ролям» — дубль сразу слышат все =====
        progress = new RoundProgress(round, pack, players, takeDAO.findByRound(roundId));
        boolean joint = round.getGameMode() == Round.GameMode.CHARACTER;
        boolean allDone = !joint && progress.isAllDone();
        if (allDone) RoundService.get().recordingDone(roundId);
        if (joint) RoundService.get().takeSaved(roundId);
        RoundProgress.PlayerProgress mine = progress.of(user.getId());
        resp.setStatus(HttpServletResponse.SC_CREATED);
        json(resp, "{\"takeId\":" + takeId + ",\"effect\":\"" + effect + "\",\"url\":" + JsonUtil.quote(req.getContextPath() + url)
                + ",\"replaced\":" + previous.isPresent() + ",\"recorded\":" + mine.getRecordedCount() + ",\"total\":" + mine.getTotal()
                + ",\"allDone\":" + allDone + ",\"phase\":\"" + (allDone ? Round.Phase.REVIEW : round.getPhase()) + "\"}");
    }

    /** Смена эффекта своего дубля, пока идёт запись: файл не меняется, в takes — только название эффекта. */
    private void changeEffect(HttpServletRequest req, HttpServletResponse resp, User user) throws IOException, SQLException {
        Integer takeId = id(req.getParameter("takeId"));
        Take.Effect effect = effect(req.getParameter("effect"));
        Optional<Take> take = takeId == null ? Optional.empty() : takeDAO.findById(takeId);
        if (!take.isPresent()) {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Дубль не найден");
            return;
        }
        if (take.get().getUserId() != user.getId()) {
            error(resp, HttpServletResponse.SC_FORBIDDEN, "Это чужой дубль");
            return;
        }
        if (effect == null || req.getParameter("effect") == null) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Неизвестный эффект голоса");
            return;
        }
        Optional<Round> round = roundDAO.findById(take.get().getRoundId());
        if (!round.isPresent() || round.get().getPhase() != Round.Phase.RECORDING) {
            error(resp, HttpServletResponse.SC_CONFLICT, "Запись закончилась — эффект больше не изменить");
            return;
        }
        takeDAO.updateEffect(takeId, effect);
        json(resp, "{\"takeId\":" + takeId + ",\"effect\":\"" + effect + "\"}");
    }

    /** Эффект из запроса: пусто — без эффекта; неизвестное название — null. */
    private static Take.Effect effect(String value) {
        String v = Validator.clean(value);
        if (v.isEmpty()) return Take.Effect.NONE;
        try {
            return Take.Effect.valueOf(v);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Калибровка: задержка микрофона, мс (0–1000), — в профиль игрока и в сессию. */
    private void saveLatency(HttpServletRequest req, HttpServletResponse resp, User user) throws IOException, SQLException {
        Integer ms = id(req.getParameter("ms"));
        if (ms == null || ms > MAX_LATENCY_MS) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Задержка — от 0 до " + MAX_LATENCY_MS + " мс");
            return;
        }
        userDAO.updateLatency(user.getId(), ms);
        user.setLatencyMs(ms);
        json(resp, "{\"latencyMs\":" + ms + "}");
    }

    // ======================== Вспомогательные методы ========================

    /** Зритель этого лобби (смотрит ход записи, но не записывает). */
    private boolean inLobby(Round round, User user) throws SQLException {
        Optional<Room> room = roomDAO.findById(round.getRoomId());
        return room.isPresent() && LobbyManager.get().lobby(room.get().getJoinCode())
                .map(l -> l.player(user.getId()) != null).orElse(false);
    }

    private static Integer id(String value) {
        String v = Validator.clean(value);
        return v.matches("\\d{1,9}") ? Integer.valueOf(v) : null;
    }

    private static void error(HttpServletResponse resp, int status, String message) throws IOException {
        resp.setStatus(status);
        json(resp, "{\"error\":" + JsonUtil.quote(message) + "}");
    }

    private static void json(HttpServletResponse resp, String body) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(body);
    }
}
