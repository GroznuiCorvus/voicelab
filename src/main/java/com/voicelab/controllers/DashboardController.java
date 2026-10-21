package com.voicelab.controllers;

import com.voicelab.demo.DemoPacks;
import com.voicelab.demo.DemoPacks.Pack;
import com.voicelab.models.User;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Главная страница после входа и страница пака (день 9).
 *   GET /home          — каталог паков: вкладки, поиск и фильтры (без скрипта — обычной формой, со скриптом — без перезагрузки)
 *   GET /packs/{id}    — пак: клип, персонажи и реплики, подписка
 * Временная home.jsp дня 5 заменена на dashboard.jsp; адрес /home сохранён.
 */
@WebServlet(urlPatterns = {"/home", "/packs/*"})
public class DashboardController extends HttpServlet {

    private static final String DASHBOARD_JSP = "/WEB-INF/views/dashboard.jsp";
    private static final String PACK_JSP = "/WEB-INF/views/pack.jsp";

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        Set<Integer> subs = PackApiServlet.subscriptions(req);

        if ("/packs".equals(req.getServletPath())) {
            showPack(req, resp, subs);
            return;
        }

        // Первая отрисовка каталога — на сервере: страница работает и без JavaScript
        PackApiServlet.Query query = new PackApiServlet.Query(req);
        req.setAttribute("packs", PackApiServlet.find(query, query.tab, user, subs));
        req.setAttribute("counts", PackApiServlet.counts(query, user, subs));
        req.setAttribute("subs", subs);
        req.setAttribute("tab", query.tab);
        req.setAttribute("q", query.q);
        req.setAttribute("characters", query.characters == null ? "" : String.valueOf(query.characters));
        req.setAttribute("sort", query.sort);
        req.setAttribute("catalogSize", DemoPacks.all().size());
        req.getRequestDispatcher(DASHBOARD_JSP).forward(req, resp);
    }

    // ======================== Страница пака ========================

    private void showPack(HttpServletRequest req, HttpServletResponse resp, Set<Integer> subs)
            throws ServletException, IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        Optional<Pack> pack = path.matches("^/\\d{1,6}$")
                ? DemoPacks.byId(Integer.parseInt(path.substring(1)))
                : Optional.empty();
        if (!pack.isPresent()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Пак не найден");
            return;
        }
        req.setAttribute("pack", pack.get());
        req.setAttribute("subscribed", subs.contains(pack.get().getId()));
        req.getRequestDispatcher(PACK_JSP).forward(req, resp);
    }
}
