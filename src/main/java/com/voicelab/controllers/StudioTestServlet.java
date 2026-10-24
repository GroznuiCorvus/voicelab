package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyException;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.LobbyState;
import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 14: http://localhost:8080/VoiceLab/test/studio
 * Сценарий пака /api/packs/{id}/script, распределение ролей, создание раунда при начале игры в лобби,
 * доступ к студии /studio/{раунд} (игрок, зритель, посторонний), отметки «записано», скрипты студии.
 * Лобби запускаются прямо через LobbyManager (WebSocket проверен на /test/lobby); всё временное удаляется.
 */
@WebServlet("/test/studio")
public class StudioTestServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final RoundDAO roundDAO = new RoundDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();

    @Override
    @SuppressWarnings("unchecked")
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест студии записи", "День 14 — проверка студии записи: сценарий пака, роли, раунд, доступ");

        String base = TestHttp.base(req);
        String ctx = req.getContextPath();
        List<Room> rooms = new ArrayList<>();
        User temp = null;
        int draftId = 0;

        try {
            User vm = userDAO.findByUsername("VoiceMaster").get();
            User admin = userDAO.findByUsername("Admin_Yuhnik").get();
            User viewer = userDAO.findByUsername("Viewer_01").get();
            temp = new User("studio" + (System.currentTimeMillis() % 1_000_000), "studio" + System.nanoTime() + "@voicelab.test", User.Role.MAIN_USER, null);
            userDAO.create(temp, "secret123");
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String guestS = TestHttp.login(base, "Viewer_01", "guest123");
            String tempS = TestHttp.login(base, temp.getUsername(), "secret123");

            // ---------- Сценарий пака ----------
            out.println("<h3>Сценарий пака (/api/packs/{id}/script)</h3><ol>");
            Reply r = TestHttp.get(base + "/api/packs/6/script", vmS);
            Map<String, Object> script = (Map<String, Object>) JsonUtil.parse(r.body);
            List<Map<String, Object>> chars = (List<Map<String, Object>>) script.get("characters");
            List<Map<String, Object>> lines = (List<Map<String, Object>>) script.get("lines");
            step(out, "Пак 6 одним запросом: видео " + script.get("video") + ", фрагмент " + script.get("clipStart") + "–" + script.get("clipEnd")
                            + " с, персонажей " + chars.size() + ", реплик " + lines.size(),
                    r.status == 200 && "R6MlUcmOul8".equals(script.get("video")) && Double.valueOf(25).equals(script.get("clipStart"))
                            && chars.size() == 3 && lines.size() == 6);
            Object firstChar = chars.get(0).get("id");
            step(out, "Реплики по порядку, тайм-коды от начала фрагмента, персонаж — по ID: первая «" + lines.get(0).get("text") + "», "
                            + lines.get(0).get("start") + "–" + lines.get(0).get("end") + " с",
                    Double.valueOf(1.5).equals(lines.get(0).get("start")) && firstChar.equals(lines.get(0).get("character"))
                            && (double) lines.get(5).get("start") > (double) lines.get(0).get("start"));

            Pack draft = new Pack(vm.getId(), "Тест_студии_черновик", "Sintel", "eRsGyueVLvQ", 0, 20);
            draftId = packDAO.create(draft);
            Reply other = TestHttp.get(base + "/api/packs/" + draftId + "/script", tempS);   // обычный игрок, не автор и не администратор
            Reply own = TestHttp.get(base + "/api/packs/" + draftId + "/script", vmS);
            step(out, "Сценарий чужого черновика недоступен → " + other.status + ", свой — " + own.status, other.status == 404 && own.status == 200);

            // ---------- Распределение ролей ----------
            out.println("</ol><h3>Распределение ролей (Round.assignRoles)</h3><ol>");
            List<PackCharacter> three = packDAO.findCharacters(6);
            Map<Integer, Integer> roles = Round.assignRoles(Arrays.asList(admin.getId() + 100, admin.getId()), three, Round.GameMode.CHARACTER);
            step(out, "«По ролям», 3 персонажа и 2 игрока: персонажи по очереди, у первого игрока — 2 роли: " + roles,
                    roles.size() == 3 && roles.get(three.get(0).getId()) == admin.getId() && roles.get(three.get(1).getId()) == admin.getId() + 100
                            && roles.get(three.get(2).getId()) == admin.getId());
            step(out, "Параллельный режим: роли не распределяются — каждый озвучивает всю сцену",
                    Round.assignRoles(Arrays.asList(1, 2), three, Round.GameMode.PARALLEL).isEmpty());

            // ---------- Начало игры создаёт раунд ----------
            out.println("</ol><h3>Начало игры в лобби создаёт раунд</h3><ol>");
            LobbyState lobby = lobby(rooms, vm, 6, "CHARACTER", vm, admin, viewer);
            int roundId = LobbyManager.get().start(lobby, vm.getId());
            Round round = roundDAO.findById(roundId).orElse(null);
            Map<Integer, Integer> players = roundDAO.findPlayers(roundId);
            step(out, "Ведущий начал игру: раунд " + roundId + " в фазе " + (round == null ? "-" : round.getPhase()) + ", режим «По ролям», игроков "
                            + players.size() + " (зритель в раунд не входит)",
                    round != null && round.getPhase() == Round.Phase.RECORDING && round.getGameMode() == Round.GameMode.CHARACTER
                            && players.size() == 2 && !players.containsKey(viewer.getId()));
            step(out, "Первый персонаж игрока записан в round_players: " + players,
                    players.get(vm.getId()) != null && players.get(admin.getId()) != null);
            step(out, "Состояние лобби сообщает номер раунда — страницы переходят в студию",
                    lobby.toJson().contains("\"roundId\":" + roundId) && lobby.toJson().contains("\"started\":true"));

            LobbyState crowded = lobby(rooms, vm, 8, "CHARACTER", vm, admin, temp);
            String problem;
            try {
                LobbyManager.get().start(crowded, vm.getId());
                problem = null;
            } catch (LobbyException e) {
                problem = e.getMessage();
            }
            step(out, "«По ролям» с паком на 2 персонажа и 3 игроками не начать → «" + problem + "»",
                    problem != null && problem.startsWith("В паке 2 персонажа") && crowded.getRoundId() == 0);

            // ---------- Студия ----------
            out.println("</ol><h3>Студия (/studio/{раунд})</h3><ol>");
            r = TestHttp.get(base + "/studio/" + roundId, vmS);
            Map<String, Object> vmData = studioData(r);
            Map<String, Object> adData = studioData(TestHttp.get(base + "/studio/" + roundId, adS));
            List<Object> vmMine = (List<Object>) vmData.get("mine"), adMine = (List<Object>) adData.get("mine");
            step(out, "Игроки открывают студию: плеер, суфлёр, таймлайн; роли VoiceMaster — " + vmMine + ", Admin_Yuhnik — " + adMine,
                    r.status == 200 && r.body.contains("data-prompter") && r.body.contains("data-timeline")
                            && vmMine.size() + adMine.size() == 3 && vmMine.stream().noneMatch(adMine::contains));
            Reply guest = TestHttp.get(base + "/studio/" + roundId, guestS);
            step(out, "Гость из лобби смотрит студию зрителем (код " + guest.status + ")",
                    guest.status == 200 && "SPECTATOR".equals(studioData(guest).get("role")) && ((List<Object>) studioData(guest).get("mine")).isEmpty());
            Reply outsider = TestHttp.get(base + "/studio/" + roundId, tempS);
            Reply missing = TestHttp.get(base + "/studio/999999", vmS);
            Reply anon = TestHttp.get(base + "/studio/" + roundId, null);
            step(out, "Постороннему — " + outsider.status + ", несуществующий раунд — " + missing.status + ", без входа — " + anon.location,
                    outsider.status == 403 && missing.status == 404 && anon.status == 302 && anon.location.startsWith(ctx + "/login"));

            int firstLine = packDAO.findLines(6).stream().filter(l -> vmMine.contains((double) l.getCharacterId())).findFirst().get().getId();
            takeDAO.save(new Take(roundId, vm.getId(), firstLine, "/media/takes/test.webm", 2000));
            vmData = studioData(TestHttp.get(base + "/studio/" + roundId, vmS));
            Map<String, Object> vmRow = ((List<Map<String, Object>>) vmData.get("players")).stream()
                    .filter(p -> ((Double) p.get("id")).intValue() == vm.getId()).findFirst().get();
            step(out, "Записанный дубль отмечен: реплика " + firstLine + " в «записано», у VoiceMaster " + ((Double) vmRow.get("recorded")).intValue() + " из " + ((Double) vmRow.get("lines")).intValue(),
                    ((List<Object>) vmData.get("recorded")).contains((double) firstLine) && ((Double) vmRow.get("recorded")) == 1.0);

            LobbyState parallel = lobby(rooms, vm, 6, "PARALLEL", vm, admin);
            int parallelRound = LobbyManager.get().start(parallel, vm.getId());
            Map<String, Object> par = studioData(TestHttp.get(base + "/studio/" + parallelRound, adS));
            step(out, "Параллельный режим: у каждого игрока все 3 персонажа сцены", ((List<Object>) par.get("mine")).size() == 3
                    && "PARALLEL".equals(par.get("mode")));

            // ---------- Скрипты студии ----------
            out.println("</ol><h3>Скрипты студии</h3><ol>");
            Reply p = TestHttp.get(base + "/js/player.js", null);
            Reply pr = TestHttp.get(base + "/js/prompter.js", null);
            Reply tl = TestHttp.get(base + "/js/timeline.js", null);
            Reply st = TestHttp.get(base + "/js/studio.js", null);
            step(out, "player.js, prompter.js, timeline.js и studio.js отдаются в UTF-8",
                    p.status == 200 && p.body.contains("VLPlayer") && p.body.contains("плавно приглушить")
                            && pr.body.contains("VLPrompter") && tl.body.contains("VLTimeline") && st.body.contains("/script"));
            step(out, "Приглушение оригинала — до 10 %, плавно за 250 мс", p.body.contains("DUCK_LEVEL = 0.1") && p.body.contains("FADE_MS = 250"));
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>");
        } finally {
            for (Room room : rooms) {
                LobbyManager.get().forget(room.getJoinCode());
                try { roomDAO.delete(room.getId()); } catch (Exception ignored) { /* удалить вручную */ }
            }
            try { if (draftId > 0) packDAO.delete(draftId); } catch (Exception ignored) { /* удалить вручную */ }
            try { if (temp != null && temp.getId() > 0) userDAO.delete(temp.getId()); } catch (Exception ignored) { /* удалить вручную */ }
        }
        out.println("</body></html>");
    }

    /** Лобби с паком и режимом, в которое вошли пользователи (первый — ведущий); игроки отмечены «Готов». */
    private LobbyState lobby(List<Room> rooms, User owner, int packId, String mode, User... members) throws Exception {
        Room room = new Room("Тест студии", null, Room.Privacy.PUBLIC, owner.getId());
        roomDAO.create(room);
        rooms.add(room);
        LobbyState state = LobbyManager.get().lobby(room.getJoinCode()).get();
        for (User u : members) state.join(u);
        LobbyManager.get().applySettings(state, owner.getId(), mode, packId, false);
        for (User u : members) {
            if (!u.isGuest()) state.setReady(u.getId(), true);
        }
        return state;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> studioData(Reply r) {
        Matcher m = Pattern.compile("<script type=\"application/json\" id=\"studio-data\">(.*?)</script>", Pattern.DOTALL).matcher(r.body);
        return m.find() ? (Map<String, Object>) JsonUtil.parse(m.group(1)) : java.util.Collections.emptyMap();
    }
}
