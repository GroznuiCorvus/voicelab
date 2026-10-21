package com.voicelab.controllers;

import com.voicelab.demo.DemoPacks;
import com.voicelab.demo.DemoPacks.Pack;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Каталог паков для главной страницы (день 9) — сервлет-заглушка на демонстрационных данных DemoPacks.
 *   GET  /api/packs?tab=all|mine|subs|dubs&q=&characters=1|2|3&sort=popular|new — список и счётчики вкладок (JSON)
 *   POST /api/packs/{id}/subscribe — подписаться на пак или отписаться
 * Подписки пока хранятся в сессии; на 10-й день появятся таблица pack_subscriptions и PackDAO.
 * Доступ: только после входа (AuthFilter).
 */
@WebServlet(urlPatterns = {"/api/packs", "/api/packs/*"})
public class PackApiServlet extends HttpServlet {

    private static final String SESSION_SUBSCRIPTIONS = "demoSubscriptions";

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

    /** Паки для вкладки. «Мои озвучки» пусты, пока нет раундов (появятся на 17–18-й день). */
    static List<Pack> find(Query query, String tab, User user, Set<Integer> subs) {
        if ("dubs".equals(tab)) {
            return java.util.Collections.emptyList();
        }
        return DemoPacks.search(tab, query.q, query.characters, query.sort, user.getUsername(), subs);
    }

    /** Счётчики вкладок считаются с теми же поиском и фильтрами, что и список. */
    static Map<String, Integer> counts(Query query, User user, Set<Integer> subs) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String tab : new String[]{"all", "mine", "subs", "dubs"}) {
            counts.put(tab, find(query, tab, user, subs).size());
        }
        return counts;
    }

    @SuppressWarnings("unchecked")
    static Set<Integer> subscriptions(HttpServletRequest req) {
        HttpSession session = req.getSession();
        Set<Integer> subs = (Set<Integer>) session.getAttribute(SESSION_SUBSCRIPTIONS);
        if (subs == null) {
            subs = new HashSet<>();
            session.setAttribute(SESSION_SUBSCRIPTIONS, subs);
        }
        return subs;
    }

    // ======================== GET — каталог ========================

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthController.currentUser(req);
        Query query = new Query(req);
        Set<Integer> subs = subscriptions(req);
        List<Pack> packs = find(query, query.tab, user, subs);
        String ctx = req.getContextPath();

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
                + ",\"thumbnail\":" + JsonUtil.quote(p.getThumbnailUrl())
                + ",\"fresh\":" + p.isFresh()
                + ",\"subscribed\":" + subs.contains(p.getId())
                + ",\"url\":" + JsonUtil.quote(ctx + "/packs/" + p.getId())
                + "}").collect(Collectors.joining(","));
        String counts = counts(query, user, subs).entrySet().stream()
                .map(e -> JsonUtil.quote(e.getKey()) + ":" + e.getValue()).collect(Collectors.joining(","));

        json(resp, "{\"tab\":" + JsonUtil.quote(query.tab) + ",\"total\":" + packs.size()
                + ",\"counts\":{" + counts + "},\"items\":[" + items + "]}");
    }

    // ======================== POST — подписка ========================

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^/(\\d{1,6})/subscribe$").matcher(path);
        Optional<Pack> pack = m.matches() ? DemoPacks.byId(Integer.parseInt(m.group(1))) : Optional.empty();
        if (!pack.isPresent()) {
            resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
            json(resp, "{\"error\":" + JsonUtil.quote("Пак не найден") + "}");
            return;
        }
        Set<Integer> subs = subscriptions(req);
        int id = pack.get().getId();
        boolean subscribed = subs.add(id) || !subs.remove(id);
        json(resp, "{\"id\":" + id + ",\"subscribed\":" + subscribed + "}");
    }

    private static void json(HttpServletResponse resp, String body) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(body);
    }
}
