package com.voicelab.controllers;

import com.voicelab.dao.PackDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.User;
import com.voicelab.util.UploadStorage;
import com.voicelab.util.Validator;
import com.voicelab.util.YouTubeUtil;

import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Создатель паков, шаги «видео» и «фрагмент» (день 11).
 *   GET  /packs/new     — мастер: источник (файл или ссылка YouTube), обрезка, превью, фоновая дорожка, описание
 *   POST /packs/new     — создать черновик пака (статус DRAFT) и перейти на его страницу
 *   POST /packs/delete  — удалить черновик вместе с загруженными файлами (id)
 * Файлы загружаются заранее через UploadServlet; сюда приходят только их адреса /media/...
 * Создавать паки может игрок (не гость); удалять черновик — автор или администратор (как комнаты в дне 6).
 * Разметка реплик и публикация — 12-й день.
 */
@WebServlet(urlPatterns = {"/packs/new", "/packs/delete"})
public class PackController extends HttpServlet {

    private static final Logger LOG = Logger.getLogger(PackController.class.getName());
    private static final String FORM_JSP = "/WEB-INF/views/pack_new.jsp";

    private static final int TITLE_MAX = 100;
    private static final int CREDIT_MAX = 200;
    /** Самый короткий фрагмент: в нём должна поместиться хотя бы одна реплика. */
    static final int MIN_CLIP_SEC = 5;

    private final PackDAO packDAO = new PackDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        if (!"/packs/new".equals(req.getServletPath())) {
            resp.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Удаление выполняется только через форму");
            return;
        }
        if (!user.canManageRooms()) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Гостевой пользователь не может создавать паки");
            return;
        }
        req.setAttribute("source", "LOCAL");
        req.setAttribute("clipStart", "0");
        req.setAttribute("clipEnd", "60");
        req.getRequestDispatcher(FORM_JSP).forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        try {
            if ("/packs/delete".equals(req.getServletPath())) {
                delete(req, resp, user);
            } else {
                create(req, resp, user);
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
        String source = "YOUTUBE".equals(req.getParameter("source")) ? "YOUTUBE" : "LOCAL";
        String youtubeUrl = Validator.clean(req.getParameter("youtubeUrl"));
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

        // ===== Видео: ролик YouTube или свой загруженный файл =====
        String youtubeId = null;
        if ("YOUTUBE".equals(source)) {
            youtubeId = YouTubeUtil.extractVideoId(youtubeUrl).orElse(null);
            if (youtubeId == null) {
                errors.put("youtubeUrl", "Это не ссылка на видео YouTube");
            }
            posterUrl = "";    // у ролика YouTube превью берётся с YouTube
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
        }

        if (!errors.isEmpty()) {
            req.setAttribute("errors", errors);
            req.setAttribute("title", title);
            req.setAttribute("film", film);
            req.setAttribute("credit", credit);
            req.setAttribute("source", source);
            req.setAttribute("youtubeUrl", youtubeUrl);
            req.setAttribute("videoUrl", errors.containsKey("videoUrl") ? "" : videoUrl);
            req.setAttribute("posterUrl", errors.containsKey("posterUrl") ? "" : posterUrl);
            req.setAttribute("backgroundUrl", errors.containsKey("backgroundUrl") ? "" : backgroundUrl);
            req.setAttribute("clipStart", req.getParameter("clipStart"));
            req.setAttribute("clipEnd", req.getParameter("clipEnd"));
            req.getRequestDispatcher(FORM_JSP).forward(req, resp);
            return;
        }

        Pack pack = new Pack(user.getId(), title, film, youtubeId, start, end);
        if ("LOCAL".equals(source)) {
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
        packDAO.delete(p.getId());
        // Сначала запись в базе (каскадно — персонажи, реплики, раунды), потом файлы
        for (String url : new String[]{p.getVideoUrl(), p.getOwnPosterUrl(), p.getBackgroundUrl()}) {
            try {
                UploadStorage.delete(url);
            } catch (IOException e) {
                LOG.warning("[VoiceLab] Не удалось удалить файл " + url + ": " + e);
            }
        }
        resp.sendRedirect(req.getContextPath() + "/home?tab=mine&deleted");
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
