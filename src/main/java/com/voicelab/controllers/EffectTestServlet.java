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
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.RoundProgress;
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
import java.util.List;
import java.util.Optional;
import java.util.Random;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 16: http://localhost:8080/VoiceLab/test/effects
 * Сервер: эффект дубля при записи, смена эффекта без перезаписи (/api/takes/effect), чужой дубль, конец записи.
 * Браузер: каждый из 6 эффектов прогоняется через тот же effects.js в OfflineAudioContext (как при экспорте)
 * и измеряется — длительность не меняется, высота тона, эхо, кольцевая модуляция, полосы фильтров, голос не сдвигается.
 * Проверки звука выполняет скрипт страницы — их результат появляется ниже через несколько секунд.
 */
@WebServlet("/test/effects")
public class EffectTestServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final RoundDAO roundDAO = new RoundDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final PackDAO packDAO = new PackDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест голосовых эффектов", "День 16 — проверка голосовых эффектов");

        String base = TestHttp.base(req);
        String ctx = req.getContextPath();
        Room room = null;
        int roundId = 0;
        try {
            User vm = userDAO.findByUsername("VoiceMaster").get();
            User admin = userDAO.findByUsername("Admin_Yuhnik").get();
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");

            room = new Room("Тест эффектов", null, Room.Privacy.PUBLIC, vm.getId());
            roomDAO.create(room);
            LobbyState lobby = LobbyManager.get().lobby(room.getJoinCode()).get();
            lobby.join(vm);
            lobby.join(admin);
            LobbyManager.get().applySettings(lobby, vm.getId(), "PARALLEL", 8, false);   // пак 8: 2 реплики, у каждого обе
            lobby.setReady(vm.getId(), true);
            lobby.setReady(admin.getId(), true);
            roundId = LobbyManager.get().start(lobby, vm.getId());
            Round round = roundDAO.findById(roundId).get();
            RoundProgress roles = new RoundProgress(round, packDAO.findById(8, 0).get(), roundDAO.findPlayers(roundId).keySet(), new ArrayList<>());
            List<Integer> lines = new ArrayList<>(roles.of(vm.getId()).lines);

            out.println("<h3>Эффект дубля на сервере</h3><ol>");
            Reply r = take(base, vmS, roundId, lines.get(0), "CHIPMUNK");
            Optional<Take> t = takeDAO.find(roundId, vm.getId(), lines.get(0));
            step(out, "Дубль записан с эффектом «Бурундук»: в takes — название эффекта, файл без обработки (" + (t.map(Take::getEffect).orElse(null)) + ")",
                    r.status == 201 && r.body.contains("\"effect\":\"CHIPMUNK\"") && t.isPresent() && t.get().getEffect() == Take.Effect.CHIPMUNK);
            Reply bad = take(base, vmS, roundId, lines.get(1), "LOUDER");
            step(out, "Неизвестный эффект при записи → " + bad.status, bad.status == 400 && !takeDAO.find(roundId, vm.getId(), lines.get(1)).isPresent());

            String fileBefore = t.get().getFileUrl();
            r = TestHttp.post(base + "/api/takes/effect", vmS, "takeId", String.valueOf(t.get().getId()), "effect", "RADIO");
            Take after = takeDAO.findById(t.get().getId()).get();
            step(out, "Смена эффекта на «Рация» без перезаписи: файл и длительность прежние (" + r.body + ")",
                    r.status == 200 && after.getEffect() == Take.Effect.RADIO && after.getFileUrl().equals(fileBefore)
                            && after.getDurationMs() == t.get().getDurationMs() && UploadStorage.resolve(fileBefore).isPresent());
            Reply foreign = TestHttp.post(base + "/api/takes/effect", adS, "takeId", String.valueOf(t.get().getId()), "effect", "ECHO");
            Reply missing = TestHttp.post(base + "/api/takes/effect", vmS, "takeId", "999999", "effect", "ECHO");
            Reply unknown = TestHttp.post(base + "/api/takes/effect", vmS, "takeId", String.valueOf(t.get().getId()), "effect", "LOUDER");
            step(out, "Чужой дубль → " + foreign.status + ", несуществующий → " + missing.status + ", неизвестный эффект → " + unknown.status,
                    foreign.status == 403 && missing.status == 404 && unknown.status == 400
                            && takeDAO.findById(t.get().getId()).get().getEffect() == Take.Effect.RADIO);
            Reply studio = TestHttp.get(base + "/studio/" + roundId, vmS);
            step(out, "Студия получает свои дубли с эффектами — после перезагрузки их можно прослушать и сменить эффект",
                    studio.body.contains("\"effect\":\"RADIO\"") && studio.body.contains("\"takes\":[{\"id\":" + t.get().getId()));
            for (String e : new String[]{"NONE", "GIANT", "ECHO", "ROBOT", "PHONE"}) {
                TestHttp.post(base + "/api/takes/effect", vmS, "takeId", String.valueOf(t.get().getId()), "effect", e);
            }
            step(out, "Все 6 эффектов и «без эффекта» сохраняются: последний — " + takeDAO.findById(t.get().getId()).get().getEffect(),
                    takeDAO.findById(t.get().getId()).get().getEffect() == Take.Effect.PHONE);
            roundDAO.setPhase(roundId, Round.Phase.REVIEW, null);
            r = TestHttp.post(base + "/api/takes/effect", vmS, "takeId", String.valueOf(t.get().getId()), "effect", "ECHO");
            step(out, "После конца записи эффект больше не изменить → " + r.status, r.status == 409);

            Reply fx = TestHttp.get(base + "/js/effects.js", null);
            Reply worklet = TestHttp.get(base + "/js/worklets/pitch-shifter.js", null);
            step(out, "effects.js и обработчик AudioWorklet worklets/pitch-shifter.js отдаются",
                    fx.status == 200 && fx.body.contains("Math.pow(2, 7 / 12)") && fx.body.contains("Math.pow(2, -6 / 12)")
                            && worklet.status == 200 && worklet.body.contains("registerProcessor('vl-pitch-shifter'"));
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>"
                    + "<p>Проверь: выполнен ли database/migrations/day16_effects.sql (эффект PHONE).</p>");
        } finally {
            try {
                if (roundId > 0) for (Take t : takeDAO.findByRound(roundId)) UploadStorage.delete(t.getFileUrl());
                if (room != null) {
                    LobbyManager.get().forget(room.getJoinCode());
                    roomDAO.delete(room.getId());
                }
            } catch (Exception ignored) {
                // временные записи можно удалить вручную
            }
        }

        // ---------- Звук: тот же effects.js в OfflineAudioContext ----------
        out.println("<h3>Звук эффектов (в браузере, OfflineAudioContext — как при экспорте)</h3>"
                + "<ol id='audio' data-state='running'><li>Идёт обработка звука…</li></ol>");
        out.println("<script src='" + ctx + "/js/effects.js'></script>");
        out.println("<script>" + AUDIO_TESTS + "</script>");
        out.println("</body></html>");
    }

    /** Проверки звука выполняет браузер: синтетические сигналы проходят через VLEffects.render и измеряются. */
    private static final String AUDIO_TESTS = String.join("\n",
            "(function () {",
            "  var SR = 48000, list = document.getElementById('audio'), results = [];",
            "  function tone(freq, sec, from) { var c = new OfflineAudioContext(1, 1, SR); var b = c.createBuffer(1, Math.round(SR * sec), SR), d = b.getChannelData(0);",
            "    for (var i = 0; i < d.length; i++) d[i] = i / SR >= (from || 0) ? 0.5 * Math.sin(2 * Math.PI * freq * i / SR) : 0; return b; }",
            "  function burst(freq, sec, len) { var b = tone(freq, sec), d = b.getChannelData(0); for (var i = Math.round(SR * len); i < d.length; i++) d[i] = 0; return b; }",
            "  function rms(d, a, z) { a = Math.round(a * SR); z = Math.round(z * SR); var s = 0; for (var i = a; i < z; i++) s += d[i] * d[i]; return Math.sqrt(s / Math.max(1, z - a)); }",
            "  function freq(d, a, z) { a = Math.round(a * SR); z = Math.round(z * SR); var n = 0; for (var i = a + 1; i < z; i++) if (d[i - 1] < 0 && d[i] >= 0) n++; return n / ((z - a) / SR); }",
            "  function onset(d) { for (var i = 0; i < d.length; i++) if (Math.abs(d[i]) > 0.05) return i / SR; return -1; }",
            "  function step(text, ok) { results.push('<li class=\"' + (ok ? 'ok' : 'fail') + '\">' + (ok ? '✔ ' : '✘ ') + text + '</li>'); }",
            "  var t440 = tone(440, 1.5), names = { NONE: 'Без эффекта', CHIPMUNK: 'Бурундук', GIANT: 'Монстр', ECHO: 'Эхо', ROBOT: 'Робот', PHONE: 'Телефон', RADIO: 'Рация' };",
            "  var effects = ['CHIPMUNK', 'GIANT', 'ECHO', 'ROBOT', 'PHONE', 'RADIO'];",
            "  Promise.all(effects.map(function (e) { return VLEffects.render(t440, e); })).then(function (outs) {",
            "    var same = outs.every(function (o) { return o.length === t440.length; });",
            "    step('Длительность дубля со всеми 6 эффектами не меняется: ' + outs.map(function (o, i) { return names[effects[i]] + ' ' + o.duration.toFixed(3) + ' с'; }).join(', '), same);",
            "    var loud = outs.every(function (o) { return rms(o.getChannelData(0), 0.3, 1.2) > 0.02; });",
            "    step('Ни один эффект не глушит голос (громкость на месте у всех 6)', loud);",
            "    var up = freq(outs[0].getChannelData(0), 0.3, 1.3), down = freq(outs[1].getChannelData(0), 0.3, 1.3);",
            "    step('«Бурундук»: 440 Гц → ' + up.toFixed(0) + ' Гц (+7 полутонов = 659 Гц)', Math.abs(up - 659) < 659 * 0.04);",
            "    step('«Монстр»: 440 Гц → ' + down.toFixed(0) + ' Гц (−6 полутонов = 311 Гц) с лёгким перегрузом', Math.abs(down - 311) < 311 * 0.04);",
            "    var r = outs[3].getChannelData(0), env = []; for (var w = 0.3; w < 1.3; w += 0.001) env.push(rms(r, w, w + 0.001));   // окна по 1 мс: огибающая пульсирует каждые 10 мс",
            "    var mn = Math.min.apply(null, env), mx = Math.max.apply(null, env);",
            "    step('«Робот»: громкость пульсирует с частотой модуляции 50 Гц (мин/макс ' + (mn / mx).toFixed(2) + ')', mn / mx < 0.35);",
            "    return Promise.all([VLEffects.render(burst(440, 1.0, 0.1), 'ECHO'), VLEffects.render(tone(100, 1.0), 'PHONE'), VLEffects.render(tone(1000, 1.0), 'PHONE'),",
            "      VLEffects.render(tone(200, 1.0), 'RADIO'), VLEffects.render(tone(1200, 1.0), 'RADIO'), VLEffects.render(tone(440, 1.0, 0.5), 'CHIPMUNK'),",
            "      VLEffects.render(tone(440, 1.0, 0.5), 'GIANT'), VLEffects.render(burst(440, 1.0, 0.0001), 'RADIO')]);",
            "  }).then(function (o) {",
            "    var echo = o[0].getChannelData(0);",
            "    step('«Эхо»: повтор через 250 мс (' + rms(echo, 0.25, 0.35).toFixed(3) + ') и второй, тише (' + rms(echo, 0.5, 0.6).toFixed(3) + '), между ними тишина (' + rms(echo, 0.15, 0.24).toFixed(3) + ')',",
            "      rms(echo, 0.25, 0.35) > 0.05 && rms(echo, 0.5, 0.6) > 0.01 && rms(echo, 0.5, 0.6) < rms(echo, 0.25, 0.35) && rms(echo, 0.15, 0.24) < 0.01);",
            "    var p100 = rms(o[1].getChannelData(0), 0.3, 0.9), p1000 = rms(o[2].getChannelData(0), 0.3, 0.9);",
            "    step('«Телефон»: 100 Гц глушится (' + p100.toFixed(3) + '), 1000 Гц проходит (' + p1000.toFixed(3) + ') — полоса 300–3400 Гц', p100 < p1000 * 0.3);",
            "    var r200 = rms(o[3].getChannelData(0), 0.3, 0.9), r1200 = rms(o[4].getChannelData(0), 0.3, 0.9);",
            "    step('«Рация»: 200 Гц глушится (' + r200.toFixed(3) + '), 1200 Гц проходит (' + r1200.toFixed(3) + ') — полоса 500–2500 Гц', r200 < r1200 * 0.4);",
            "    var c = o[7].getChannelData(0), hiss = rms(c, 0.3, 0.9), click = rms(c, 0.0, 0.02), tail = rms(c, 0.98, 1.0);",
            "    step('«Рация»: шипение в паузе (' + hiss.toFixed(3) + '), щелчок в начале (' + click.toFixed(3) + ') и в конце фразы (' + tail.toFixed(3) + ')', hiss > 0.002 && click > hiss * 3 && tail > hiss * 3);",
            "    var a = onset(o[5].getChannelData(0)), b = onset(o[6].getChannelData(0));",
            "    step('Сдвиг высоты не сдвигает голос относительно видео: звук с 0,500 с начинается на ' + a.toFixed(3) + ' с («Бурундук») и ' + b.toFixed(3) + ' с («Монстр»)', Math.abs(a - 0.5) < 0.012 && Math.abs(b - 0.5) < 0.012);",
            "  }).catch(function (e) { step('Ошибка обработки звука: ' + e, false); }).then(function () {",
            "    list.innerHTML = results.join(''); list.setAttribute('data-state', 'done');",
            "  });",
            "})();");

    /** Дубль «WebM» из памяти с эффектом — как его отправляет studio.js. */
    private static Reply take(String base, String cookie, int roundId, int lineId, String effect) throws IOException {
        byte[] data = new byte[20_000];
        new Random(lineId).nextBytes(data);
        byte[] head = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0x9F, 0x42, (byte) 0x86, (byte) 0x81, 0x01, 0x42, (byte) 0x82, (byte) 0x84, 'w', 'e', 'b', 'm'};
        System.arraycopy(head, 0, data, 0, head.length);
        String boundary = "----VoiceLabFx" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        String[][] fields = {{"roundId", String.valueOf(roundId)}, {"lineId", String.valueOf(lineId)},
                {"durationMs", "2000"}, {"offsetMs", "300"}, {"effect", effect}};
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
