package com.voicelab.controllers;

import com.voicelab.dao.PackDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.PackMarkup;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.ProfileOptions;
import com.voicelab.util.UploadStorage;
import com.voicelab.util.Validator;
import com.voicelab.service.KinopoiskService;
import com.voicelab.service.SpeechService;
import com.voicelab.service.VideoInfoService;
import com.voicelab.util.VideoLinkUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Создатель паков: видео и фрагмент (день 11), разметка реплик и публикация (день 12).
 *   GET  /packs/new          — мастер: источник (файл или ссылка YouTube, VK Видео, Rutube), обрезка, превью, фоновая дорожка, описание
 *   POST /packs/new          — создать черновик пака (статус DRAFT) и перейти на его страницу
 *   POST /packs/delete       — удалить черновик вместе с загруженными файлами (id)
 *   GET  /packs/edit?id=N    — редактор разметки: звуковая волна, реплики на таймлайне, персонажи, предпросмотр
 *   POST /packs/markup?id=N  — автосохранение разметки (тело — JSON, ответ — JSON)
 *   POST /packs/publish      — публикация: отметка о правах на видео и проверка разметки (id, rights)
 * Файлы загружаются заранее через UploadServlet; сюда приходят только их адреса /media/...
 * Создавать паки может игрок (не гость); менять и удалять черновик — автор или администратор (как комнаты в дне 6).
 * Разметку можно менять только у черновика: у опубликованного пака уже могут быть раунды с дублями.
 */
@WebServlet(urlPatterns = {"/packs/new", "/packs/delete", "/packs/edit", "/packs/markup", "/packs/publish"})
public class PackController extends HttpServlet {

    private static final Logger LOG = Logger.getLogger(PackController.class.getName());
    private static final String FORM_JSP = "/WEB-INF/views/pack_new.jsp";
    private static final String EDITOR_JSP = "/WEB-INF/views/pack_editor.jsp";
    private static final int MARKUP_MAX_BYTES = 256 * 1024;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final int TITLE_MAX = 100;
    private static final int CREDIT_MAX = 200;
    /** Самый короткий фрагмент: в нём должна поместиться хотя бы одна реплика. */
    static final int MIN_CLIP_SEC = 5;

    private final PackDAO packDAO = new PackDAO();
    private final com.voicelab.dao.TakeDAO takeDAO = new com.voicelab.dao.TakeDAO();
    private final com.voicelab.dao.ExportDAO exportDAO = new com.voicelab.dao.ExportDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        if ("/packs/edit".equals(req.getServletPath())) {
            try {
                showEditor(req, resp, user, null);
            } catch (SQLException e) {
                throw new ServletException("Ошибка базы данных", e);
            }
            return;
        }
        if (!"/packs/new".equals(req.getServletPath())) {
            resp.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Это действие выполняется только через форму");
            return;
        }
        if (!user.canManageRooms()) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Гостевой пользователь не может создавать паки");
            return;
        }
        req.setAttribute("source", "LOCAL");
        req.setAttribute("clipStart", "0");
        req.setAttribute("clipEnd", "60");
        req.setAttribute("kinopoisk", KinopoiskService.isConfigured());
        req.getRequestDispatcher(FORM_JSP).forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        try {
            switch (req.getServletPath()) {
                case "/packs/delete": delete(req, resp, user); break;
                case "/packs/markup": saveMarkup(req, resp, user); break;
                case "/packs/publish": publish(req, resp, user); break;
                case "/packs/edit": resp.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED); break;
                default: create(req, resp, user);
            }
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    // ======================== Создание черновика ========================

    private void create(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, ServletException, IOException {
        if (!user.canManageRooms()) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Гостевой пользователь не может создавать паки");
            return;
        }
        Map<String, String> errors = new LinkedHashMap<>();
        Set<String> uploads = UploadServlet.uploads(req.getSession());

        String title = Validator.clean(req.getParameter("title"));
        String film = Validator.clean(req.getParameter("film"));
        String credit = Validator.clean(req.getParameter("credit"));
        // «LINK» — ссылка YouTube, VK Видео или Rutube; «YOUTUBE» — прежнее имя того же варианта (дни 11–25)
        String source = "LINK".equals(req.getParameter("source")) || "YOUTUBE".equals(req.getParameter("source")) ? "LINK" : "LOCAL";
        String link = Validator.clean(req.getParameter("link") != null ? req.getParameter("link") : req.getParameter("youtubeUrl"));
        String videoUrl = Validator.clean(req.getParameter("videoUrl"));
        String posterUrl = Validator.clean(req.getParameter("posterUrl"));
        String backgroundUrl = Validator.clean(req.getParameter("backgroundUrl"));
        Double start = number(req.getParameter("clipStart"));
        Double end = number(req.getParameter("clipEnd"));

        if (title.isEmpty() || title.length() > TITLE_MAX) {
            errors.put("title", "Название пака: от 1 до " + TITLE_MAX + " символов");
        }
        if (film.isEmpty() || film.length() > TITLE_MAX) {
            errors.put("film", "Укажите фильм или ролик, до " + TITLE_MAX + " символов");
        }
        if (credit.length() > CREDIT_MAX) {
            errors.put("credit", "Правообладатель — не больше " + CREDIT_MAX + " символов");
        }

        // ===== Видео: ролик YouTube, VK Видео, Rutube или свой загруженный файл =====
        VideoLinkUtil.Link parsed = null;
        VideoInfoService.Info info = null;     // название, превью и длительность ролика (Rutube отдаёт их без ключа)
        if ("LINK".equals(source)) {
            parsed = VideoLinkUtil.parse(link).orElse(null);
            if (parsed == null) {
                errors.put("link", "Это не ссылка на ролик YouTube, VK Видео или Rutube");
            } else {
                info = VideoInfoService.info(parsed);
            }
            posterUrl = "";    // превью берётся с сервиса ролика (VideoInfoService)
        } else {
            if (!own(uploads, videoUrl, "video")) {
                errors.put("videoUrl", "Загрузите видео MP4 или WebM");
            }
            if (!own(uploads, posterUrl, "poster")) {
                errors.put("posterUrl", "Выберите кадр для превью");
            }
        }
        if (!backgroundUrl.isEmpty() && !own(uploads, backgroundUrl, "audio")) {
            errors.put("backgroundUrl", "Фоновая дорожка не найдена, загрузите её ещё раз");
        }

        // ===== Фрагмент: от 5 секунд до 2 минут =====
        if (start == null || end == null || start < 0 || end <= start) {
            errors.put("clip", "Конец фрагмента должен быть позже начала");
        } else if (end - start > Pack.MAX_CLIP_SEC) {
            errors.put("clip", "Фрагмент — не длиннее 2 минут");
        } else if (end - start < MIN_CLIP_SEC) {
            errors.put("clip", "Фрагмент — не короче " + MIN_CLIP_SEC + " секунд");
        } else if (info != null && info.duration != null && end > info.duration + 0.5) {
            errors.put("clip", String.format(java.util.Locale.ROOT, "Ролик длится %d:%02d — конец сцены не может быть позже", info.duration / 60, info.duration % 60));
        }

        if (!errors.isEmpty()) {
            req.setAttribute("errors", errors);
            req.setAttribute("title", title);
            req.setAttribute("film", film);
            req.setAttribute("credit", credit);
            req.setAttribute("source", source);
            req.setAttribute("link", link);
            req.setAttribute("videoUrl", errors.containsKey("videoUrl") ? "" : videoUrl);
            req.setAttribute("posterUrl", errors.containsKey("posterUrl") ? "" : posterUrl);
            req.setAttribute("backgroundUrl", errors.containsKey("backgroundUrl") ? "" : backgroundUrl);
            req.setAttribute("clipStart", req.getParameter("clipStart"));
            req.setAttribute("clipEnd", req.getParameter("clipEnd"));
            req.setAttribute("kinopoisk", KinopoiskService.isConfigured());
            req.getRequestDispatcher(FORM_JSP).forward(req, resp);
            return;
        }

        Pack pack = new Pack(user.getId(), title, film, parsed == null ? null : parsed.id, start, end);
        if (parsed != null) {
            pack.setSourceType(parsed.type);
            if (parsed.type == Pack.SourceType.RUTUBE) {
                pack.setPosterUrl(info.thumbnail);   // у VK превью нет — будет заглушка
            }
        } else {
            pack.setSourceType(Pack.SourceType.LOCAL);
            pack.setVideoUrl(videoUrl);
            pack.setPosterUrl(posterUrl);
        }
        pack.setBackgroundUrl(backgroundUrl.isEmpty() ? null : backgroundUrl);
        pack.setCredit(credit.isEmpty() ? null : credit);
        pack.setStatus(Pack.Status.DRAFT);
        int id = packDAO.create(pack);
        // файлы теперь принадлежат паку: второй пак с ними не создать
        uploads.remove(videoUrl);
        uploads.remove(posterUrl);
        uploads.remove(backgroundUrl);
        resp.sendRedirect(req.getContextPath() + "/packs/" + id + "?created");
    }

    // ======================== Удаление черновика ========================

    private void delete(HttpServletRequest req, HttpServletResponse resp, User user) throws SQLException, IOException {
        String idText = Validator.clean(req.getParameter("id"));
        Optional<Pack> pack = idText.matches("\\d{1,9}") ? packDAO.findById(Integer.parseInt(idText), user.getId()) : Optional.empty();
        if (!pack.isPresent()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Пак не найден");
            return;
        }
        Pack p = pack.get();
        if (!p.canBeEditedBy(user) || (!p.isDraft() && !user.isAdmin())) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Удалить можно только свой черновик");
            return;
        }
        List<String> files = new java.util.ArrayList<>(takeDAO.findFilesByPack(p.getId()));   // дубли раундов этого пака
        files.addAll(exportDAO.findFilesByPack(p.getId()));                                    // и готовые озвучки (день 19)
        files.add(p.getVideoUrl());
        files.add(p.getOwnPosterUrl());
        files.add(p.getBackgroundUrl());
        packDAO.delete(p.getId());
        // Сначала запись в базе (каскадно — персонажи, реплики, раунды, дубли), потом файлы
        for (String url : files) {
            try {
                UploadStorage.delete(url);
            } catch (IOException e) {
                LOG.warning("[VoiceLab] Не удалось удалить файл " + url + ": " + e);
            }
        }
        resp.sendRedirect(req.getContextPath() + "/home?tab=mine&deleted");
    }

    // ======================== Редактор разметки (день 12) ========================

    /** Пак по параметру id, который пользователь может менять; иначе ошибка уже отправлена и результат пуст. */
    private Optional<Pack> editable(HttpServletRequest req, HttpServletResponse resp, User user, boolean json)
            throws SQLException, IOException {
        String idText = Validator.clean(req.getParameter("id"));
        Optional<Pack> pack = idText.matches("\\d{1,9}") ? packDAO.findById(Integer.parseInt(idText), user.getId()) : Optional.empty();
        if (!pack.isPresent() || (!pack.get().isPublished() && !pack.get().canBeEditedBy(user))) {
            fail(resp, json, HttpServletResponse.SC_NOT_FOUND, "Пак не найден");   // чужой черновик для других не существует
            return Optional.empty();
        }
        if (!pack.get().canBeEditedBy(user)) {
            fail(resp, json, HttpServletResponse.SC_FORBIDDEN, "Менять пак может только автор или администратор");
            return Optional.empty();
        }
        return pack;
    }

    private void showEditor(HttpServletRequest req, HttpServletResponse resp, User user, List<String> problems)
            throws SQLException, ServletException, IOException {
        Optional<Pack> found = editable(req, resp, user, false);
        if (!found.isPresent()) return;
        Pack pack = found.get();
        if (!pack.isDraft()) {
            resp.sendRedirect(req.getContextPath() + "/packs/" + pack.getId());   // опубликованный пак уже не размечают
            return;
        }
        req.setAttribute("pack", pack);
        req.setAttribute("markupJson", markupJson(PackMarkup.fromPack(pack)));
        req.setAttribute("colorsJson", ProfileOptions.COLORS.entrySet().stream()
                .map(e -> "{\"color\":" + JsonUtil.quote(e.getKey()) + ",\"name\":" + JsonUtil.quote(e.getValue()) + "}")
                .collect(Collectors.joining(",", "[", "]")));
        req.setAttribute("problems", problems != null ? problems : PackMarkup.fromPack(pack).problemsForPublish());
        req.setAttribute("publishFailed", problems != null);
        req.setAttribute("speech", SpeechService.isConfigured());   // кнопка «Расшифровать речь» (whisper.cpp)
        req.setAttribute("speechAccurate", SpeechService.hasAccurateModel());
        req.getRequestDispatcher(EDITOR_JSP).forward(req, resp);
    }

    /** Автосохранение: JSON с персонажами и репликами заменяет разметку черновика. */
    private void saveMarkup(HttpServletRequest req, HttpServletResponse resp, User user) throws SQLException, IOException {
        Optional<Pack> found = editable(req, resp, user, true);
        if (!found.isPresent()) return;
        Pack pack = found.get();
        PackMarkup markup;
        try (InputStream in = req.getInputStream()) {
            byte[] body = in.readNBytes(MARKUP_MAX_BYTES + 1);
            if (body.length > MARKUP_MAX_BYTES) throw new IllegalArgumentException("Слишком большая разметка");
            markup = PackMarkup.fromJson(JsonUtil.parse(new String(body, StandardCharsets.UTF_8)), pack.getClipLength());
        } catch (IllegalArgumentException e) {
            fail(resp, true, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
            return;
        }
        // replaceMarkup меняет номера персонажей в репликах на ID — проверку для публикации делаем до сохранения
        List<String> problems = markup.problemsForPublish();
        if (!packDAO.replaceMarkup(pack.getId(), markup.getCharacters(), markup.getLines())) {
            fail(resp, true, HttpServletResponse.SC_CONFLICT, "Пак уже опубликован — разметку больше не изменить");
            return;
        }
        json(resp, "{\"saved\":true,\"savedAt\":" + JsonUtil.quote(LocalTime.now().format(TIME))
                + ",\"lines\":" + markup.getLines().size()
                + ",\"problems\":" + problems.stream().map(JsonUtil::quote).collect(Collectors.joining(",", "[", "]")) + "}");
    }

    /** Публикация: права на видео подтверждены, разметка без ошибок — пак появляется в каталоге. */
    private void publish(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, ServletException, IOException {
        Optional<Pack> found = editable(req, resp, user, false);
        if (!found.isPresent()) return;
        Pack pack = found.get();
        if (!pack.isDraft()) {
            resp.sendRedirect(req.getContextPath() + "/packs/" + pack.getId());
            return;
        }
        List<String> problems = PackMarkup.fromPack(pack).problemsForPublish();
        if (!"on".equals(req.getParameter("rights"))) {
            problems.add(0, "Подтвердите, что у вас есть права на это видео или оно под свободной лицензией");
        }
        if (!problems.isEmpty()) {
            showEditor(req, resp, user, problems);
            return;
        }
        packDAO.publish(pack.getId());
        resp.sendRedirect(req.getContextPath() + "/packs/" + pack.getId() + "?published");
    }

    /** Разметка в JSON для редактора: тот же формат, что присылает автосохранение. */
    static String markupJson(PackMarkup markup) {
        String chars = markup.getCharacters().stream()
                .map(c -> "{\"name\":" + JsonUtil.quote(c.getName()) + ",\"color\":" + JsonUtil.quote(c.getColor()) + "}")
                .collect(Collectors.joining(","));
        String lines = markup.getLines().stream()
                .map(l -> "{\"character\":" + l.getCharacterId() + ",\"start\":" + l.getStartTime()
                        + ",\"end\":" + l.getEndTime() + ",\"text\":" + JsonUtil.quote(l.getText()) + "}")
                .collect(Collectors.joining(","));
        return "{\"characters\":[" + chars + "],\"lines\":[" + lines + "]}";
    }

    private static void fail(HttpServletResponse resp, boolean json, int status, String message) throws IOException {
        if (json) {
            resp.setStatus(status);
            json(resp, "{\"error\":" + JsonUtil.quote(message) + "}");
        } else {
            resp.sendError(status, message);
        }
    }

    private static void json(HttpServletResponse resp, String body) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(body);
    }

    // ======================== Вспомогательные методы ========================

    /** Файл загружен этим игроком в этой сессии и лежит в нужной папке. */
    private static boolean own(Set<String> uploads, String url, String folder) {
        return UploadStorage.isUploadUrl(url) && url.startsWith("/media/" + folder + "/") && uploads.contains(url);
    }

    private static Double number(String value) {
        try {
            double d = Double.parseDouble(Validator.clean(value).replace(',', '.'));
            return Double.isFinite(d) ? Math.round(d * 10) / 10.0 : null;   // точность — десятая доля секунды
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
