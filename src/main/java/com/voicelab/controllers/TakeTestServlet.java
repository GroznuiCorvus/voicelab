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
import com.voicelab.models.Pack;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.RoundProgress;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.util.DBConnection;
import com.voicelab.util.UploadStorage;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 15: http://localhost:8080/VoiceLab/test/takes
 * Приём дублей /api/takes: своя реплика, перезапись (одна запись на реплику), чужая реплика, посторонний и зритель,
 * тип и размер файла, длительность; ход записи /api/rounds/{id}; конец записи, когда все записали свои реплики
 * (таймера нет); отдача дубля с перемоткой; калибровка задержки /api/latency.
 * Раунд «По ролям» на паке 6 (3 персонажа) с VoiceMaster и Admin_Yuhnik; файлы — «WebM» из памяти. Всё временное удаляется.
 */
@WebServlet("/test/takes")
public class TakeTestServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final RoundDAO roundDAO = new RoundDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест записи реплик", "День 15 — проверка записи реплик: дубли, перезапись, роли, конец записи");

        String base = TestHttp.base(req);
        Room room = null, roles = null;
        User temp = null;
        int roundId = 0;

        try {
            User vm = userDAO.findByUsername("VoiceMaster").get();
            User admin = userDAO.findByUsername("Admin_Yuhnik").get();
            User viewer = userDAO.findByUsername("Viewer_01").get();
            temp = new User("takes" + (System.currentTimeMillis() % 1_000_000), "takes" + System.nanoTime() + "@voicelab.test", User.Role.MAIN_USER, null);
            userDAO.create(temp, "secret123");
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String guestS = TestHttp.login(base, "Viewer_01", "guest123");
            String tempS = TestHttp.login(base, temp.getUsername(), "secret123");

            // Лобби в параллельном режиме с паком 8: ведущий начинает игру — создаётся раунд.
            // С 18-го дня «По ролям» записывают по очереди диалога — это проверяет /test/roles; здесь порядок свободный.
            room = new Room("Тест записи", null, Room.Privacy.PUBLIC, vm.getId());
            roomDAO.create(room);
            LobbyState lobby = LobbyManager.get().lobby(room.getJoinCode()).get();
            lobby.join(vm);
            lobby.join(admin);
            lobby.join(viewer);
            LobbyManager.get().applySettings(lobby, vm.getId(), "PARALLEL", 8, false);
            lobby.setReady(vm.getId(), true);
            lobby.setReady(admin.getId(), true);
            roundId = LobbyManager.get().start(lobby, vm.getId());
            Round round = roundDAO.findById(roundId).get();
            Pack pack = packDAO.findById(8, 0).get();
            RoundProgress progress0 = new RoundProgress(round, pack, roundDAO.findPlayers(roundId), new ArrayList<>());
            List<Integer> vmLines = new ArrayList<>(progress0.of(vm.getId()).lines);
            List<Integer> adLines = new ArrayList<>(progress0.of(admin.getId()).lines);
            byte[] webm = fakeWebm(40_000);

            // Второй раунд — «По ролям» с паком 6: у каждого игрока свой персонаж
            roles = new Room("Тест записи по ролям", null, Room.Privacy.PUBLIC, vm.getId());
            roomDAO.create(roles);
            LobbyState rolesLobby = LobbyManager.get().lobby(roles.getJoinCode()).get();
            rolesLobby.join(vm);
            rolesLobby.join(admin);
            LobbyManager.get().applySettings(rolesLobby, vm.getId(), "CHARACTER", 6, false);
            rolesLobby.setReady(vm.getId(), true);
            rolesLobby.setReady(admin.getId(), true);
            int rolesRound = LobbyManager.get().start(rolesLobby, vm.getId());
            RoundProgress byRole = new RoundProgress(roundDAO.findById(rolesRound).get(), packDAO.findById(6, 0).get(), roundDAO.findPlayers(rolesRound), new ArrayList<>());
            int adRoleLine = byRole.of(admin.getId()).lines.iterator().next();

            out.println("<h3>Дубль своей реплики (/api/takes)</h3><ol>");
            step(out, "Раунд " + roundId + ", параллельный режим: у VoiceMaster реплик " + vmLines.size() + ", у Admin_Yuhnik — " + adLines.size() + " (вся сцена)",
                    vmLines.size() == 2 && adLines.size() == 2);
            Reply r = take(base, vmS, roundId, vmLines.get(0), 2500, 300, "take.webm", "audio/webm;codecs=opus", webm);
            Optional<Take> first = takeDAO.find(roundId, vm.getId(), vmLines.get(0));
            step(out, "Дубль первой реплики принят (код " + r.status + "): " + r.body,
                    r.status == 201 && r.body.contains("\"recorded\":1,\"total\":2") && first.isPresent()
                            && UploadStorage.resolve(first.get().getFileUrl()).isPresent() && first.get().getOffsetMs() == 300);

            r = take(base, vmS, roundId, vmLines.get(0), 2400, 250, "take.webm", "audio/webm", fakeWebm(30_000));
            Optional<Take> again = takeDAO.find(roundId, vm.getId(), vmLines.get(0));
            step(out, "Перезапись заменила дубль: тот же ID " + (again.map(Take::getId).orElse(0)) + ", старый файл удалён, в базе одна запись на реплику",
                    r.status == 201 && r.body.contains("\"replaced\":true") && again.isPresent() && again.get().getId() == first.get().getId()
                            && !UploadStorage.resolve(first.get().getFileUrl()).isPresent()
                            && UploadStorage.resolve(again.get().getFileUrl()).isPresent()
                            && takeDAO.findByPlayer(roundId, vm.getId()).size() == 1);
            Bytes media = get(base + again.get().getFileUrl(), vmS, "bytes=0-99");
            step(out, "Дубль отдаётся с перемоткой: /media/take/… → код " + media.status + ", " + media.length + " байт",
                    media.status == 206 && media.length == 100);

            // ---------- Отказы ----------
            out.println("</ol><h3>Проверки сервера</h3><ol>");
            r = take(base, vmS, rolesRound, adRoleLine, 2000, 300, "take.webm", "audio/webm", webm);
            step(out, "«По ролям»: реплика чужого персонажа → " + r.status + ": " + error(r), r.status == 403 && error(r).contains("другому игроку"));
            int foreign = packDAO.findLines(1).get(0).getId();
            r = take(base, vmS, roundId, foreign, 2000, 300, "take.webm", "audio/webm", webm);
            step(out, "Реплика из другого пака → " + r.status, r.status == 404);
            Reply outsider = take(base, tempS, roundId, vmLines.get(1), 2000, 300, "take.webm", "audio/webm", webm);
            Reply guest = take(base, guestS, roundId, vmLines.get(1), 2000, 300, "take.webm", "audio/webm", webm);
            step(out, "Посторонний и зритель записывать не могут → " + outsider.status + " и " + guest.status,
                    outsider.status == 403 && guest.status == 403);
            byte[] exe = fakeWebm(20_000);
            exe[0] = 'M'; exe[1] = 'Z'; exe[2] = 0; exe[3] = 0;
            Reply e1 = take(base, vmS, roundId, vmLines.get(1), 2000, 300, "take.webm", "audio/webm", exe);
            Reply e2 = take(base, vmS, roundId, vmLines.get(1), 2000, 300, "take.mp3", "audio/mpeg", webm);
            step(out, "Не WebM (программа под видом take.webm, файл .mp3) → " + e1.status + " и " + e2.status, e1.status == 415 && e2.status == 415);
            Reply big = take(base, vmS, roundId, vmLines.get(1), 2000, 300, "take.webm", "audio/webm", fakeWebm(5 * 1024 * 1024 + 200_000));
            step(out, "Дубль больше 5 МБ → " + big.status + ": " + error(big), big.status == 413);
            Reply shortTake = take(base, vmS, roundId, vmLines.get(1), 100, 300, "take.webm", "audio/webm", webm);
            Reply longOffset = take(base, vmS, roundId, vmLines.get(1), 2000, 5000, "take.webm", "audio/webm", webm);
            step(out, "Длительность не подходит к реплике (0,1 с) или смещение 5 с → " + shortTake.status + " и " + longOffset.status,
                    shortTake.status == 400 && longOffset.status == 400);
            step(out, "Ни один отказ не оставил записи и файла: у VoiceMaster по-прежнему один дубль",
                    takeDAO.findByPlayer(roundId, vm.getId()).size() == 1 && takeDAO.findByPlayer(roundId, admin.getId()).isEmpty());

            // ---------- Ход записи и конец без таймера ----------
            out.println("</ol><h3>Ход записи и конец записи без таймера</h3><ol>");
            Reply progress = TestHttp.get(base + "/api/rounds/" + roundId, adS);
            Reply progressGuest = TestHttp.get(base + "/api/rounds/" + roundId, guestS);
            Reply progressTemp = TestHttp.get(base + "/api/rounds/" + roundId, tempS);
            step(out, "/api/rounds/" + roundId + " → " + progress.body + "; зрителю — " + progressGuest.status + ", постороннему — " + progressTemp.status,
                    progress.status == 200 && progress.body.contains("\"phase\":\"RECORDING\"") && progress.body.contains("\"allDone\":false")
                            && progressGuest.status == 200 && progressTemp.status == 403);
            take(base, vmS, roundId, vmLines.get(1), 2000, 300, "take.webm", "audio/webm", webm);
            for (int i = 0; i < adLines.size() - 1; i++) take(base, adS, roundId, adLines.get(i), 2000, 300, "take.webm", "audio/webm", webm);
            step(out, "Пока у Admin_Yuhnik не записана одна реплика, раунд остаётся в фазе записи",
                    roundDAO.findById(roundId).get().getPhase() == Round.Phase.RECORDING);
            r = take(base, adS, roundId, adLines.get(adLines.size() - 1), 2000, 300, "take.webm", "audio/webm", webm);
            step(out, "Последний дубль — все записали свои реплики: " + r.body,
                    r.status == 201 && r.body.contains("\"allDone\":true") && r.body.contains("\"phase\":\"REVIEW\"")
                            && roundDAO.findById(roundId).get().getPhase() == Round.Phase.REVIEW);
            step(out, "В таблице takes ровно одна запись на каждую реплику каждого игрока (2 × 2)", takeDAO.findByRound(roundId).size() == 4);
            r = take(base, vmS, roundId, vmLines.get(0), 2000, 300, "take.webm", "audio/webm", webm);
            step(out, "После конца записи сервер отклоняет дубль → " + r.status + ": " + error(r), r.status == 409);

            // ---------- Калибровка задержки ----------
            out.println("</ol><h3>Калибровка задержки (/api/latency)</h3><ol>");
            r = TestHttp.post(base + "/api/latency", vmS, "ms", "137");
            Reply bad = TestHttp.post(base + "/api/latency", vmS, "ms", "5000");
            step(out, "Задержка 137 мс сохранена в профиле, 5000 мс отклонена (" + bad.status + ")",
                    r.status == 200 && userDAO.findById(vm.getId()).get().getLatencyMs() == 137 && bad.status == 400);
            step(out, "Студия знает задержку игрока", TestHttp.get(base + "/studio/" + roundId, vmS).body.contains("\"latencyMs\":137"));
            step(out, "Файлы дублей пака находятся для удаления вместе с паком (TakeDAO.findFilesByPack)",
                    takeDAO.findFilesByPack(8).containsAll(takeDAO.findByRound(roundId).stream().map(Take::getFileUrl).collect(java.util.stream.Collectors.toList())));

            // ---------- Скрипты ----------
            out.println("</ol><h3>Скрипты записи</h3><ol>");
            Reply rec = TestHttp.get(base + "/js/recorder.js", null);
            Reply gate = TestHttp.get(base + "/js/noise-gate.js", null);
            Reply lat = TestHttp.get(base + "/js/latency.js", null);
            step(out, "recorder.js: эхоподавление, шумоподавление, автоусиление, MediaRecorder WebM/Opus; noise-gate.js и latency.js на месте",
                    rec.body.contains("echoCancellation: true, noiseSuppression: true, autoGainControl: true")
                            && rec.body.contains("audio/webm;codecs=opus") && gate.body.contains("VLNoiseGate") && lat.body.contains("VLLatency"));
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>"
                    + "<p>Проверь: выполнен ли database/migrations/day15_takes.sql (latency_ms, offset_ms).</p>");
        } finally {
            try {
                if (roundId > 0) for (Take t : takeDAO.findByRound(roundId)) UploadStorage.delete(t.getFileUrl());
                for (Room rm : java.util.Arrays.asList(room, roles)) {
                    if (rm == null) continue;
                    LobbyManager.get().forget(rm.getJoinCode());
                    roomDAO.delete(rm.getId());
                }
                if (temp != null && temp.getId() > 0) userDAO.delete(temp.getId());
                try (Connection con = DBConnection.getConnection();
                     PreparedStatement ps = con.prepareStatement("UPDATE users SET latency_ms = NULL WHERE username = 'VoiceMaster'")) {
                    ps.executeUpdate();
                }
            } catch (Exception ignored) {
                // временные записи и файлы можно удалить вручную
            }
        }
        out.println("</body></html>");
    }

    // ======================== HTTP «как из браузера» ========================

    /** Отправка дубля, как это делает studio.js: FormData с полями раунда и файлом. */
    private static Reply take(String base, String cookie, int roundId, int lineId, int durationMs, int offsetMs,
                              String name, String mime, byte[] data) throws IOException {
        String boundary = "----VoiceLabTake" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        String[][] fields = {{"roundId", String.valueOf(roundId)}, {"lineId", String.valueOf(lineId)},
                {"durationMs", String.valueOf(durationMs)}, {"offsetMs", String.valueOf(offsetMs)}};
        for (String[] f : fields) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + f[0] + "\"\r\n\r\n" + f[1] + "\r\n")
                    .getBytes(StandardCharsets.UTF_8));
        }
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name
                + "\"\r\nContent-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(data);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpURLConnection con = (HttpURLConnection) new URL(base + "/api/takes").openConnection();
        con.setInstanceFollowRedirects(false);
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Cookie", cookie);
        con.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        int status;
        try {
            try (OutputStream os = con.getOutputStream()) {
                body.writeTo(os);
            }
            status = con.getResponseCode();
        } catch (IOException e) {
            status = con.getResponseCode();   // сервер ответил раньше, чем получил весь большой файл
        }
        InputStream in = status >= 400 ? con.getErrorStream() : con.getInputStream();
        String text = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        con.disconnect();
        return new Reply(status, text, null, null);
    }

    private static final class Bytes {
        int status;
        int length;
    }

    private static Bytes get(String url, String cookie, String range) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestProperty("Cookie", cookie);
        con.setRequestProperty("Range", range);
        Bytes b = new Bytes();
        b.status = con.getResponseCode();
        if (b.status < 300) b.length = con.getInputStream().readAllBytes().length;
        con.disconnect();
        return b;
    }

    /** «WebM»: заголовок EBML с типом документа webm и случайные байты (для проверки сигнатуры этого достаточно). */
    private static byte[] fakeWebm(int size) {
        byte[] data = new byte[size];
        new Random(size).nextBytes(data);
        byte[] head = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0x9F, 0x42, (byte) 0x86, (byte) 0x81, 0x01, 0x42, (byte) 0x82, (byte) 0x84, 'w', 'e', 'b', 'm'};
        System.arraycopy(head, 0, data, 0, head.length);
        return data;
    }

    private static String error(Reply r) {
        Matcher m = Pattern.compile("\"error\":\"([^\"]+)\"").matcher(r.body);
        return m.find() ? m.group(1) : "";
    }
}
