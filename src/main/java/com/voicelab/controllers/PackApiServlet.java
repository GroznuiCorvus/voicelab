package com.voicelab.controllers;

import com.voicelab.dao.DubDAO;
import com.voicelab.dao.PackDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.SubtitleUtil;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Каталог паков для главной страницы (день 9), с 10-го дня — из базы данных через PackDAO.
 *   {@code GET  /api/packs?tab=all|mine|subs|dubs&q=&characters=1|2|3&sort=popular|new} — список и счётчики вкладок (JSON)
 *   GET  /api/packs/{id}/script    — сценарий пака для студии записи: видео, персонажи и реплики одним запросом (день 14)
 *   POST /api/packs/{id}/subscribe — подписаться на пак или отписаться (таблица pack_subscriptions)
 *   POST /api/packs/{id}/like      — поставить или снять лайк (pack_likes)
 *   POST /api/packs/{id}/report    — пожаловаться на пак: reason=COPYRIGHT|OFFENSIVE|BROKEN|OTHER, comment (pack_reports)
 * Доступ: только после входа (AuthFilter). Черновик пака виден и доступен только автору.
 */
@WebServlet(urlPatterns = {"/api/packs", "/api/packs/*"})
public class PackApiServlet extends BaseController {

    private static final Pattern ACTION = Pattern.compile("^/(\\d{1,9})/(subscribe|like|report)$");
    private static final Pattern SCRIPT = Pattern.compile("^/(\\d{1,9})/script$");
    private static final Pattern SUBTITLES = Pattern.compile("^/(\\d{1,9})/subtitles\\.srt$");
    private static final int COMMENT_MAX = 500;

    private final PackDAO packDAO = new PackDAO();

    // ======================== Параметры каталога (общие с главной страницей) ========================

    /** Условия выборки каталога из параметров запроса; неверные значения заменяются значениями по умолчанию. */
    static final class Query {
        final String tab;
        final String q;
        final Integer characters;
        final String sort;

        Query(HttpServletRequest req) {
            String t = Validator.clean(req.getParameter("tab"));
            tab = t.matches("mine|subs|dubs") ? t : "all";
            q = Validator.clean(req.getParameter("q"));
            String c = Validator.clean(req.getParameter("characters"));
            characters = c.matches("[123]") ? Integer.valueOf(c) : null;
            sort = "new".equals(req.getParameter("sort")) ? "new" : "popular";
        }
    }

    /** Паки для вкладки. «Мои озвучки» (день 18) — сохранённые общие озвучки «По ролям», карточка ведёт к итогам раунда. */
    static List<Pack> find(PackDAO dao, Query query, String tab, User user) throws SQLException {
        if ("dubs".equals(tab)) {
            List<Pack> dubs = new ArrayList<>();
            for (Map.Entry<Integer, Integer> e : new DubDAO().savedRounds(user.getId()).entrySet()) {
                Optional<Pack> pack = dao.findById(e.getValue(), user.getId());
                if (!pack.isPresent() || !matches(pack.get(), query)) continue;
                pack.get().setDubRoundId(e.getKey());
                dubs.add(pack.get());
            }
            return dubs;
        }
        PackDAO.Tab t = "mine".equals(tab) ? PackDAO.Tab.MINE : "subs".equals(tab) ? PackDAO.Tab.SUBS : PackDAO.Tab.ALL;
        PackDAO.Sort sort = "new".equals(query.sort) ? PackDAO.Sort.NEW : PackDAO.Sort.POPULAR;
        return dao.search(t, query.q, query.characters, sort, user.getId());
    }

    /** Поиск и фильтр по числу персонажей для «Моих озвучек» — как в SQL каталога. */
    private static boolean matches(Pack p, Query query) {
        String q = query.q.toLowerCase(java.util.Locale.ROOT);
        boolean text = q.isEmpty() || (p.getTitle() + " " + p.getFilm()).toLowerCase(java.util.Locale.ROOT).contains(q);
        boolean chars = query.characters == null || (query.characters == 3 ? p.getCharacterCount() >= 3 : p.getCharacterCount() == query.characters);
        return text && chars;
    }

    /** Счётчики вкладок считаются с теми же поиском и фильтрами, что и список. */
    static Map<String, Integer> counts(PackDAO dao, Query query, User user) throws SQLException {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String tab : new String[]{"all", "mine", "subs", "dubs"}) {
            counts.put(tab, find(dao, query, tab, user).size());
        }
        return counts;
    }

    /** Пак, который пользователь может видеть: опубликованный или свой черновик (администратор видит все). */
    static Optional<Pack> visible(PackDAO dao, int id, User user) throws SQLException {
        Optional<Pack> pack = dao.findById(id, user.getId());
        return pack.filter(p -> p.isPublished() || p.canBeEditedBy(user));
    }

    // ======================== GET — каталог ========================

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = currentUser(req);
        Query query = new Query(req);
        String ctx = req.getContextPath();
        Matcher script = SCRIPT.matcher(req.getPathInfo() == null ? "" : req.getPathInfo());
        Matcher subtitles = SUBTITLES.matcher(req.getPathInfo() == null ? "" : req.getPathInfo());
        try {
            if (script.matches()) {
                script(resp, ctx, user, Integer.parseInt(script.group(1)));
                return;
            }
            if (subtitles.matches()) {
                subtitles(resp, user, Integer.parseInt(subtitles.group(1)));
                return;
            }
            List<Pack> packs = find(packDAO, query, query.tab, user);
            String items = packs.stream().map(p -> "{"
                    + "\"id\":" + p.getId()
                    + ",\"title\":" + JsonUtil.quote(p.getTitle())
                    + ",\"film\":" + JsonUtil.quote(p.getFilm())
                    + ",\"author\":" + JsonUtil.quote(p.getAuthor())
                    + ",\"likes\":" + p.getLikes()
                    + ",\"duration\":" + JsonUtil.quote(p.getDurationText())
                    + ",\"characters\":" + p.getCharacterCount()
                    + ",\"lines\":" + p.getLineCount()
                    + ",\"linesText\":" + JsonUtil.quote(p.getLinesText())
                    + ",\"thumbnail\":" + JsonUtil.quote(media(ctx, p.getThumbnailUrl()))
                    + ",\"fresh\":" + p.isFresh()
                    + ",\"draft\":" + p.isDraft()
                    + ",\"subscribed\":" + p.isSubscribed()
                    + ",\"liked\":" + p.isLiked()
                    + ",\"url\":" + JsonUtil.quote(ctx + p.getLink())
                    + "}").collect(Collectors.joining(","));
            String counts = counts(packDAO, query, user).entrySet().stream()
                    .map(e -> JsonUtil.quote(e.getKey()) + ":" + e.getValue()).collect(Collectors.joining(","));

            json(resp, "{\"tab\":" + JsonUtil.quote(query.tab) + ",\"total\":" + packs.size()
                    + ",\"counts\":{" + counts + "},\"items\":[" + items + "]}");
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных при загрузке каталога", e);
        }
    }

    // ======================== GET /api/packs/{id}/script — сценарий для студии ========================

    /**
     * Всё, что нужно студии: источник видео и фрагмент, фоновая дорожка, персонажи с цветами и реплики с тайм-кодами
     * (секунды от начала фрагмента). Реплика ссылается на персонажа по его ID.
     */
    private void script(HttpServletResponse resp, String ctx, User user, int id) throws SQLException, IOException {
        Optional<Pack> found = visible(packDAO, id, user);
        if (!found.isPresent()) {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Пак не найден");
            return;
        }
        Pack p = found.get();
        String characters = p.getCharacters().stream().map(c -> "{\"id\":" + c.getId()
                + ",\"name\":" + JsonUtil.quote(c.getName()) + ",\"color\":" + JsonUtil.quote(c.getColor()) + "}")
                .collect(Collectors.joining(","));
        String lines = p.getLines().stream().map(l -> "{\"id\":" + l.getId() + ",\"character\":" + l.getCharacterId()
                + ",\"start\":" + l.getStartTime() + ",\"end\":" + l.getEndTime() + ",\"text\":" + JsonUtil.quote(l.getText()) + "}")
                .collect(Collectors.joining(","));
        json(resp, "{\"id\":" + p.getId() + ",\"title\":" + JsonUtil.quote(p.getTitle()) + ",\"film\":" + JsonUtil.quote(p.getFilm())
                + ",\"source\":\"" + p.getSourceType() + "\""
                + ",\"video\":" + JsonUtil.quote(p.isEmbed() ? p.getVideoUrl() : ctx + p.getVideoUrl())
                + ",\"background\":" + JsonUtil.quote(p.getBackgroundUrl() == null ? null : ctx + p.getBackgroundUrl())
                + ",\"poster\":" + JsonUtil.quote(media(ctx, p.getPosterUrl()))
                + ",\"clipStart\":" + p.getClipStart() + ",\"clipEnd\":" + p.getClipEnd()
                + ",\"characters\":[" + characters + "],\"lines\":[" + lines + "]}");
    }

    // ======================== GET /api/packs/{id}/subtitles.srt — субтитры ========================

    /**
     * Реплики пака файлом SubRip: его открывают VLC, «Кино и ТВ» и видеоредакторы.
     * Права те же, что у сценария: опубликованный пак — всем вошедшим, черновик — автору и администратору.
     */
    private void subtitles(HttpServletResponse resp, User user, int id) throws SQLException, IOException {
        Optional<Pack> found = visible(packDAO, id, user);
        if (!found.isPresent()) {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Пак не найден");
            return;
        }
        String srt = SubtitleUtil.srt(found.get().getLines());
        if (srt.isEmpty()) {
            error(resp, HttpServletResponse.SC_CONFLICT, "В паке нет реплик с текстом");
            return;
        }
        String name = SubtitleUtil.fileName(found.get().getTitle());
        resp.setContentType("application/x-subrip;charset=UTF-8");
        // имя по-русски — в filename* (RFC 5987), латинское — для старых программ
        resp.setHeader("Content-Disposition", "attachment; filename=\"pack-" + id + ".srt\"; filename*=UTF-8''"
                + URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20"));
        byte[] body = ("\uFEFF" + srt).getBytes(StandardCharsets.UTF_8);   // BOM: плееры Windows иначе путают кодировку
        resp.setContentLength(body.length);
        resp.getOutputStream().write(body);
    }

    // ======================== POST — подписка, лайк, жалоба ========================

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = currentUser(req);
        Matcher m = ACTION.matcher(req.getPathInfo() == null ? "" : req.getPathInfo());
        try {
            Optional<Pack> pack = m.matches() ? visible(packDAO, Integer.parseInt(m.group(1)), user) : Optional.empty();
            if (!pack.isPresent()) {
                error(resp, HttpServletResponse.SC_NOT_FOUND, "Пак не найден");
                return;
            }
            int id = pack.get().getId();
            switch (m.group(2)) {
                case "subscribe":
                    json(resp, "{\"id\":" + id + ",\"subscribed\":" + packDAO.toggleSubscription(user.getId(), id) + "}");
                    break;
                case "like": {
                    boolean liked = packDAO.toggleLike(user.getId(), id);
                    int likes = packDAO.findById(id, user.getId()).map(Pack::getLikes).orElse(0);
                    json(resp, "{\"id\":" + id + ",\"liked\":" + liked + ",\"likes\":" + likes + "}");
                    break;
                }
                default:
                    report(req, resp, user, id);
            }
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    private void report(HttpServletRequest req, HttpServletResponse resp, User user, int packId)
            throws IOException, SQLException {
        PackDAO.ReportReason reason;
        try {
            reason = PackDAO.ReportReason.valueOf(Validator.clean(req.getParameter("reason")));
        } catch (IllegalArgumentException e) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Выберите причину жалобы");
            return;
        }
        String comment = Validator.clean(req.getParameter("comment"));
        if (comment.length() > COMMENT_MAX) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Пояснение — не больше " + COMMENT_MAX + " символов");
            return;
        }
        if (!packDAO.report(packId, user.getId(), reason, comment.isEmpty() ? null : comment)) {
            error(resp, HttpServletResponse.SC_CONFLICT, "Вы уже отправили жалобу на этот пак");
            return;
        }
        json(resp, "{\"id\":" + packId + ",\"reported\":true}");
    }

    /** Своё превью лежит в приложении (/media/...) — к нему добавляется путь приложения; превью YouTube — полный адрес. */
    private static String media(String ctx, String url) {
        return url != null && url.startsWith("/") ? ctx + url : url;
    }
}
