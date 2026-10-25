package com.voicelab.controllers;

import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.LobbyState;
import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.PackLine;
import com.voicelab.models.Room;
import com.voicelab.models.RoundProgress;
import com.voicelab.models.Round;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Студия записи (день 14): GET /studio/{ID раунда}.
 * Раунд создаётся, когда ведущий нажимает «Начать» в лобби (LobbyManager.start). Открыть студию могут
 * игроки раунда и зрители этого лобби; остальным — 403. Страница получает роли и отметки «записано»,
 * а сценарий пака скрипт студии загружает сам: /api/packs/{id}/script.
 * Роли «По ролям» (персонаж из round_players, выбран в лобби) и ход записи считает RoundProgress;
 * очередь реплик «По ролям» (день 18) приходит по WebSocket от RoundService.
 */
@WebServlet("/studio/*")
public class StudioController extends HttpServlet {

    private static final String STUDIO_JSP = "/WEB-INF/views/studio.jsp";

    private final RoundDAO roundDAO = new RoundDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final UserDAO userDAO = new UserDAO();

    /** Свои дубли раунда: после перезагрузки страницы их можно прослушать и сменить эффект (день 16). */
    private static String myTakes(List<Take> takes, int userId, String ctx) {
        return takes.stream().filter(t -> t.getUserId() == userId)
                .map(t -> "{\"id\":" + t.getId() + ",\"lineId\":" + t.getLineId() + ",\"url\":" + JsonUtil.quote(ctx + t.getFileUrl())
                        + ",\"offsetMs\":" + t.getOffsetMs() + ",\"effect\":\"" + t.getEffect() + "\"}")
                .collect(Collectors.joining(",", "[", "]"));
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User me = AuthController.currentUser(req);
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            Optional<Round> found = path.matches("^/\\d{1,9}$") ? roundDAO.findById(Integer.parseInt(path.substring(1))) : Optional.empty();
            if (!found.isPresent()) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Раунд не найден");
                return;
            }
            Round round = found.get();
            Room room = roomDAO.findById(round.getRoomId()).orElse(null);
            Pack pack = packDAO.findById(round.getPackId(), me.getId()).orElse(null);
            if (room == null || pack == null) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Раунд не найден");
                return;
            }

            // ===== Кто смотрит: игрок раунда, зритель лобби или посторонний =====
            Map<Integer, Integer> players = roundDAO.findPlayers(round.getId());
            boolean player = players.containsKey(me.getId());
            boolean spectator = false;
            if (!player) {
                Optional<LobbyState> lobby = LobbyManager.get().lobby(room.getJoinCode());
                spectator = lobby.isPresent() && lobby.get().player(me.getId()) != null;
            }
            if (!player && !spectator) {
                resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Вы не участвуете в этом раунде — войдите в лобби по коду");
                return;
            }

            // ===== Роли и записанные реплики (RoundProgress — то же, что проверяет сервер записи) =====
            List<Take> takes = takeDAO.findByRound(round.getId());
            RoundProgress progress = new RoundProgress(round, pack, players, takes);
            StringBuilder list = new StringBuilder();
            for (RoundProgress.PlayerProgress p : progress.all()) {
                User u = userDAO.findById(p.userId).orElse(null);
                if (u == null) continue;
                if (list.length() > 0) list.append(',');
                list.append("{\"id\":").append(p.userId).append(",\"name\":").append(JsonUtil.quote(u.getUsername()))
                        .append(",\"avatar\":").append(JsonUtil.quote(u.getAvatarKey())).append(",\"color\":").append(JsonUtil.quote(u.getColor()))
                        .append(",\"characters\":").append(p.characters).append(",\"lines\":").append(p.getTotal())
                        .append(",\"recorded\":").append(p.getRecordedCount()).append('}');
            }
            RoundProgress.PlayerProgress mineProgress = progress.of(me.getId());
            List<Integer> mine = mineProgress == null ? new ArrayList<>() : mineProgress.characters;
            Set<Integer> myRecorded = mineProgress == null ? new HashSet<>() : mineProgress.recorded;
            Integer latency = userDAO.findById(me.getId()).map(User::getLatencyMs).orElse(null);

            String json = "{\"roundId\":" + round.getId() + ",\"phase\":\"" + round.getPhase() + "\",\"mode\":\"" + round.getGameMode() + "\""
                    + ",\"packId\":" + pack.getId() + ",\"lobbyCode\":\"" + room.getJoinCode() + "\",\"me\":" + me.getId()
                    + ",\"role\":\"" + (player ? "PLAYER" : "SPECTATOR") + "\",\"myColor\":" + JsonUtil.quote(me.getColor())
                    + ",\"players\":[" + list + "],\"mine\":" + mine + ",\"recorded\":" + new ArrayList<>(myRecorded)
                    + ",\"latencyMs\":" + latency + ",\"takes\":" + myTakes(takes, me.getId(), req.getContextPath()) + "}";
            req.setAttribute("round", round);
            req.setAttribute("room", room);
            req.setAttribute("pack", pack);
            req.setAttribute("studioJson", json);
            req.getRequestDispatcher(STUDIO_JSP).forward(req, resp);
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

}
