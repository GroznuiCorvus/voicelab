package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.LobbyState;
import com.voicelab.lobby.RoundService;
import com.voicelab.models.Pack;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 17: http://localhost:8080/VoiceLab/test/round
 * Три раунда параллельного режима на 3 игроков и зрителя через WebSocket лобби (как в браузерах):
 * запись и досрочное завершение ведущим, просмотр версий в случайном порядке без имён, переход по таймеру,
 * голосование (за себя нельзя, голосует и зритель), итоги и очки, таблица лидеров за 3 раунда,
 * «Следующий раунд» и «Завершить игру», страница итогов. Всё временное в конце удаляется.
 */
@WebServlet("/test/round")
public class RoundTestServlet extends HttpServlet {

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
        TestHttp.begin(out, "VoiceLab — тест параллельного режима", "День 17 — проверка параллельного режима с голосованием");

        String base = TestHttp.base(req);
        String ws = base.replaceFirst("^http", "ws");
        Room room = null;
        User temp = null;
        int shortPack = 0;
        List<Integer> rounds = new ArrayList<>();
        List<TestWsClient> clients = new ArrayList<>();
        try {
            User vm = userDAO.findByUsername("VoiceMaster").get();
            User admin = userDAO.findByUsername("Admin_Yuhnik").get();
            temp = new User("round" + (System.currentTimeMillis() % 1_000_000), "round" + System.nanoTime() + "@voicelab.test", User.Role.MAIN_USER, null);
            userDAO.create(temp, "secret123");
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String guestS = TestHttp.login(base, "Viewer_01", "guest123");
            String tmS = TestHttp.login(base, temp.getUsername(), "secret123");

            // короткий пак для проверки перехода по таймеру: сцена 6 с, одна реплика
            Pack sp = new Pack(vm.getId(), "Тест_раунда_короткий", "Sintel", "eRsGyueVLvQ", 0, 6);
            shortPack = packDAO.createWithContent(sp, Arrays.asList(new PackCharacter("Синтел", "#ff6fb1")),
                    Arrays.asList(new PackLine(0, 1.0, 3.0, "Я ищу дракона.")));
            packDAO.publish(shortPack);

            room = new Room("Тест раунда", null, Room.Privacy.PUBLIC, vm.getId());
            roomDAO.create(room);
            String url = ws + "/ws/lobby/" + room.getJoinCode();
            TestWsClient a = TestWsClient.open(url, vmS), b = TestWsClient.open(url, adS), c = TestWsClient.open(url, tmS), g = TestWsClient.open(url, guestS);
            clients.addAll(Arrays.asList(a, b, c, g));
            LobbyState lobby = LobbyManager.get().lobby(room.getJoinCode()).get();
            Thread.sleep(300);

            // ================= Раунд 1 =================
            out.println("<h3>Раунд 1: запись и досрочное завершение</h3><ol>");
            int r1 = startRound(lobby, a, vm, admin, temp, 8);
            rounds.add(r1);
            List<Integer> lines = lines(r1);
            take(base, vmS, r1, lines.get(0)); take(base, vmS, r1, lines.get(1));
            take(base, adS, r1, lines.get(0)); take(base, adS, r1, lines.get(1));
            take(base, tmS, r1, lines.get(0));                       // третий игрок записал не всё
            step(out, "Раунд " + r1 + " идёт: двое записали все реплики, третий — одну из двух; фаза остаётся «запись»",
                    roundDAO.findById(r1).get().getPhase() == Round.Phase.RECORDING);
            b.send("{\"type\":\"endRecording\"}");
            step(out, "Не ведущий завершить запись не может → «" + b.error() + "»", roundDAO.findById(r1).get().getPhase() == Round.Phase.RECORDING);
            a.send("{\"type\":\"endRecording\"}");
            Map<String, Object> ra = a.phase("REVIEW"), rb = b.phase("REVIEW"), rc = c.phase("REVIEW"), rg = g.phase("REVIEW");
            Set3 mine = new Set3(num(ra.get("mine")), num(rb.get("mine")), num(rc.get("mine")));
            step(out, "Ведущий завершил запись — у всех просмотр: версий " + num(ra.get("versions")) + ", у каждого игрока своя (" + mine + "), у зрителя — нет (" + num(rg.get("mine")) + ")",
                    num(ra.get("versions")) == 3 && mine.isPermutation() && num(rg.get("mine")) == -1);
            String raw = ra.toString();
            step(out, "Имена авторов скрыты: в сообщении просмотра нет ID и ников игроков, только дубли по версиям",
                    !raw.contains("VoiceMaster") && !raw.contains("Admin_Yuhnik") && !raw.contains("userId")
                            && ((List<Object>) ra.get("takes")).size() == 3);
            long lead = (long) (double) ra.get("startAt") - (long) (double) ra.get("serverNow");
            step(out, "Версия начинается у всех в один момент, назначенный сервером: через " + lead + " мс, одинаково у всех четверых",
                    lead > 1000 && ra.get("startAt").equals(rb.get("startAt")) && ra.get("startAt").equals(rg.get("startAt")));
            b.send("{\"type\":\"nextVersion\"}");
            String eNext = b.error();
            a.send("{\"type\":\"nextVersion\"}");
            Map<String, Object> v2 = b.await("round", m -> num(m.get("index")) == 1);
            a.send("{\"type\":\"nextVersion\"}");
            b.await("round", m -> num(m.get("index")) == 2);
            Reply early = TestHttp.get(base + "/results/" + r1, vmS);
            a.send("{\"type\":\"nextVersion\"}");
            Map<String, Object> voting = g.phase("VOTING");
            step(out, "Ведущий листает версии (не ведущему — «" + eNext + "»), после третьей — голосование: голосуют " + num(voting.get("voters")) + " (и зритель)",
                    v2 != null && voting != null && num(voting.get("voters")) == 4);
            step(out, "Пока идёт раунд, страница итогов недоступна (авторы ещё скрыты) → " + early.status, early.status == 409);

            out.println("</ol><h3>Раунд 1: голосование и итоги</h3><ol>");
            a.send("{\"type\":\"vote\",\"version\":" + num(ra.get("mine")) + "}");
            String self = a.error();
            a.send("{\"type\":\"vote\",\"version\":9}");
            String none = a.error();
            step(out, "Голос за свою версию → «" + self + "», за несуществующую → «" + none + "»",
                    "За свою версию голосовать нельзя".equals(self) && "Нет такой версии".equals(none));
            int vVM = version(r1, vm), vAd = version(r1, admin), vTm = version(r1, temp);
            a.send(vote(vAd)); c.send(vote(vAd)); g.send(vote(vVM));
            Map<String, Object> mid = a.await("round", m -> num(m.get("voted")) == 3);
            step(out, "Проголосовали 3 из 4 — ждём последнего, итогов ещё нет", mid != null && "VOTING".equals(mid.get("phase")));
            b.send(vote(vTm));
            Map<String, Object> res = c.phase("RESULTS");
            Map<Integer, Integer> s1 = roundDAO.scores(r1);
            step(out, "Проголосовали все — сразу итоги. Очки: Admin_Yuhnik " + s1.get(admin.getId()) + " (1 место, 2 голоса + 1 за все реплики), VoiceMaster "
                            + s1.get(vm.getId()) + " (2 место + 1), " + temp.getUsername() + " " + s1.get(temp.getId()) + " (2 место, не все реплики)",
                    res != null && s1.get(admin.getId()) == 4 && s1.get(vm.getId()) == 3 && s1.get(temp.getId()) == 2);
            List<Map<String, Object>> podium = (List<Map<String, Object>>) ((Map<String, Object>) res.get("results")).get("podium");
            step(out, "На пьедестале имена раскрыты: 1 место — " + podium.get(0).get("name") + ", дальше — " + podium.get(1).get("name") + " и " + podium.get(2).get("name") + " (общее 2 место)",
                    "Admin_Yuhnik".equals(podium.get(0).get("name")) && num(podium.get(1).get("place")) == 2 && num(podium.get(2).get("place")) == 2);
            Reply page = TestHttp.get(base + "/results/" + r1, vmS);
            Reply outsider = TestHttp.get(base + "/results/" + r1, guestS);
            step(out, "Страница итогов: участнику — " + page.status + ", зрителю (не играл) — " + outsider.status,
                    page.status == 200 && page.body.contains("Admin_Yuhnik") && outsider.status == 403);
            b.send("{\"type\":\"nextRound\"}");
            String eRound = b.error();
            a.send("{\"type\":\"nextRound\"}");
            Map<String, Object> fin = c.phase("FINISHED");
            step(out, "Следующий раунд начинает только ведущий (не ведущему — «" + eRound + "»); все возвращаются в лобби, отметки «Готов» сброшены",
                    fin != null && Boolean.FALSE.equals(fin.get("gameOver")) && !lobby.isStarted() && lobby.startProblem() != null
                            && roundDAO.findById(r1).get().getPhase() == Round.Phase.FINISHED);

            // ================= Раунд 2 =================
            out.println("</ol><h3>Раунд 2: игрок без дублей в просмотр не попадает</h3><ol>");
            drain(clients);
            int r2 = startRound(lobby, a, vm, admin, temp, 8);
            rounds.add(r2);
            lines = lines(r2);
            take(base, vmS, r2, lines.get(0)); take(base, vmS, r2, lines.get(1));
            take(base, adS, r2, lines.get(0)); take(base, adS, r2, lines.get(1));
            a.send("{\"type\":\"endRecording\"}");
            Map<String, Object> rev2 = c.phase("REVIEW");
            step(out, "Третий игрок ничего не записал — версий " + num(rev2.get("versions")) + ", его версии нет (mine = " + num(rev2.get("mine")) + ")",
                    num(rev2.get("versions")) == 2 && num(rev2.get("mine")) == -1);
            a.send("{\"type\":\"nextVersion\"}"); a.await("round", m -> num(m.get("index")) == 1);
            a.send("{\"type\":\"nextVersion\"}"); a.phase("VOTING");
            vVM = version(r2, vm); vAd = version(r2, admin);
            c.send(vote(vVM)); g.send(vote(vVM)); a.send(vote(vAd)); b.send(vote(vVM));
            a.phase("RESULTS");
            Map<Integer, Integer> s2 = roundDAO.scores(r2);
            step(out, "Итоги раунда 2: VoiceMaster " + s2.get(vm.getId()) + ", Admin_Yuhnik " + s2.get(admin.getId()) + ", " + temp.getUsername() + " " + s2.get(temp.getId()),
                    s2.get(vm.getId()) == 4 && s2.get(admin.getId()) == 3 && s2.get(temp.getId()) == 0);
            a.send("{\"type\":\"nextRound\"}");
            c.phase("FINISHED");

            // ================= Раунд 3 =================
            out.println("</ol><h3>Раунд 3: конец записи, таймер просмотра, конец игры</h3><ol>");
            drain(clients);
            int r3 = startRound(lobby, a, vm, admin, temp, shortPack);
            rounds.add(r3);
            int only = lines(r3).get(0);
            take(base, vmS, r3, only); take(base, adS, r3, only);
            Map<String, Object> rev3 = null;
            take(base, tmS, r3, only);                              // последний дубль — все записали всё
            rev3 = g.phase("REVIEW");
            step(out, "Все записали все реплики — просмотр начался сам, без ведущего", rev3 != null && num(rev3.get("index")) == 0);
            long t0 = System.currentTimeMillis();
            Map<String, Object> auto = g.await("round", m -> num(m.get("index")) == 1);
            if (auto == null) auto = g.await("round", m -> num(m.get("index")) == 1);
            long took = System.currentTimeMillis() - t0;
            step(out, "Версия кончилась — следующую сервер включил сам по таймеру (ScheduledExecutorService) через " + took + " мс (сцена 6 с + пауза)",
                    auto != null && took > 6000 && took < 12000);
            a.send("{\"type\":\"nextVersion\"}"); a.await("round", m -> num(m.get("index")) == 2);   // версий три
            a.send("{\"type\":\"nextVersion\"}"); a.phase("VOTING");
            vVM = version(r3, vm); vAd = version(r3, admin);
            g.send(vote(vAd)); c.send(vote(vAd));
            b.send("{\"type\":\"endVoting\"}");
            String eVote = b.error();
            a.send("{\"type\":\"endVoting\"}");
            Map<String, Object> res3 = a.phase("RESULTS");
            Map<Integer, Integer> s3 = roundDAO.scores(r3);
            step(out, "Ведущий подвёл итоги досрочно (проголосовали 2 из 4; не ведущему — «" + eVote + "»): Admin_Yuhnik " + s3.get(admin.getId())
                            + ", VoiceMaster " + s3.get(vm.getId()) + " (голосов нет — только очко за реплики)",
                    res3 != null && s3.get(admin.getId()) == 4 && s3.get(vm.getId()) == 1 && s3.get(temp.getId()) == 1);

            List<Map<String, Object>> board = (List<Map<String, Object>>) ((Map<String, Object>) res3.get("results")).get("leaderboard");
            Map<Integer, Integer> expected = new HashMap<>();
            for (Map<Integer, Integer> s : Arrays.asList(s1, s2, s3)) s.forEach((k, v) -> expected.merge(k, v, Integer::sum));
            boolean sums = board.size() == 3;
            StringBuilder text = new StringBuilder();
            for (Map<String, Object> row : board) {
                int id = num(row.get("id"));
                sums &= num(row.get("total")) == expected.get(id) && num(row.get("rounds")) == 3;
                text.append(row.get("name")).append(' ').append(num(row.get("total"))).append("; ");
            }
            step(out, "Таблица лидеров лобби суммирует очки за 3 раунда: " + text, sums && "Admin_Yuhnik".equals(board.get(0).get("name")));

            a.send("{\"type\":\"finishGame\"}");
            Map<String, Object> over = b.phase("FINISHED");
            step(out, "Ведущий завершил игру: у всех «конец игры», лобби закрыто (статус комнаты FINISHED)",
                    over != null && Boolean.TRUE.equals(over.get("gameOver")) && roomDAO.findById(room.getId()).get().getStatus() == Room.Status.FINISHED);
            Reply last = TestHttp.get(base + "/results/" + r3, adS);
            step(out, "Страница итогов игры: последний раунд и таблица лидеров (код " + last.status + ")",
                    last.status == 200 && last.body.contains("Таблица лидеров лобби") && last.body.contains(temp.getUsername()));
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
                if (shortPack > 0) packDAO.delete(shortPack);
                if (temp != null && temp.getId() > 0) userDAO.delete(temp.getId());
            } catch (Exception ignored) {
                // временные записи можно удалить вручную
            }
        }
        out.println("</body></html>");
    }

    // ======================== Вспомогательные методы ========================

    /** Игроки готовы, ведущий нажимает «Начать» по WebSocket; @return ID раунда */
    private int startRound(LobbyState lobby, TestWsClient host, User vm, User admin, User temp, int packId) throws Exception {
        LobbyManager.get().applySettings(lobby, vm.getId(), "PARALLEL", packId, false);
        for (User u : Arrays.asList(vm, admin, temp)) lobby.setReady(u.getId(), true);
        host.send("{\"type\":\"start\"}");
        host.await("state", m -> Boolean.TRUE.equals(m.get("started")));
        return lobby.getRoundId();
    }

    private List<Integer> lines(int roundId) throws Exception {
        List<Integer> ids = new ArrayList<>();
        for (PackLine l : packDAO.findLines(roundDAO.findById(roundId).get().getPackId())) ids.add(l.getId());
        return ids;
    }

    private int version(int roundId, User u) throws Exception {
        for (int i = 0; i < 3; i++) {
            try {
                if (RoundService.get().authorOf(roundId, i) == u.getId()) return i;
            } catch (IndexOutOfBoundsException e) {
                break;
            }
        }
        return -1;
    }

    private static String vote(int version) {
        return "{\"type\":\"vote\",\"version\":" + version + "}";
    }

    private static void drain(List<TestWsClient> clients) {
        clients.forEach(TestWsClient::drain);
    }

    private static int num(Object o) {
        return o instanceof Double ? (int) Math.round((Double) o) : -99;
    }

    /** Три номера «своих» версий — должны быть 0, 1, 2 в каком-то порядке. */
    private static final class Set3 {
        final int a, b, c;
        Set3(int a, int b, int c) { this.a = a; this.b = b; this.c = c; }
        boolean isPermutation() { return new HashSet<>(Arrays.asList(a, b, c)).equals(new HashSet<>(Arrays.asList(0, 1, 2))); }
        @Override public String toString() { return a + ", " + b + ", " + c; }
    }

    /** Дубль «WebM» из памяти, как его отправляет studio.js. */
    private static void take(String base, String cookie, int roundId, int lineId) throws IOException {
        byte[] data = new byte[12_000];
        new Random(lineId * 31L + cookie.hashCode()).nextBytes(data);
        byte[] head = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0x9F, 0x42, (byte) 0x86, (byte) 0x81, 0x01, 0x42, (byte) 0x82, (byte) 0x84, 'w', 'e', 'b', 'm'};
        System.arraycopy(head, 0, data, 0, head.length);
        String boundary = "----VoiceLabRound" + System.nanoTime();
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
        if (in != null) in.readAllBytes();
        con.disconnect();
        if (status != 201) throw new IOException("дубль не принят: " + status);
    }
}
