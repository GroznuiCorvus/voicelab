package com.voicelab.controllers;

import com.voicelab.dao.ExportDAO;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.StatsDAO;
import com.voicelab.models.Export;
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
 * С 19-го дня на главной — галерея лучших озвучек недели (по лайкам) и свои сохранённые файлы.
 */
@WebServlet(urlPatterns = {"/home", "/packs/*"})
public class DashboardController extends HttpServlet {

    private static final String DASHBOARD_JSP = "/WEB-INF/views/dashboard.jsp";
    private static final String PACK_JSP = "/WEB-INF/views/pack.jsp";

    private static final int GALLERY_DAYS = 7;
    private static final int GALLERY_SIZE = 6;
    /** Сколько лидеров недели показывать на главной. */
    private static final int LEADERS = 3;

    private final PackDAO packDAO = new PackDAO();
    private final ExportDAO exportDAO = new ExportDAO();
    private final StatsDAO statsDAO = new StatsDAO();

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
            req.setAttribute("gallery", exportDAO.gallery(user.getId(), GALLERY_DAYS, GALLERY_SIZE));
            req.setAttribute("myExports", exportDAO.findByUser(user.getId()));
            req.setAttribute("exportLimit", Export.LIMIT_PER_USER);
            // Лидеры недели (после плана): первый — игрок недели, ещё двое — строками под ним
            req.setAttribute("leaders", statsDAO.weeklyLeaders(GALLERY_DAYS, LEADERS));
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
