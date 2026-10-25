package com.voicelab.controllers;

import com.voicelab.dao.DubDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.models.Round;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;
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
 * «Сохранить в мои озвучки» (день 18): POST /api/dubs — roundId, saved=true|false.
 * Сохранить можно общую озвучку раунда «По ролям», в котором вы озвучивали персонажа, и только когда запись
 * и просмотр закончились (итоги). Сохранённая озвучка появляется во вкладке «Мои озвучки» на главной.
 */
@WebServlet("/api/dubs")
public class DubController extends HttpServlet {

    private final RoundDAO roundDAO = new RoundDAO();
    private final DubDAO dubDAO = new DubDAO();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = AuthController.currentUser(req);
        String id = Validator.clean(req.getParameter("roundId"));
        boolean save = !"false".equals(req.getParameter("saved"));
        try {
            Optional<Round> round = id.matches("\\d{1,9}") ? roundDAO.findById(Integer.parseInt(id)) : Optional.empty();
            if (!round.isPresent()) {
                error(resp, HttpServletResponse.SC_NOT_FOUND, "Раунд не найден");
                return;
            }
            if (round.get().getGameMode() != Round.GameMode.CHARACTER) {
                error(resp, HttpServletResponse.SC_BAD_REQUEST, "Сохраняется общая озвучка режима «По ролям»");
                return;
            }
            if (!roundDAO.findPlayers(round.get().getId()).containsKey(user.getId())) {
                error(resp, HttpServletResponse.SC_FORBIDDEN, "Сохранить могут игроки, которые озвучивали эту сцену");
                return;
            }
            Round.Phase phase = round.get().getPhase();
            if (phase != Round.Phase.RESULTS && phase != Round.Phase.FINISHED) {
                error(resp, HttpServletResponse.SC_CONFLICT, "Озвучка ещё не готова — раунд идёт");
                return;
            }
            if (save) dubDAO.save(user.getId(), round.get().getId());
            else dubDAO.remove(user.getId(), round.get().getId());
            json(resp, "{\"roundId\":" + round.get().getId() + ",\"saved\":" + save + "}");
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
