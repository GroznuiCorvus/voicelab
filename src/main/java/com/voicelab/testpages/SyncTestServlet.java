package com.voicelab.testpages;

import static com.voicelab.testpages.TestHttp.step;

import com.voicelab.testpages.TestHttp.Raw;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.LobbyState;
import com.voicelab.lobby.RoundService;
import com.voicelab.models.PackLine;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.UploadStorage;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 22: http://localhost:8080/VoiceLab/test/sync
 * Сервер: время для сверки часов /api/time; игра продолжается после ухода игрока посреди записи и голосования
 * и после ухода ведущего. Браузер: сверка часов при «спешащих» часах и медленном ответе, калибровка задержки на трёх
 * смоделированных микрофонах и место дубля до и после неё, подстройка видео по времени сервера во время просмотра.
 * Временные лобби, раунды и дубли в конце удаляются.
 */
@WebServlet("/test/sync")
public class SyncTestServlet extends HttpServlet {

    private static final int YT_PACK = 8;      // 2 реплики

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
        TestHttp.begin(out, "VoiceLab — тест синхронизации", "День 22 — проверка синхронизации и обрывов");

        String base = TestHttp.base(req);
        String ws = base.replaceFirst("^http", "ws");
        List<Room> rooms = new ArrayList<>();
        List<Integer> rounds = new ArrayList<>();
        List<TestWsClient> clients = new ArrayList<>();
        User temp = null;
        try {
            User vm = userDAO.findByUsername("VoiceMaster").get();
            User admin = userDAO.findByUsername("Admin_Yuhnik").get();
            temp = new User("sync" + (System.currentTimeMillis() % 1_000_000), "sync" + System.nanoTime() + "@voicelab.test", User.Role.MAIN_USER, null);
            userDAO.create(temp, "secret123");
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String tmS = TestHttp.login(base, temp.getUsername(), "secret123");
            List<Integer> lines = new ArrayList<>();
            for (PackLine l : packDAO.findLines(YT_PACK)) lines.add(l.getId());

            // ================= Время сервера =================
            out.println("<h3>Время сервера для сверки часов</h3><ol>");
            long before = System.currentTimeMillis();
            Raw time = TestHttp.raw(base + "/api/time", null, null);
            long after = System.currentTimeMillis();
            long now = time.status == 200 ? (long) (double) (Double) ((Map<String, Object>) JsonUtil.parse(new String(time.body, StandardCharsets.UTF_8))).get("now") : 0;
            step(out, "GET /api/time без входа → " + time.status + ", время сервера внутри запроса (" + (now - before) + " мс от отправки), не кешируется",
                    time.status == 200 && now >= before && now <= after && "no-store".equals(time.header("Cache-Control")));

            // ================= Уход игрока посреди записи =================
            out.println("</ol><h3>Обрывы: игра продолжается</h3><ol>");
            Room r1 = room(vm, rooms);
            String url1 = ws + "/ws/lobby/" + r1.getJoinCode();
            // подключения по очереди: ведущим становится первый вошедший, одновременный вход сделал бы это случайным
            TestWsClient a = TestWsClient.open(url1, vmS);
            a.await("state", m -> ((List<Object>) m.get("players")).size() == 1);
            TestWsClient b = TestWsClient.open(url1, adS);
            clients.addAll(Arrays.asList(a, b));
            a.await("state", m -> ((List<Object>) m.get("players")).size() == 2);
            int round1 = start(r1, a, vm, admin, null);
            rounds.add(round1);
            int t1 = Upload.take(base, vmS, round1, lines.get(0)), t2 = Upload.take(base, vmS, round1, lines.get(1));
            if (t1 != 201 || t2 != 201) out.println("<li>дубли: " + t1 + ", " + t2 + "</li>");
            boolean waiting = roundDAO.findById(round1).get().getPhase() == Round.Phase.RECORDING;
            b.send("{\"type\":\"leave\"}");
            // одна версия — смотреть и выбирать не из чего, поэтому по правилам дня 17 раунд сразу переходит к итогам
            Map<String, Object> moved = a.await("round", m -> !"RECORDING".equals(m.get("phase")));
            step(out, "Параллельный режим: VoiceMaster записал всё, Admin_Yuhnik — ничего (запись ждёт: " + waiting + ") и вышел → запись закончилась сама, фаза "
                    + (moved == null ? "?" : moved.get("phase")) + " (одна версия — сразу итоги)", waiting && moved != null && "RESULTS".equals(moved.get("phase")));

            // ================= Уход игрока при голосовании и уход ведущего =================
            Room r2 = room(vm, rooms);
            String url2 = ws + "/ws/lobby/" + r2.getJoinCode();
            TestWsClient c1 = TestWsClient.open(url2, vmS);
            c1.await("state", m -> ((List<Object>) m.get("players")).size() == 1);
            TestWsClient c2 = TestWsClient.open(url2, adS);
            c1.await("state", m -> ((List<Object>) m.get("players")).size() == 2);
            TestWsClient c3 = TestWsClient.open(url2, tmS);
            clients.addAll(Arrays.asList(c1, c2, c3));
            c1.await("state", m -> ((List<Object>) m.get("players")).size() == 3);
            int round2 = start(r2, c1, vm, admin, temp);
            rounds.add(round2);
            for (String s : Arrays.asList(vmS, adS, tmS)) for (int line : lines) Upload.take(base, s, round2, line);
            Map<String, Object> rv = c1.phase("REVIEW");
            c1.send("{\"type\":\"leave\"}");                       // ведущий ушёл посреди просмотра
            Thread.sleep(300);
            step(out, "Ведущий вышел посреди просмотра — ведущим стал следующий игрок (Admin_Yuhnik), раунд идёт",
                    rv != null && LobbyManager.get().lobby(r2.getJoinCode()).get().getHostId() == admin.getId()
                            && roundDAO.findById(round2).get().getPhase() == Round.Phase.REVIEW);
            Map<String, Object> voting = null;
            for (int i = 0; i < 4 && voting == null; i++) {
                final int index = i;
                c2.send("{\"type\":\"nextVersion\"}");
                Map<String, Object> m = c2.await("round", x -> "VOTING".equals(x.get("phase")) || num(x.get("index")) > index);
                if (m != null && "VOTING".equals(m.get("phase"))) voting = m;
            }
            step(out, "Новый ведущий листает версии — голосование: голосуют " + (voting == null ? "?" : num(voting.get("voters"))),
                    voting != null && "VOTING".equals(voting.get("phase")));
            int theirs = version(round2, temp);
            c2.send("{\"type\":\"vote\",\"version\":" + theirs + "}");
            c2.await("round", m -> num(m.get("voted")) == 1);
            boolean stillVoting = roundDAO.findById(round2).get().getPhase() == Round.Phase.VOTING;
            c3.send("{\"type\":\"leave\"}");                       // ушёл единственный, кто ещё не голосовал
            Map<String, Object> results = c2.phase("RESULTS");
            step(out, "Голосование: один проголосовал (ждём: " + stillVoting + "), второй вышел, не проголосовав → итоги сразу, без ведущего",
                    stillVoting && results != null);
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'>Ошибка: " + TestHttp.esc(e.toString()) + "</p>");
        } finally {
            clients.forEach(TestWsClient::close);
            try {
                for (int r : rounds) {
                    for (Take t : takeDAO.findByRound(r)) UploadStorage.delete(t.getFileUrl());
                    RoundService.get().forget(r);
                }
                for (Room r : rooms) {
                    LobbyManager.get().forget(r.getJoinCode());
                    roomDAO.delete(r.getId());
                }
                if (temp != null && temp.getId() > 0) userDAO.delete(temp.getId());
            } catch (Exception ignored) {
                // временные записи можно удалить вручную
            }
        }

        // ---------- Браузер ----------
        String ctx = req.getContextPath();
        out.println("<h3>Часы, задержка микрофона и подстройка видео (в браузере)</h3>"
                + "<p id='audio-start' hidden><button type='button'>Запустить проверку звука</button> — браузер ждёт нажатия, чтобы включить звук</p>"
                + "<ol id='audio' data-state='running'><li>Идут измерения…</li></ol>");
        // clock-sync.js берёт адрес приложения из body[data-ctx], как на страницах студии
        out.println("<script>document.body.setAttribute('data-ctx', '" + ctx + "');</script>");
        out.println("<script src='" + ctx + "/js/clock-sync.js'></script><script src='" + ctx + "/js/latency.js'></script>"
                + "<script src='" + ctx + "/js/effects.js'></script><script src='" + ctx + "/js/playback.js'></script>");
        out.println("<script>" + BROWSER_TESTS + "</script>");
        out.println("</body></html>");
    }

    private Room room(User owner, List<Room> rooms) throws Exception {
        Room r = new Room("Тест синхронизации", null, Room.Privacy.PUBLIC, owner.getId());
        roomDAO.create(r);
        rooms.add(r);
        return r;
    }

    private int start(Room room, TestWsClient host, User vm, User b, User c) throws Exception {
        LobbyState lobby = LobbyManager.get().lobby(room.getJoinCode()).get();
        LobbyManager.get().applySettings(lobby, vm.getId(), "PARALLEL", YT_PACK, false);
        for (User u : Arrays.asList(vm, b, c)) if (u != null) lobby.setReady(u.getId(), true);
        host.send("{\"type\":\"start\"}");
        host.await("state", m -> Boolean.TRUE.equals(m.get("started")));
        return lobby.getRoundId();
    }

    private static int version(int roundId, User u) throws Exception {
        for (int i = 0; i < 3; i++) {
            if (RoundService.get().authorOf(roundId, i) == u.getId()) return i;
        }
        return -1;
    }

    private static int num(Object o) {
        return o instanceof Number ? ((Number) o).intValue() : -1;
    }

    /** Дубль «WebM» из памяти, как его отправляет studio.js. */
    private static final class Upload {
        static int take(String base, String cookie, int roundId, int lineId) throws IOException {
            byte[] data = new byte[12_000];
            byte[] head = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0x9F, 0x42, (byte) 0x86, (byte) 0x81, 0x01, 0x42, (byte) 0x82, (byte) 0x84, 'w', 'e', 'b', 'm'};
            System.arraycopy(head, 0, data, 0, head.length);
            return TestHttp.multipart(base + "/api/takes", cookie, new String[][]{{"roundId", String.valueOf(roundId)}, {"lineId", String.valueOf(lineId)},
                    {"durationMs", "1500"}, {"offsetMs", "300"}, {"effect", "NONE"}}, "take.webm", "audio/webm", data).status;
        }
    }

    /** Измерения в браузере: те же clock-sync.js, latency.js и playback.js, что в студии. */
    private static final String BROWSER_TESTS = """
            (function () {
              var list = document.getElementById('audio'), results = [], rows = [];
              function step(text, ok) { results.push('<li class="' + (ok ? 'ok' : 'fail') + '">' + (ok ? '✔ ' : '✘ ') + text + '</li>'); }
              function ms(x) { return Math.round(x) + ' мс'; }
              var realNow = Date.now;

              // ===== 1. Часы спешат на 3 с (как у телефона с неточным временем) =====
              function skewed(shift) { Date.now = function () { return realNow.call(Date) + shift; }; }
              var sync1 = VLClock.ready().then(function () {
                var plain = VLClock.offset();
                skewed(3000);
                return VLClock.sync().then(function (off) {
                  Date.now = realNow;
                  step('Сверка часов: обычные часы — поправка ' + ms(plain) + '; часы спешат на 3000 мс — поправка ' + ms(off)
                    + ' (ошибка ' + ms(Math.abs(off + 3000 - plain)) + '), запрос туда и обратно ' + ms(VLClock.rtt()),
                    Math.abs(plain) < 50 && Math.abs(off + 3000 - plain) < 50);
                  return plain;
                });
              }).then(function (plain) {
                // ===== 2. Один из пяти ответов задержан на 600 мс (сеть дёрнулась) =====
                var realFetch = window.fetch, n = 0;
                window.fetch = function (u, o) {
                  var p = realFetch(u, o);
                  return ++n === 3 ? p.then(function (r) { return new Promise(function (ok) { setTimeout(function () { ok(r); }, 600); }); }) : p;
                };
                return VLClock.sync().then(function (off) {
                  window.fetch = realFetch;
                  step('Один ответ из пяти пришёл на 600 мс позже — медиана его отбрасывает: поправка ' + ms(off) + ' (без задержки ' + ms(plain) + ')',
                    Math.abs(off - plain) < 50);
                  return plain;
                });
              }).then(function (plain) {
                // ===== 2б. Несимметричная сеть: каждый ответ задержан на 500 мс (так делает эмуляция 3G в Chrome) =====
                var realFetch = window.fetch;
                window.fetch = function (u, o) {
                  return realFetch(u, o).then(function (r) { return new Promise(function (ok) { setTimeout(function () { ok(r); }, 500); }); });
                };
                return VLClock.sync().then(function (half) {
                  window.fetch = realFetch;
                  // сообщение лобби со временем сервера приходит без этой задержки — нижняя граница поправки
                  return realFetch(document.body.getAttribute('data-ctx') + '/api/time', { cache: 'no-store' }).then(function (r) { return r.json(); }).then(function (j) {
                    VLClock.hint(j.now);
                    var off = VLClock.offset();
                    step('Ответы задержаны на 500 мс только в одну сторону: по половине пути поправка была бы ' + ms(half) + ', с границей от сообщения сервера — '
                      + ms(off) + ' (верная ' + ms(plain) + ')', Math.abs(half - plain) > 150 && Math.abs(off - plain) < 50);
                  });
                });
              });

              // ===== 3. Калибровка задержки на трёх смоделированных микрофонах =====
              // «Микрофон» — поток MediaStreamDestination: хлопок звучит на пятый сигнал с задержкой L
              var actx;
              function clap(ctx, dest, at) {
                var b = ctx.createBuffer(1, Math.round(ctx.sampleRate * 0.02), ctx.sampleRate), d = b.getChannelData(0);
                for (var i = 0; i < d.length; i++) d[i] = (Math.random() * 2 - 1) * 0.9;
                var s = ctx.createBufferSource(); s.buffer = b; s.connect(dest); s.start(at);
              }
              function calibrate(L) {
                var dest = actx.createMediaStreamDestination();
                var t = actx.currentTime;
                clap(actx, dest, t + 0.4 + 0.6 * 4 + L / 1000);
                return VLLatency.calibrate(actx, dest.stream, {});
              }
              // место дубля в сцене: запись с запаздыванием true, поправка — измеренная задержка
              function placement(trueDelay, corrected) { return trueDelay - corrected; }

              function audio() {
                actx = new AudioContext();
                var mics = [40, 120, 230], measured = [];
                return calibrate(0).then(function (m0) {
                  var chain = Promise.resolve();
                  mics.forEach(function (L) { chain = chain.then(function () { return calibrate(L).then(function (m) { measured.push(m); }); }); });
                  return chain.then(function () {
                    var lines = mics.map(function (L, i) {
                      var truth = L + m0, before = placement(truth, 0), after = placement(truth, measured[i]);
                      rows.push({ mic: L, measured: measured[i], path: m0, before: before, after: after });
                      return 'микрофон +' + L + ' мс: калибровка ' + ms(measured[i]) + ', дубль до калибровки опаздывает на ' + ms(before) + ', после — ' + ms(Math.abs(after));
                    });
                    step('Путь звука в браузере без задержки микрофона: ' + ms(m0) + ' (он тоже учитывается калибровкой)', m0 >= 0 && m0 < 80);
                    lines.forEach(function (t, i) { step(t, Math.abs(rows[i].after) <= 50 && rows[i].before >= mics[i]); });
                    window.VLLatencyRows = rows;
                  });
                });
              }

              // ===== 4. Подстройка видео во время просмотра =====
              function drift() {
                var lag = 0.6, startLocal = Date.now();
                var player = {
                  length: 20,
                  time: function () { return (Date.now() - startLocal) / 1000 - lag; },
                  seek: function (t) { lag = (Date.now() - startLocal) / 1000 - t; },
                  play: function () { }, pause: function () { }, paused: function () { return false; }, duck: function () { }
                };
                var studio = { data: { ctx: '' }, script: { lines: [] }, player: player, audio: function () { return null; },
                  bufferOf: function () { return Promise.resolve(null); } };
                window.VLSyncJournal.length = 0;
                var playing = VLPlayback.play(studio, { latencyMs: 0, takes: [] }, startLocal);
                // видео «залипло» на 0,6 с сразу после старта (подгружалось)
                setTimeout(function () { lag = 0.6; }, 50);
                return new Promise(function (ok) { setTimeout(ok, 3300); }).then(function () {
                  playing.stop();
                  var j = window.VLSyncJournal;
                  var first = j[0], last = j[j.length - 1];
                  step('Видео отстало на 0,6 с: через секунду сверка это заметила (' + (first ? first.diff.toFixed(2) : '?') + ' с) и перемотала; дальше расхождение '
                    + (last ? Math.abs(last.diff).toFixed(3) : '?') + ' с, записей в журнале ' + j.length,
                    !!first && first.fixed && Math.abs(first.diff + 0.6) < 0.1 && !!last && Math.abs(last.diff) < 0.05 && !last.fixed);
                });
              }

              function finish() {
                list.innerHTML = results.join('');
                list.setAttribute('data-state', 'done');
              }
              sync1.then(function () {
                var probe = new AudioContext();
                if (probe.state === 'running') { probe.close(); return audio(); }
                probe.close();
                var box = document.getElementById('audio-start');
                box.hidden = false;
                return new Promise(function (ok) { box.querySelector('button').onclick = function () { box.hidden = true; ok(); }; }).then(audio);
              }).then(drift).catch(function (e) { step('Ошибка: ' + e, false); }).then(finish);
            })();
            """;
}
