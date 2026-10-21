package com.voicelab.controllers;

import com.voicelab.dao.PackDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.User;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Optional;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Главная страница после входа и страница пака (день 9), с 10-го дня — данные из базы (PackDAO).
 *   GET /home          — каталог паков: вкладки, поиск и фильтры (без скрипта — обычной формой, со скриптом — без перезагрузки)
 *   GET /packs/{id}    — пак: клип, персонажи и реплики, подписка и лайк
 * Временная home.jsp дня 5 заменена на dashboard.jsp; адрес /home сохранён.
 */
@WebServlet(urlPatterns = {"/home", "/packs/*"})
public class DashboardController extends HttpServlet {

    private static final String DASHBOARD_JSP = "/WEB-INF/views/dashboard.jsp";
    private static final String PACK_JSP = "/WEB-INF/views/pack.jsp";

    private final PackDAO packDAO = new PackDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        try {
            if ("/packs".equals(req.getServletPath())) {
                showPack(req, resp, user);
                return;
            }

            // Первая отрисовка каталога — на сервере: страница работает и без JavaScript
            PackApiServlet.Query query = new PackApiServlet.Query(req);
            req.setAttribute("packs", PackApiServlet.find(packDAO, query, query.tab, user));
            req.setAttribute("counts", PackApiServlet.counts(packDAO, query, user));
            req.setAttribute("tab", query.tab);
            req.setAttribute("q", query.q);
            req.setAttribute("characters", query.characters == null ? "" : String.valueOf(query.characters));
            req.setAttribute("sort", query.sort);
            req.setAttribute("catalogSize", packDAO.countPublished());
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных при загрузке каталога", e);
        }
        req.getRequestDispatcher(DASHBOARD_JSP).forward(req, resp);
    }

    // ======================== Страница пака ========================

    private void showPack(HttpServletRequest req, HttpServletResponse resp, User user)
            throws ServletException, IOException, SQLException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        Optional<Pack> pack = path.matches("^/\\d{1,9}$")
                ? PackApiServlet.visible(packDAO, Integer.parseInt(path.substring(1)), user)
                : Optional.empty();
        if (!pack.isPresent()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Пак не найден");
            return;
        }
        req.setAttribute("pack", pack.get());
        req.getRequestDispatcher(PACK_JSP).forward(req, resp);
    }
}
