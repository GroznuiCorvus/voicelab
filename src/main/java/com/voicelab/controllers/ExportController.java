package com.voicelab.controllers;

import com.voicelab.dao.ExportDAO;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.Export;
import com.voicelab.models.Notification;
import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.Round;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.service.NotificationService;
import com.voicelab.util.FileSignature;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.UploadStorage;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;

/**
 * Готовые озвучки (день 19): приём файла, сведённого в браузере (export.js), хранение, скачивание, просмотр и «Поделиться».
 *   POST /api/exports                — multipart: roundId, format=WAV|MP3|WEBM, durationMs, file
 *   GET  /api/exports                — мои файлы и лимит (JSON)
 *   GET  /api/exports/{id}/file      — сам файл с поддержкой перемотки; ?download=1 — скачать; ?key= — по ссылке без входа
 *   GET  /api/exports/{id}/video     — видео пака для просмотра звуковой озвучки (только свой клип, не YouTube)
 *   POST /api/exports/{id}/delete    — удалить (владелец или администратор)
 *   POST /api/exports/{id}/share     — ссылка «Поделиться» со случайным ключом (владелец)
 *   POST /api/exports/{id}/public    — public=true|false: показывать в галерее на главной (владелец)
 *   POST /api/exports/{id}/like      — liked=true|false (кто может смотреть, кроме владельца)
 *   GET  /replay/{id}                — страница просмотра replay.jsp; GET /replay/s/{ключ} — она же без входа
 * Сохранить файл может игрок раунда, когда раунд дошёл до итогов: в режиме «По ролям» — общую озвучку,
 * в параллельном — только свою версию. У одного пользователя — не больше 20 файлов.
 */
@WebServlet(urlPatterns = {"/api/exports", "/api/exports/*", "/replay/*"})
@MultipartConfig(fileSizeThreshold = 1024 * 1024, maxFileSize = 60L * 1024 * 1024, maxRequestSize = 61L * 1024 * 1024)
public class ExportController extends HttpServlet {

    private static final Logger LOG = Logger.getLogger(ExportController.class.getName());
    private static final String REPLAY_JSP = "/WEB-INF/views/replay.jsp";
    private static final Pattern FILE = Pattern.compile("^/(\\d{1,9})/(file|video)$");
    private static final Pattern ACTION = Pattern.compile("^/(\\d{1,9})/(delete|share|public|like)$");
    private static final Pattern REPLAY_ID = Pattern.compile("^/(\\d{1,9})$");
    private static final Pattern REPLAY_KEY = Pattern.compile("^/s/([A-Za-z0-9_-]{24})$");
    private static final int SPARE_MS = 2000;           // файл может быть чуть длиннее сцены: хвост эха и компрессора
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ExportDAO exportDAO = new ExportDAO();
    private final RoundDAO roundDAO = new RoundDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final UserDAO userDAO = new UserDAO();

    // ======================== GET ========================

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = AuthController.currentUser(req);
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            if ("/replay".equals(req.getServletPath())) {
                replay(req, resp, user, path);
                return;
            }
            Matcher file = FILE.matcher(path);
            if (file.matches()) {
                Optional<Export> e = accessible(req, user, Integer.parseInt(file.group(1)));
                if (!e.isPresent()) {
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Файл не найден");
                    return;
                }
                if ("file".equals(file.group(2))) sendFile(req, resp, e.get());
                else sendPackVideo(req, resp, e.get());
                return;
            }
            if (!path.isEmpty()) {
                error(resp, HttpServletResponse.SC_NOT_FOUND, "Нет такого адреса");
                return;
            }
            if (user == null) {
                error(resp, HttpServletResponse.SC_UNAUTHORIZED, "Войдите, чтобы увидеть свои файлы");
                return;
            }
            String items = exportDAO.findByUser(user.getId()).stream().map(x -> toJson(req, x)).collect(Collectors.joining(","));
            json(resp, "{\"count\":" + exportDAO.countByUser(user.getId()) + ",\"limit\":" + Export.LIMIT_PER_USER + ",\"items\":[" + items + "]}");
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    /** Озвучка, если её можно смотреть: по правам вошедшего или по ключу ссылки ?key= (без входа). */
    private Optional<Export> accessible(HttpServletRequest req, User user, int id) throws SQLException {
        Optional<Export> e = exportDAO.findById(id, user == null ? 0 : user.getId());
        if (!e.isPresent()) return e;
        return canView(e.get(), user) || keyMatches(e.get(), req.getParameter("key")) ? e : Optional.empty();
    }

    /** Смотреть могут владелец, участники раунда и администратор; все вошедшие — если файл показан в галерее. */
    private boolean canView(Export e, User user) throws SQLException {
        if (user == null) return false;
        return e.isOwnedBy(user) || user.isAdmin() || e.isPublicInGallery()
                || roundDAO.findPlayers(e.getRoundId()).containsKey(user.getId());
    }

    /** Сравнение ключа за постоянное время — по времени ответа ключ не подобрать. */
    private static boolean keyMatches(Export e, String key) {
        return key != null && e.getShareKey() != null
                && MessageDigest.isEqual(e.getShareKey().getBytes(StandardCharsets.US_ASCII), key.getBytes(StandardCharsets.US_ASCII));
    }

    private void sendFile(HttpServletRequest req, HttpServletResponse resp, Export e) throws IOException {
        Optional<Path> file = UploadStorage.resolve(e.getFileUrl());
        if (!file.isPresent()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Файл озвучки пропал с диска");
            return;
        }
        if (req.getParameter("download") != null) {
            resp.setHeader("Content-Disposition", "attachment; filename=\"" + e.getDownloadName() + "\"");
        }
        MediaServlet.send(req, resp, file.get());
    }

    /** У звуковой озвучки своего клипа на странице просмотра идёт видео пака без звука — его тоже можно открыть по ключу. */
    private void sendPackVideo(HttpServletRequest req, HttpServletResponse resp, Export e) throws IOException, SQLException {
        Optional<Pack> pack = packDAO.findById(e.getPackId(), 0);
        Optional<Path> file = pack.isPresent() && !pack.get().isYoutube() ? UploadStorage.resolve(pack.get().getVideoUrl()) : Optional.empty();
        if (!file.isPresent()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "У этой озвучки нет своего видео");
            return;
        }
        MediaServlet.send(req, resp, file.get());
    }

    // ======================== Страница просмотра ========================

    private void replay(HttpServletRequest req, HttpServletResponse resp, User user, String path)
            throws IOException, ServletException, SQLException {
        Matcher byKey = REPLAY_KEY.matcher(path);
        Matcher byId = REPLAY_ID.matcher(path);
        Optional<Export> found;
        boolean shared = byKey.matches();
        if (shared) {
            found = exportDAO.findByShareKey(byKey.group(1));
            if (found.isPresent() && user != null) found = exportDAO.findById(found.get().getId(), user.getId());   // для отметки лайка
        } else if (byId.matches()) {
            if (user == null) {
                resp.sendRedirect(req.getContextPath() + "/login?redirect="
                        + URLEncoder.encode("/replay" + path, StandardCharsets.UTF_8.name()));
                return;
            }
            found = exportDAO.findById(Integer.parseInt(byId.group(1)), user.getId());
            if (found.isPresent() && !canView(found.get(), user)) {
                resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Эту озвучку владелец не показывал: попросите у него ссылку");
                return;
            }
        } else {
            found = Optional.empty();
        }
        Optional<Pack> pack = found.isPresent() ? packDAO.findById(found.get().getPackId(), 0) : Optional.empty();
        if (!found.isPresent() || !pack.isPresent()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Озвучка не найдена — возможно, её удалили");
            return;
        }
        Export e = found.get();
        Pack p = pack.get();
        String key = shared ? "?key=" + e.getShareKey() : "";
        String ctx = req.getContextPath();

        req.setAttribute("export", e);
        req.setAttribute("pack", p);
        req.setAttribute("cast", cast(e, p));
        req.setAttribute("shared", shared);
        req.setAttribute("canManage", e.isOwnedBy(user));
        req.setAttribute("canLike", user != null && !e.isOwnedBy(user));
        req.setAttribute("fileUrl", ctx + "/api/exports/" + e.getId() + "/file" + key);
        req.setAttribute("downloadUrl", ctx + "/api/exports/" + e.getId() + "/file" + (shared ? key + "&" : "?") + "download=1");
        req.setAttribute("shareUrl", e.getShareKey() == null ? null : shareUrl(req, e));
        req.setAttribute("replayJson", "{\"id\":" + e.getId() + ",\"kind\":\"" + e.getKind() + "\""
                + ",\"file\":" + JsonUtil.quote(ctx + "/api/exports/" + e.getId() + "/file" + key)
                + ",\"youtube\":" + JsonUtil.quote(p.isYoutube() ? p.getVideoUrl() : null)
                + ",\"video\":" + JsonUtil.quote(p.isYoutube() || e.isVideo() ? null : ctx + "/api/exports/" + e.getId() + "/video" + key)
                + ",\"clipStart\":" + p.getClipStart() + ",\"clipEnd\":" + p.getClipEnd()
                + ",\"duck\":" + duckJson(e, p) + ",\"duckLevel\":" + (p.getBackgroundUrl() != null ? 0 : 0.1) + "}");
        resp.setHeader("Cache-Control", "no-store");
        req.getRequestDispatcher(REPLAY_JSP).forward(req, resp);
    }

    /** Кто кого озвучивал: «По ролям» — игрок каждого персонажа (свободная роль — оригинал), параллельно — автор версии. */
    private List<Map<String, Object>> cast(Export e, Pack p) throws SQLException {
        Map<Integer, String> byCharacter = new HashMap<>();
        if (e.isJoint()) {
            Map<Integer, Integer> players = roundDAO.findPlayers(e.getRoundId());
            for (Map.Entry<Integer, Integer> pl : players.entrySet()) {
                if (pl.getValue() == null) continue;
                byCharacter.put(pl.getValue(), userDAO.findById(pl.getKey()).map(User::getUsername).orElse("игрок"));
            }
        }
        List<Map<String, Object>> cast = new ArrayList<>();
        for (PackCharacter c : p.getCharacters()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("character", c.getName());
            row.put("color", c.getColor());
            row.put("player", e.isJoint() ? byCharacter.get(c.getId()) : e.getVersionName());
            cast.add(row);
        }
        return cast;
    }

    /**
     * Реплики, на которых звучит голос игрока: [[начало, конец], …] от начала фрагмента.
     * Для пака с YouTube оригинальный звук в файл не попадает — на просмотре ролик приглушается на этих репликах, как в игре.
     */
    private String duckJson(Export e, Pack p) throws SQLException {
        List<Take> takes = e.isJoint() ? takeDAO.findByRound(e.getRoundId()) : takeDAO.findByPlayer(e.getRoundId(), e.getVersionOf());
        Set<Integer> voiced = takes.stream().map(Take::getLineId).collect(Collectors.toSet());
        return p.getLines().stream().filter(l -> voiced.contains(l.getId()))
                .map(l -> "[" + l.getStartTime() + "," + l.getEndTime() + "]").collect(Collectors.joining(",", "[", "]"));
    }

    private static String shareUrl(HttpServletRequest req, Export e) {
        String port = (req.getServerPort() == 80 && "http".equals(req.getScheme())) || (req.getServerPort() == 443 && "https".equals(req.getScheme()))
                ? "" : ":" + req.getServerPort();
        return req.getScheme() + "://" + req.getServerName() + port + req.getContextPath() + "/replay/s/" + e.getShareKey();
    }

    // ======================== POST ========================

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = AuthController.currentUser(req);
        if (user == null) {
            error(resp, HttpServletResponse.SC_UNAUTHORIZED, "Войдите, чтобы сохранять озвучки");
            return;
        }
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            if ("/replay".equals(req.getServletPath())) {
                error(resp, HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Только GET");
            } else if (path.isEmpty()) {
                upload(req, resp, user);
            } else {
                action(req, resp, user, path);
            }
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    private void upload(HttpServletRequest req, HttpServletResponse resp, User user) throws IOException, ServletException, SQLException {
        // ===== Файл: размер проверяется первым — большой запрос Tomcat отклоняет по Content-Length =====
        UploadStorage.Kind kind = UploadStorage.Kind.EXPORT;
        Part part;
        try {
            part = req.getPart("file");
        } catch (IllegalStateException e) {
            error(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "Файл больше " + kind.maxMegabytes() + " МБ");
            return;
        }
        Integer roundId = id(req.getParameter("roundId"));
        Integer duration = id(req.getParameter("durationMs"));
        Export.Format format = format(req.getParameter("format"));
        if (roundId == null || duration == null || format == null || part == null || part.getSize() == 0) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Нужны раунд, формат WAV, MP3 или WEBM, длительность и файл");
            return;
        }

        // ===== Раунд: свой, с итогами =====
        Optional<Round> found = roundDAO.findById(roundId);
        if (!found.isPresent()) {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Раунд не найден");
            return;
        }
        Round round = found.get();
        if (!roundDAO.findPlayers(roundId).containsKey(user.getId())) {
            error(resp, HttpServletResponse.SC_FORBIDDEN, "Сохранить озвучку могут игроки, которые её записывали");
            return;
        }
        if (round.getPhase() != Round.Phase.RESULTS && round.getPhase() != Round.Phase.FINISHED) {
            error(resp, HttpServletResponse.SC_CONFLICT, "Озвучка ещё не готова — раунд идёт");
            return;
        }
        boolean joint = round.getGameMode() == Round.GameMode.CHARACTER;
        if (!joint && takeDAO.findByPlayer(roundId, user.getId()).isEmpty()) {
            error(resp, HttpServletResponse.SC_CONFLICT, "В этом раунде у вас нет записанных реплик — сохранять нечего");
            return;
        }
        Pack pack = packDAO.findById(round.getPackId(), 0).orElseThrow(() -> new SQLException("нет пака раунда"));
        if (format == Export.Format.WEBM && pack.isYoutube()) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Видео из ролика YouTube записать нельзя — сохраните звук WAV или MP3");
            return;
        }
        int clipMs = (int) Math.round(pack.getClipLength() * 1000);
        if (duration < 500 || duration > clipMs + SPARE_MS) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Длительность файла не совпадает со сценой (" + pack.getDurationText() + ")");
            return;
        }
        if (exportDAO.countByUser(user.getId()) >= Export.LIMIT_PER_USER) {
            error(resp, HttpServletResponse.SC_CONFLICT, "Хранится не больше " + Export.LIMIT_PER_USER + " файлов — удалите старые");
            return;
        }

        // ===== Тип: расширение имени и сигнатура совпадают с форматом =====
        if (part.getSize() > kind.maxBytes) {
            error(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "Файл больше " + kind.maxMegabytes() + " МБ");
            return;
        }
        byte[] head = new byte[FileSignature.HEAD_BYTES];
        int read;
        try (InputStream in = part.getInputStream()) {
            read = in.readNBytes(head, 0, head.length);
        }
        String ext = FileSignature.extension(part.getSubmittedFileName());
        if (!format.extension.equals(ext) || !FileSignature.detect(head, read).filter(format.extension::equals).isPresent()) {
            error(resp, HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, "Содержимое файла — не " + format + ": сохраните озвучку заново");
            return;
        }

        // ===== Сохранение: размер запоминается до part.delete() — после него большой файл уже не на диске =====
        long size = part.getSize();
        String url;
        try (InputStream in = part.getInputStream()) {
            url = UploadStorage.save(kind, ext, in);
        } finally {
            part.delete();
        }
        Export e = new Export();
        e.setRoomId(round.getRoomId());
        e.setUserId(user.getId());
        e.setRoundId(roundId);
        e.setVersionOf(joint ? null : user.getId());
        e.setFileUrl(url);
        e.setFormat(format);
        e.setKind(format == Export.Format.WEBM ? Export.Kind.VIDEO : Export.Kind.AUDIO);
        e.setFileSize(size);
        e.setDurationMs(duration);
        int id = exportDAO.create(e);
        Export saved = exportDAO.findById(id, user.getId()).orElseThrow(() -> new SQLException("экспорт не сохранился"));
        resp.setStatus(HttpServletResponse.SC_CREATED);
        json(resp, "{\"export\":" + toJson(req, saved) + ",\"count\":" + exportDAO.countByUser(user.getId())
                + ",\"limit\":" + Export.LIMIT_PER_USER + "}");
    }

    private void action(HttpServletRequest req, HttpServletResponse resp, User user, String path) throws IOException, SQLException {
        Matcher m = ACTION.matcher(path);
        Optional<Export> found = m.matches() ? exportDAO.findById(Integer.parseInt(m.group(1)), user.getId()) : Optional.empty();
        if (!found.isPresent() || !canView(found.get(), user)) {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Озвучка не найдена");
            return;
        }
        Export e = found.get();
        String action = m.group(2);
        boolean owner = e.isOwnedBy(user);
        switch (action) {
            case "delete":
                if (!owner && !user.isAdmin()) {
                    error(resp, HttpServletResponse.SC_FORBIDDEN, "Удалить можно только свою озвучку");
                    return;
                }
                exportDAO.delete(e.getId());
                try {
                    UploadStorage.delete(e.getFileUrl());          // сначала запись в базе, потом файл
                } catch (IOException ex) {
                    LOG.warning("[VoiceLab] Не удалось удалить файл озвучки " + e.getFileUrl() + ": " + ex);
                }
                json(resp, "{\"deleted\":true,\"count\":" + exportDAO.countByUser(user.getId()) + "}");
                return;
            case "share":
                if (!owner) {
                    error(resp, HttpServletResponse.SC_FORBIDDEN, "Поделиться может владелец озвучки");
                    return;
                }
                if (e.getShareKey() == null) {
                    exportDAO.setShareKey(e.getId(), newKey());
                    e = exportDAO.findById(e.getId(), user.getId()).orElse(e);
                }
                json(resp, "{\"key\":" + JsonUtil.quote(e.getShareKey()) + ",\"url\":" + JsonUtil.quote(shareUrl(req, e)) + "}");
                return;
            case "public":
                if (!owner) {
                    error(resp, HttpServletResponse.SC_FORBIDDEN, "Показать в галерее может владелец озвучки");
                    return;
                }
                boolean visible = "true".equals(req.getParameter("public"));
                exportDAO.setPublic(e.getId(), visible);
                json(resp, "{\"public\":" + visible + "}");
                return;
            default:   // like
                if (owner) {
                    error(resp, HttpServletResponse.SC_FORBIDDEN, "Свою озвучку лайкнуть нельзя");
                    return;
                }
                boolean liked = !"false".equals(req.getParameter("liked"));
                int likes = exportDAO.like(user.getId(), e.getId(), liked);
                if (liked && !e.isLiked()) {   // новый лайк — владельцу уведомление (день 20)
                    NotificationService.get().sendQuietly(e.getUserId(), Notification.Type.EXPORT_LIKED,
                            user.getUsername() + " лайкнул(а) вашу озвучку «" + e.getPackTitle() + "»", "/replay/" + e.getId());
                }
                json(resp, "{\"liked\":" + liked + ",\"likes\":" + likes + "}");
        }
    }

    /** 18 случайных байт → 24 символа base64url: ссылку не угадать перебором. */
    private static String newKey() {
        byte[] bytes = new byte[18];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // ======================== Общее ========================

    private static String toJson(HttpServletRequest req, Export e) {
        String ctx = req.getContextPath();
        return "{\"id\":" + e.getId() + ",\"roundId\":" + e.getRoundId() + ",\"pack\":" + JsonUtil.quote(e.getPackTitle())
                + ",\"format\":\"" + e.getFormat() + "\",\"kind\":\"" + e.getKind() + "\",\"size\":" + e.getFileSize()
                + ",\"sizeText\":" + JsonUtil.quote(e.getSizeText()) + ",\"durationMs\":" + e.getDurationMs()
                + ",\"joint\":" + e.isJoint() + ",\"public\":" + e.isPublicInGallery() + ",\"shared\":" + (e.getShareKey() != null)
                + ",\"likes\":" + e.getLikes()
                + ",\"replay\":" + JsonUtil.quote(ctx + "/replay/" + e.getId())
                + ",\"download\":" + JsonUtil.quote(ctx + "/api/exports/" + e.getId() + "/file?download=1") + "}";
    }

    private static Export.Format format(String value) {
        try {
            return value == null ? null : Export.Format.valueOf(Validator.clean(value).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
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
