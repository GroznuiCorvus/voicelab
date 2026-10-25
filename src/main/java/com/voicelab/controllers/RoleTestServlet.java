package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.DubDAO;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.LobbyState;
import com.voicelab.lobby.RoundService;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.PackLine;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.util.UploadStorage;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 18: http://localhost:8080/VoiceLab/test/roles
 * Режим «По ролям» через WebSocket лобби, как в браузерах: выбор ролей (кто первый, переназначение ведущим, «Случайно»),
 * сцена с тремя персонажами и двумя игроками (третья роль — оригиналом), запись по очереди диалога, переписывание
 * до передачи хода, пропуск реплики ведущим, выход игрока посреди записи, совместный просмотр с реакциями без голосования,
 * «Сохранить в мои озвучки», лишний игрок — зритель. Всё временное в конце удаляется.
 */
@WebServlet("/test/roles")
public class RoleTestServlet extends HttpServlet {

    private static final int PACK3 = 6;     // «Кролик и робот»: 3 персонажа, 6 реплик
    private static final int PACK2 = 8;     // 2 персонажа, 2 реплики

    private final UserDAO userDAO = new UserDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final RoundDAO roundDAO = new RoundDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final DubDAO dubDAO = new DubDAO();

    @Override
    @SuppressWarnings("unchecked")
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест режима «По ролям»", "День 18 — проверка режима «По ролям»");

        String base = TestHttp.base(req);
        String ws = base.replaceFirst("^http", "ws");
        Room room = null;
        User temp = null;
        List<Integer> rounds = new ArrayList<>();
        List<TestWsClient> clients = new ArrayList<>();
        try {
            User vm = userDAO.findByUsername("VoiceMaster").get();
            User admin = userDAO.findByUsername("Admin_Yuhnik").get();
            temp = new User("roles" + (System.currentTimeMillis() % 1_000_000), "roles" + System.nanoTime() + "@voicelab.test", User.Role.MAIN_USER, null);
            userDAO.create(temp, "secret123");
            final int tempId = temp.getId();
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String guestS = TestHttp.login(base, "Viewer_01", "guest123");
            String tmS = TestHttp.login(base, temp.getUsername(), "secret123");
            List<PackCharacter> chars = packDAO.findCharacters(PACK3);
            int c1 = chars.get(0).getId(), c2 = chars.get(1).getId(), c3 = chars.get(2).getId();

            room = new Room("Тест ролей", null, Room.Privacy.PUBLIC, vm.getId());
            roomDAO.create(room);
            String url = ws + "/ws/lobby/" + room.getJoinCode();
            TestWsClient a = TestWsClient.open(url, vmS), b = TestWsClient.open(url, adS), c = TestWsClient.open(url, tmS), g = TestWsClient.open(url, guestS);
            clients.addAll(Arrays.asList(a, b, c, g));
            LobbyState lobby = LobbyManager.get().lobby(room.getJoinCode()).get();
            Thread.sleep(300);

            // ================= Выбор ролей в лобби =================
            out.println("<h3>Выбор ролей в лобби (RoleAssignmentService)</h3><ol>");
            a.send("{\"type\":\"settings\",\"mode\":\"CHARACTER\",\"packId\":" + PACK3 + ",\"streamerMode\":false}");
            Map<String, Object> s = b.await("state", m -> ((List<Object>) m.get("characters")).size() == 3);
            step(out, "Ведущий выбрал «По ролям» и пак на 3 персонажа — в состоянии лобби 3 свободные роли",
                    s != null && roles(s).stream().allMatch(r -> r.get("player") == null));
            b.send(claim(c1));
            s = a.await("state", m -> owner(m, c1) == admin.getId());
            step(out, "Admin_Yuhnik взял роль «" + chars.get(0).getName() + "» — её видят все", s != null);
            c.send(claim(c1));
            String taken = c.error();
            g.send(claim(c2));
            String spectator = g.error();
            step(out, "Занятую роль не взять → «" + taken + "»; зритель роль не берёт → «" + spectator + "»",
                    "Эту роль уже взял другой игрок".equals(taken) && "Зритель не озвучивает персонажей".equals(spectator));
            b.send(claim(c2));
            s = a.await("state", m -> owner(m, c2) == admin.getId());
            step(out, "Взяв другую роль, игрок освобождает прежнюю — у игрока одна роль",
                    s != null && owner(s, c1) == 0);
            b.send(assign(c3, tempId));
            String notHost = b.error();
            a.send(assign(c3, tempId));
            s = c.await("state", m -> owner(m, c3) == tempId);
            step(out, "Переназначать роли может только ведущий (иначе — «" + notHost + "»); ведущий отдал роль игроку " + temp.getUsername(),
                    s != null && "Переназначать роли может только ведущий".equals(notHost));
            a.send("{\"type\":\"randomRoles\"}");
            s = g.await("state", m -> roles(m).stream().allMatch(r -> r.get("player") != null));
            HashSet<Integer> owners = new HashSet<>();
            if (s != null) roles(s).forEach(r -> owners.add(num(r.get("player"))));
            step(out, "«Случайно»: 3 игрока получили 3 разных персонажа — " + owners,
                    owners.equals(new HashSet<>(Arrays.asList(vm.getId(), admin.getId(), tempId))));
            a.send("{\"type\":\"settings\",\"mode\":\"CHARACTER\",\"packId\":" + PACK2 + ",\"streamerMode\":false}");
            s = b.await("state", m -> ((List<Object>) m.get("characters")).size() == 2);
            step(out, "Ведущий сменил пак — роли раздаются заново (2 свободные)", s != null && roles(s).stream().allMatch(r -> r.get("player") == null));
            a.send("{\"type\":\"settings\",\"mode\":\"PARALLEL\",\"packId\":" + PACK3 + ",\"streamerMode\":false}");
            b.await("state", m -> "PARALLEL".equals(((Map<String, Object>) m.get("settings")).get("mode")));
            b.send(claim(c1));
            String parallel = b.error();
            step(out, "В параллельном режиме ролей нет → «" + parallel + "»", "Роли выбирают только в режиме «По ролям»".equals(parallel));

            // ================= Раунд 1: 3 персонажа, 2 игрока =================
            out.println("</ol><h3>Раунд 1: три персонажа, два игрока — запись по очереди</h3><ol>");
            c.send("{\"type\":\"leave\"}");
            a.send("{\"type\":\"settings\",\"mode\":\"CHARACTER\",\"packId\":" + PACK3 + ",\"streamerMode\":false}");
            a.await("state", m -> ((List<Object>) m.get("characters")).size() == 3 && ((List<Object>) m.get("players")).size() == 3);
            a.send(claim(c1));
            b.send(claim(c2));
            a.await("state", m -> owner(m, c1) == vm.getId() && owner(m, c2) == admin.getId());
            lobby.setReady(vm.getId(), true);
            lobby.setReady(admin.getId(), true);
            drain(clients);
            a.send("{\"type\":\"start\"}");
            a.await("state", m -> Boolean.TRUE.equals(m.get("started")));
            int r1 = lobby.getRoundId();
            rounds.add(r1);
            Map<Integer, Integer> players = roundDAO.findPlayers(r1);
            step(out, "Раунд " + r1 + " начат: в round_players роли из лобби — VoiceMaster «" + chars.get(0).getName() + "», Admin_Yuhnik «"
                            + chars.get(1).getName() + "»; «" + chars.get(2).getName() + "» без игрока",
                    players.size() == 2 && players.get(vm.getId()) == c1 && players.get(admin.getId()) == c2);

            List<PackLine> lines = packDAO.findLines(PACK3);
            List<Integer> queue = new ArrayList<>();
            for (PackLine l : lines) if (l.getCharacterId() != c3) queue.add(l.getId());
            Map<String, Object> st = state(r1, admin);
            List<Map<String, Object>> q = (List<Map<String, Object>>) st.get("queue");
            step(out, "Очередь — " + q.size() + " реплик из " + lines.size() + " по порядку диалога: реплика третьего персонажа звучит оригиналом; ход у VoiceMaster",
                    q.size() == 5 && num(q.get(0).get("lineId")) == queue.get(0) && num(turn(st).get("player")) == vm.getId()
                            && "current".equals(q.get(0).get("status")));

            Reply early = upload(base, adS, r1, queue.get(1));
            step(out, "Свою реплику не в свой ход не записать → " + early.status + " «" + error(early) + "»",
                    early.status == 409 && "Сейчас очередь другой реплики".equals(error(early)));
            drain(clients);
            a.send("{\"type\":\"turnStart\"}");
            Map<String, Object> tb = round(b, m -> turn(m) != null && (Double) turn(m).get("startAt") > 0);
            Map<String, Object> tg = round(g, m -> turn(m) != null && (Double) turn(m).get("startAt") > 0);
            step(out, "VoiceMaster начал запись — остальным пришёл момент начала (startAt), видео у них идёт вместе с ним",
                    tb != null && tg != null && turn(tb).get("startAt").equals(turn(tg).get("startAt")));
            Reply t1 = upload(base, vmS, r1, queue.get(0));
            Map<String, Object> heard = round(b, m -> turn(m) != null && Boolean.TRUE.equals(turn(m).get("recorded")));
            List<Object> dub = heard == null ? null : (List<Object>) ((Map<String, Object>) heard.get("dub")).get("takes");
            step(out, "Дубль принят (" + t1.status + ") — партнёр сразу получил его в общей озвучке (дублей: " + (dub == null ? "-" : dub.size()) + ")",
                    t1.status == 201 && dub != null && dub.size() == 1);
            Reply again = upload(base, vmS, r1, queue.get(0));
            b.send("{\"type\":\"passTurn\"}");
            String foreign = b.error();
            step(out, "Пока ход не передан, реплику можно переписать (" + again.status + ", replaced); передать чужой ход нельзя → «" + foreign + "»",
                    again.status == 201 && again.body.contains("\"replaced\":true") && foreign != null && foreign.startsWith("Передать ход может только"));
            a.send("{\"type\":\"passTurn\"}");
            Map<String, Object> t2 = round(b, m -> turn(m) != null && num(turn(m).get("index")) == 1);
            Reply late = upload(base, vmS, r1, queue.get(0));
            step(out, "«Дальше» — ход у Admin_Yuhnik; переписать прошлую реплику уже нельзя → «" + error(late) + "»",
                    t2 != null && num(turn(t2).get("player")) == admin.getId() && late.status == 409
                            && error(late).startsWith("Ход уже перешёл дальше"));
            b.send("{\"type\":\"passTurn\"}");
            String empty = b.error();
            upload(base, adS, r1, queue.get(1));
            b.send("{\"type\":\"passTurn\"}");
            Map<String, Object> t3 = round(a, m -> turn(m) != null && num(turn(m).get("index")) == 2);
            step(out, "Без дубля ход не передать («" + empty + "»); записал — ход снова у VoiceMaster",
                    t3 != null && num(turn(t3).get("player")) == vm.getId() && empty != null && empty.startsWith("Сначала запишите"));

            out.println("</ol><h3>Раунд 1: пропуск реплики и выход игрока</h3><ol>");
            b.send("{\"type\":\"skipLine\"}");
            String skipNotHost = b.error();
            a.send("{\"type\":\"skipLine\"}");
            Map<String, Object> t4 = round(b, m -> turn(m) != null && num(turn(m).get("index")) == 3);
            List<Map<String, Object>> q4 = t4 == null ? null : (List<Map<String, Object>>) t4.get("queue");
            step(out, "Ведущий пропустил застрявшую реплику — она звучит оригиналом, ход у Admin_Yuhnik (не ведущему — «" + skipNotHost + "»)",
                    q4 != null && "skipped".equals(q4.get(2).get("status")) && num(turn(t4).get("player")) == admin.getId());
            drain(clients);
            b.send("{\"type\":\"leave\"}");
            Map<String, Object> t5 = round(a, m -> turn(m) != null && num(turn(m).get("index")) == 4);
            step(out, "Admin_Yuhnik вышел посреди записи — раунд не остановился: его реплика пропущена (оригинал), ход у VoiceMaster",
                    t5 != null && "RECORDING".equals(t5.get("phase")) && num(turn(t5).get("player")) == vm.getId()
                            && "skipped".equals(((List<Map<String, Object>>) t5.get("queue")).get(3).get("status")));
            upload(base, vmS, r1, queue.get(4));
            drain(clients);
            a.send("{\"type\":\"passTurn\"}");
            Map<String, Object> review = round(g, m -> "REVIEW".equals(m.get("phase")));
            List<Map<String, Object>> versions = review == null ? null : (List<Map<String, Object>>) review.get("takes");
            List<Map<String, Object>> joint = versions == null ? null : (List<Map<String, Object>>) versions.get(0).get("takes");
            step(out, "Очередь пройдена — совместный просмотр одной общей озвучки: версий " + (review == null ? "-" : num(review.get("versions")))
                            + ", дублей " + (joint == null ? "-" : joint.size()) + " (пропущенные и реплика без игрока — оригиналом)",
                    review != null && Boolean.TRUE.equals(review.get("joint")) && num(review.get("versions")) == 1 && joint.size() == 3
                            && joint.stream().allMatch(t -> t.containsKey("latencyMs")));

            out.println("</ol><h3>Раунд 1: реакции, итоги без голосования, «Мои озвучки»</h3><ol>");
            g.send("{\"type\":\"react\",\"kind\":\"laugh\"}");
            Map<String, Object> rx = a.await("reaction", m -> true);
            g.send("{\"type\":\"react\",\"kind\":\"laugh\"}");
            String fast = g.error();
            a.send("{\"type\":\"react\",\"kind\":\"poo\"}");
            String unknown = a.error();
            step(out, "Зритель отреагировал «laugh» — пришло всем (" + (rx == null ? "-" : rx.get("name")) + "); чаще 0,4 с — «" + fast + "», неизвестная — «" + unknown + "»",
                    rx != null && "laugh".equals(rx.get("kind")) && "Viewer_01".equals(rx.get("name")) && "Не так быстро".equals(fast)
                            && "Неизвестная реакция".equals(unknown));
            a.send("{\"type\":\"vote\",\"version\":0}");
            String noVote = a.error();
            a.send("{\"type\":\"nextVersion\"}");
            Map<String, Object> res = round(g, m -> "RESULTS".equals(m.get("phase")));
            Map<String, Object> results = res == null ? null : (Map<String, Object>) res.get("results");
            List<Map<String, Object>> cast = results == null ? null : (List<Map<String, Object>>) results.get("cast");
            step(out, "Голосования нет («" + noVote + "»); после просмотра — сразу итоги: кто кого озвучивал, «" + chars.get(2).getName() + "» — оригинал, реакций laugh: "
                            + (results == null ? "-" : num(((Map<String, Object>) results.get("reactions")).get("laugh"))),
                    cast != null && cast.size() == 3 && cast.get(2).get("player") == null && cast.get(0).get("player") != null
                            && noVote != null && noVote.contains("голосования нет") && num(((Map<String, Object>) results.get("reactions")).get("laugh")) == 1);
            int savedBefore = dubDAO.savedRounds(vm.getId()).size();
            Reply save = TestHttp.post(base + "/api/dubs", vmS, "roundId", String.valueOf(r1), "saved", "true");
            Reply guestSave = TestHttp.post(base + "/api/dubs", guestS, "roundId", String.valueOf(r1), "saved", "true");
            Reply tab = TestHttp.get(base + "/api/packs?tab=dubs", vmS);
            step(out, "«Сохранить в мои озвучки» (" + save.status + ") — озвучка во вкладке «Мои озвучки», карточка ведёт к итогам раунда; зрителю — " + guestSave.status,
                    save.status == 200 && dubDAO.isSaved(vm.getId(), r1) && guestSave.status == 403
                            && tab.body.contains("/results/" + r1) && tab.body.contains("\"dubs\":" + (savedBefore + 1)));
            Reply page = TestHttp.get(base + "/results/" + r1, vmS);
            step(out, "Страница итогов: пересмотр общей озвучки, кто кого озвучивал, кнопка «Сохранено» (код " + page.status + ")",
                    page.status == 200 && page.body.contains("data-dub-replay") && page.body.contains("оригинальный голос")
                            && page.body.contains("Сохранено в «Мои озвучки»"));

            // ================= Раунд 2: игроков больше, чем персонажей =================
            out.println("</ol><h3>Раунд 2: игроков больше, чем персонажей</h3><ol>");
            a.send("{\"type\":\"nextRound\"}");
            a.await("state", m -> Boolean.FALSE.equals(m.get("started")));
            TestWsClient bb = TestWsClient.open(url, adS), cc = TestWsClient.open(url, tmS);
            clients.addAll(Arrays.asList(bb, cc));
            Thread.sleep(300);
            a.send("{\"type\":\"settings\",\"mode\":\"CHARACTER\",\"packId\":" + PACK2 + ",\"streamerMode\":false}");
            a.await("state", m -> ((List<Object>) m.get("characters")).size() == 2);
            for (User u : Arrays.asList(vm, admin, temp)) lobby.setReady(u.getId(), true);
            String problem = lobby.startProblem();
            drain(clients);
            a.send("{\"type\":\"start\"}");
            a.await("state", m -> Boolean.TRUE.equals(m.get("started")));
            int r2 = lobby.getRoundId();
            rounds.add(r2);
            Map<Integer, Integer> p2 = roundDAO.findPlayers(r2);
            int extra = Arrays.asList(vm.getId(), admin.getId(), tempId).stream().filter(id -> !p2.containsKey(id)).findFirst().orElse(0);
            Reply extraStudio = TestHttp.get(base + "/studio/" + r2, extra == tempId ? tmS : extra == admin.getId() ? adS : vmS);
            step(out, "3 игрока и 2 персонажа — игру можно начать (" + (problem == null ? "ограничения нет" : problem) + "): роли получили двое, лишний смотрит студию зрителем",
                    problem == null && p2.size() == 2 && extra != 0 && extraStudio.status == 200 && extraStudio.body.contains("\"role\":\"SPECTATOR\""));
            // оба игрока по очереди записывают свои реплики и передают ход
            Map<Integer, String> cookies = new java.util.HashMap<>();
            cookies.put(vm.getId(), vmS); cookies.put(admin.getId(), adS); cookies.put(tempId, tmS);
            Map<Integer, TestWsClient> sockets = new java.util.HashMap<>();
            sockets.put(vm.getId(), a); sockets.put(admin.getId(), bb); sockets.put(tempId, cc);
            for (int i = 0; i < 2; i++) {
                Map<String, Object> cur = state(r2, vm);
                int owner = num(turn(cur).get("player")), line = num(turn(cur).get("lineId"));
                upload(base, cookies.get(owner), r2, line);
                sockets.get(owner).send("{\"type\":\"passTurn\"}");
                final int next = i + 1;
                if (next < 2) round(a, m -> turn(m) != null && num(turn(m).get("index")) == next);
            }
            Map<String, Object> rev2 = round(a, m -> "REVIEW".equals(m.get("phase")));
            a.send("{\"type\":\"nextVersion\"}");
            Map<String, Object> res2 = round(a, m -> "RESULTS".equals(m.get("phase")));
            Map<Integer, Integer> sc = roundDAO.scores(r2);
            step(out, "Оба озвучили всех персонажей — общий просмотр и итоги; очко за все реплики у обоих: " + sc,
                    rev2 != null && res2 != null && sc.values().stream().filter(v -> v == 1).count() == 2);
            a.send("{\"type\":\"finishGame\"}");
            Map<String, Object> over = round(cc, m -> "FINISHED".equals(m.get("phase")));
            step(out, "Ведущий завершил игру — лобби закрыто", over != null && roomDAO.findById(room.getId()).get().getStatus() == Room.Status.FINISHED);
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>");
        } finally {
            clients.forEach(TestWsClient::close);
            try {
                for (int r : rounds) {
                    for (Take t : takeDAO.findByRound(r)) UploadStorage.delete(t.getFileUrl());
                    RoundService.get().forget(r);
                }
                if (room != null) {
                    LobbyManager.get().forget(room.getJoinCode());
                    roomDAO.delete(room.getId());
                }
                if (temp != null && temp.getId() > 0) userDAO.delete(temp.getId());
            } catch (Exception ignored) {
                // временные записи можно удалить вручную
            }
        }
        out.println("</body></html>");
    }

    // ======================== Вспомогательные методы ========================

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> roles(Map<String, Object> state) {
        return (List<Map<String, Object>>) state.get("characters");
    }

    private static int owner(Map<String, Object> state, int characterId) {
        return roles(state).stream().filter(r -> num(r.get("id")) == characterId).map(r -> r.get("player") == null ? 0 : num(r.get("player")))
                .findFirst().orElse(-1);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> turn(Map<String, Object> round) {
        return (Map<String, Object>) round.get("turn");
    }

    private static Map<String, Object> round(TestWsClient client, java.util.function.Predicate<Map<String, Object>> condition) throws InterruptedException {
        return client.await("round", condition);
    }

    /** Состояние раунда «как у игрока» прямо из RoundService. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> state(int roundId, User u) throws Exception {
        return (Map<String, Object>) com.voicelab.util.JsonUtil.parse(RoundService.get().stateFor(roundId, u.getId()));
    }

    private static String claim(int characterId) {
        return "{\"type\":\"claimRole\",\"character\":" + characterId + "}";
    }

    private static String assign(int characterId, int userId) {
        return "{\"type\":\"assignRole\",\"character\":" + characterId + ",\"player\":" + userId + "}";
    }

    private static String error(Reply r) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"error\":\"([^\"]*)\"").matcher(r.body);
        return m.find() ? m.group(1) : "";
    }

    private static void drain(List<TestWsClient> clients) {
        clients.forEach(TestWsClient::drain);
    }

    private static int num(Object o) {
        return o instanceof Double ? (int) Math.round((Double) o) : -99;
    }

    /** Дубль «WebM» из памяти, как его отправляет studio.js; @return ответ сервера */
    private static Reply upload(String base, String cookie, int roundId, int lineId) throws IOException {
        byte[] data = new byte[12_000];
        new Random(lineId * 31L + cookie.hashCode() + System.nanoTime()).nextBytes(data);
        byte[] head = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0x9F, 0x42, (byte) 0x86, (byte) 0x81, 0x01, 0x42, (byte) 0x82, (byte) 0x84, 'w', 'e', 'b', 'm'};
        System.arraycopy(head, 0, data, 0, head.length);
        String boundary = "----VoiceLabRoles" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        String[][] fields = {{"roundId", String.valueOf(roundId)}, {"lineId", String.valueOf(lineId)}, {"durationMs", "1500"}, {"offsetMs", "300"}};
        for (String[] f : fields) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + f[0] + "\"\r\n\r\n" + f[1] + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"take.webm\"\r\nContent-Type: audio/webm\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(data);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpURLConnection con = (HttpURLConnection) new URL(base + "/api/takes").openConnection();
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Cookie", cookie);
        con.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        try (OutputStream os = con.getOutputStream()) {
            body.writeTo(os);
        }
        int status = con.getResponseCode();
        InputStream in = status >= 400 ? con.getErrorStream() : con.getInputStream();
        String text = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        con.disconnect();
        return new Reply(status, text, null, null);
    }
}
