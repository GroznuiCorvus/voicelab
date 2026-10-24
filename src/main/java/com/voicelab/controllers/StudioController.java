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
 * Роли «По ролям» вычисляются тем же правилом, что при начале игры (Round.assignRoles).
 */
@WebServlet("/studio/*")
public class StudioController extends HttpServlet {

    private static final String STUDIO_JSP = "/WEB-INF/views/studio.jsp";

    private final RoundDAO roundDAO = new RoundDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final UserDAO userDAO = new UserDAO();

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

            // ===== Роли и записанные реплики =====
            List<PackCharacter> characters = pack.getCharacters();
            Map<Integer, Integer> roles = Round.assignRoles(new ArrayList<>(players.keySet()), characters, round.getGameMode());
            List<Take> takes = takeDAO.findByRound(round.getId());
            StringBuilder list = new StringBuilder();
            List<Integer> mine = new ArrayList<>();
            for (int userId : players.keySet()) {
                User u = userDAO.findById(userId).orElse(null);
                if (u == null) continue;
                List<Integer> chars = charactersOf(userId, characters, roles, round.getGameMode());
                Set<Integer> recorded = takes.stream().filter(t -> t.getUserId() == userId).map(Take::getLineId).collect(Collectors.toSet());
                long total = pack.getLines().stream().filter(l -> chars.contains(l.getCharacterId())).count();
                long done = pack.getLines().stream().filter(l -> chars.contains(l.getCharacterId()) && recorded.contains(l.getId())).count();
                if (list.length() > 0) list.append(',');
                list.append("{\"id\":").append(userId).append(",\"name\":").append(JsonUtil.quote(u.getUsername()))
                        .append(",\"avatar\":").append(JsonUtil.quote(u.getAvatarKey())).append(",\"color\":").append(JsonUtil.quote(u.getColor()))
                        .append(",\"characters\":").append(chars).append(",\"lines\":").append(total).append(",\"recorded\":").append(done).append('}');
                if (userId == me.getId()) mine = chars;
            }
            Set<Integer> myRecorded = new HashSet<>();
            for (Take t : takes) if (t.getUserId() == me.getId()) myRecorded.add(t.getLineId());

            String json = "{\"roundId\":" + round.getId() + ",\"phase\":\"" + round.getPhase() + "\",\"mode\":\"" + round.getGameMode() + "\""
                    + ",\"packId\":" + pack.getId() + ",\"lobbyCode\":\"" + room.getJoinCode() + "\",\"me\":" + me.getId()
                    + ",\"role\":\"" + (player ? "PLAYER" : "SPECTATOR") + "\",\"myColor\":" + JsonUtil.quote(me.getColor())
                    + ",\"players\":[" + list + "],\"mine\":" + mine + ",\"recorded\":" + new ArrayList<>(myRecorded) + "}";
            req.setAttribute("round", round);
            req.setAttribute("room", room);
            req.setAttribute("pack", pack);
            req.setAttribute("studioJson", json);
            req.getRequestDispatcher(STUDIO_JSP).forward(req, resp);
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    /** Персонажи игрока: в параллельном режиме — все, «По ролям» — доставшиеся ему по Round.assignRoles. */
    static List<Integer> charactersOf(int userId, List<PackCharacter> characters, Map<Integer, Integer> roles, Round.GameMode mode) {
        return characters.stream().map(PackCharacter::getId)
                .filter(id -> mode == Round.GameMode.PARALLEL || Integer.valueOf(userId).equals(roles.get(id)))
                .collect(Collectors.toList());
    }

    /** Реплики игрока (для проверочной страницы и дня 15). */
    static List<PackLine> linesOf(Pack pack, List<Integer> characters) {
        return pack.getLines().stream().filter(l -> characters.contains(l.getCharacterId())).collect(Collectors.toList());
    }
}
