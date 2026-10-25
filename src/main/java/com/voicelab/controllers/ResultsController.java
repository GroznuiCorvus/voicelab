package com.voicelab.controllers;

import com.voicelab.dao.DubDAO;
import com.voicelab.dao.ExportDAO;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.lobby.RoundService;
import com.voicelab.models.Pack;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.Export;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Итоги раунда и таблица лидеров лобби (день 17): GET /results/{ID раунда}.
 * Сюда все переходят, когда ведущий нажимает «Завершить игру»; страницу можно открыть и позже — она собирается
 * на сервере, без WebSocket. Смотреть итоги могут игроки этого раунда; до итогов страница недоступна,
 * чтобы не раскрывать авторов версий во время голосования.
 * С 19-го дня здесь же — «Сохранить файлом»: сведение и экспорт в WAV, MP3 и WebM (export.js) и список сохранённых файлов.
 */
@WebServlet("/results/*")
public class ResultsController extends HttpServlet {

    private static final String RESULTS_JSP = "/WEB-INF/views/results.jsp";

    private final RoundDAO roundDAO = new RoundDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final PackDAO packDAO = new PackDAO();
    private final DubDAO dubDAO = new DubDAO();
    private final ExportDAO exportDAO = new ExportDAO();

    @Override
    @SuppressWarnings("unchecked")
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User me = AuthController.currentUser(req);
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            Optional<Round> round = path.matches("^/\\d{1,9}$") ? roundDAO.findById(Integer.parseInt(path.substring(1))) : Optional.empty();
            if (!round.isPresent()) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Раунд не найден");
                return;
            }
            if (!roundDAO.findPlayers(round.get().getId()).containsKey(me.getId()) && !me.isAdmin()) {
                resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Итоги видят участники раунда");
                return;
            }
            Round.Phase phase = round.get().getPhase();
            if (phase != Round.Phase.RESULTS && phase != Round.Phase.FINISHED) {
                resp.sendError(HttpServletResponse.SC_CONFLICT, "Итогов ещё нет — раунд идёт");
                return;
            }
            Map<String, Object> results = (Map<String, Object>) JsonUtil.parse(RoundService.get().resultsJson(round.get().getId()));
            Room room = roomDAO.findById(round.get().getRoomId()).orElse(null);
            Pack pack = packDAO.findById(round.get().getPackId(), 0).orElse(null);
            req.setAttribute("round", round.get());
            req.setAttribute("room", room);
            req.setAttribute("pack", pack);
            req.setAttribute("podium", results.get("podium"));
            req.setAttribute("leaderboard", results.get("leaderboard"));
            if (round.get().getGameMode() == Round.GameMode.CHARACTER) {
                // «По ролям» (день 18): кто кого озвучивал и сама общая озвучка — её можно пересмотреть и сохранить
                req.setAttribute("cast", results.get("cast"));
                req.setAttribute("reactions", results.get("reactions"));
                req.setAttribute("dubJson", RoundService.get().dubJson(round.get().getId()));
                req.setAttribute("saved", dubDAO.isSaved(me.getId(), round.get().getId()));
            }
            // Экспорт (день 19): общая озвучка «По ролям» или своя версия в параллельном режиме — её можно только своей
            boolean joint = round.get().getGameMode() == Round.GameMode.CHARACTER;
            boolean player = roundDAO.findPlayers(round.get().getId()).containsKey(me.getId());
            String version = RoundService.get().exportJson(round.get().getId(), joint ? null : me.getId());
            boolean hasTakes = !version.contains("\"takes\":[]");
            req.setAttribute("canExport", player && hasTakes);
            req.setAttribute("exportJson", version);
            req.setAttribute("exports", exportDAO.findByRound(round.get().getId(), me.getId()));
            req.setAttribute("exportCount", exportDAO.countByUser(me.getId()));
            req.setAttribute("exportLimit", Export.LIMIT_PER_USER);
            req.getRequestDispatcher(RESULTS_JSP).forward(req, resp);
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }
}
