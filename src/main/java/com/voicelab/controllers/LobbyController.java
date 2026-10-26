package com.voicelab.controllers;

import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.Room;
import com.voicelab.models.User;
import com.voicelab.util.LobbyCodeUtil;
import com.voicelab.util.RateLimiter;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Optional;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Лобби (день 13).
 *   POST /lobby/new          — создать лобби (packId — сразу выбрать пак); создатель становится ведущим
 *   GET  /lobby?code=k7px4m  — вход по коду с главной: код приводится к виду K7PX4M
 *   GET  /lobby/{код}        — страница лобби; всё остальное — через WebSocket /ws/lobby/{код}
 * Лобби — это комната из дня 6: код, режим и пак хранятся в таблице rooms.
 * Создавать лобби может игрок (не гость); гость входит зрителем.
 */
@WebServlet(urlPatterns = {"/lobby", "/lobby/*"})
public class LobbyController extends HttpServlet {

    private static final String LOBBY_JSP = "/WEB-INF/views/lobby.jsp";

    /** Против подбора кода лобби (день 21): не больше 10 неверных кодов в минуту на игрока. */
    public static final RateLimiter CODE_TRIES = new RateLimiter(10, 60 * 1000L);

    private final RoomDAO roomDAO = new RoomDAO();
    private final PackDAO packDAO = new PackDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            if (path.isEmpty() || "/".equals(path)) {
                String code = LobbyCodeUtil.normalize(req.getParameter("code"));
                if (!LobbyCodeUtil.isValid(code)) {
                    resp.sendRedirect(req.getContextPath() + "/home?lobby=bad");
                    return;
                }
                resp.sendRedirect(req.getContextPath() + "/lobby/" + code);
                return;
            }
            String code = LobbyCodeUtil.normalize(path.substring(1));
            String key = String.valueOf(user.getId());
            if (CODE_TRIES.isLimited(key)) {
                resp.sendError(429, "Слишком много неверных кодов подряд — попробуйте через минуту");
                return;
            }
            Optional<Room> room = LobbyCodeUtil.isValid(code) ? roomDAO.findByJoinCode(code) : Optional.empty();
            if (!room.isPresent() || !room.get().isActive()) {
                CODE_TRIES.record(key);
                resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Лобби с кодом " + code + " не найдено или уже закрыто");
                return;
            }
            req.setAttribute("room", room.get());
            req.setAttribute("packs", packDAO.search(PackDAO.Tab.ALL, null, null, PackDAO.Sort.POPULAR, user.getId()));
            req.getRequestDispatcher(LOBBY_JSP).forward(req, resp);
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        if (!"/new".equals(req.getPathInfo())) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Страница не найдена");
            return;
        }
        if (!user.canManageRooms()) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Гость не может создавать лобби — войдите в лобби по коду зрителем");
            return;
        }
        try {
            Room room = new Room("Лобби " + user.getUsername(), "Игровое лобби", Room.Privacy.PUBLIC, user.getId());
            String packText = Validator.clean(req.getParameter("packId"));
            if (packText.matches("\\d{1,9}")) {
                packDAO.findById(Integer.parseInt(packText), 0).filter(Pack::isPublished).ifPresent(p -> room.setPackId(p.getId()));
            }
            roomDAO.create(room);
            resp.sendRedirect(req.getContextPath() + "/lobby/" + room.getJoinCode());
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }
}
