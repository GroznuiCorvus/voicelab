package com.voicelab.controllers;

import com.voicelab.dao.NotificationDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.Notification;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.sql.SQLException;
import java.util.stream.Collectors;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Колокольчик в шапке и поиск игроков для приглашения (день 20):
 *   GET  /api/notifications       — последние 20 уведомлений и число непрочитанных
 *   POST /api/notifications/read  — id=… одно или без id все — отметить прочитанными (только свои)
 *   GET  /api/users/search?q=…    — до 8 логинов, начинающихся с q (от 2 символов), для «Пригласить» в лобби
 */
@WebServlet(urlPatterns = {"/api/notifications", "/api/notifications/read", "/api/users/search"})
public class NotificationController extends HttpServlet {

    private static final int LATEST = 20;

    private final NotificationDAO dao = new NotificationDAO();
    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = AuthController.currentUser(req);
        if (user == null) {
            error(resp, HttpServletResponse.SC_UNAUTHORIZED, "Нужен вход");
            return;
        }
        try {
            if ("/api/users/search".equals(req.getServletPath())) {
                String q = Validator.clean(req.getParameter("q"));
                String items = q.length() < 2 ? "" : userDAO.findByPrefix(q, 8).stream().filter(u -> u.getId() != user.getId())
                        .map(u -> "{\"id\":" + u.getId() + ",\"name\":" + JsonUtil.quote(u.getUsername())
                                + ",\"avatar\":\"" + u.getAvatarKey() + "\",\"color\":\"" + u.getColor() + "\"}")
                        .collect(Collectors.joining(","));
                json(resp, "{\"items\":[" + items + "]}");
                return;
            }
            String items = dao.latest(user.getId(), LATEST).stream().map(Notification::toJson).collect(Collectors.joining(","));
            json(resp, "{\"unread\":" + dao.unread(user.getId()) + ",\"items\":[" + items + "]}");
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = AuthController.currentUser(req);
        if (user == null) {
            error(resp, HttpServletResponse.SC_UNAUTHORIZED, "Нужен вход");
            return;
        }
        if (!"/api/notifications/read".equals(req.getServletPath())) {
            error(resp, HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Только GET");
            return;
        }
        String id = Validator.clean(req.getParameter("id"));
        try {
            int changed = dao.markRead(user.getId(), id.matches("\\d{1,9}") ? Integer.parseInt(id) : 0);
            json(resp, "{\"changed\":" + changed + ",\"unread\":" + dao.unread(user.getId()) + "}");
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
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
