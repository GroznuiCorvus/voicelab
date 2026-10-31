package com.voicelab.testpages;

import static com.voicelab.testpages.TestHttp.step;

import com.voicelab.dao.PackDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.User;
import com.voicelab.service.SpeechService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.stream.Collectors;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница расшифровки речи (после плана, 31.10.2026): http://localhost:8080/VoiceLab/test/speech
 * Проверка звука WAV, разбор ответа whisper-cli, права на /packs/transcribe и — если на сервере есть whisper.cpp —
 * распознавание образца речи из трейлера Sintel (Blender Foundation, CC BY). Временные черновики в конце удаляются.
 */
@WebServlet("/test/speech")
public class SpeechTestServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private final PackDAO packDAO = new PackDAO();
    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест расшифровки речи", "Расшифровка реплик: whisper.cpp на сервере");
        String base = TestHttp.base(req);
        int localPack = 0, vkPack = 0;
        try {
            // ---------- Звук WAV ----------
            out.println("<h3>Звук сцены (SpeechService.checkWav)</h3><ol>");
            step(out, "WAV моно 16 кГц 16 бит, 1 с — подходит", SpeechService.checkWav(wav(16000, 1, 16000)) == null);
            step(out, "Стерео отклонено: «" + SpeechService.checkWav(wav(16000, 2, 16000)) + "»", SpeechService.checkWav(wav(16000, 2, 16000)) != null);
            step(out, "44,1 кГц отклонено", SpeechService.checkWav(wav(44100, 1, 44100)) != null);
            step(out, "Короче полсекунды отклонено: «" + SpeechService.checkWav(wav(16000, 1, 4000)) + "»", SpeechService.checkWav(wav(16000, 1, 4000)) != null);
            step(out, "Длиннее 2 минут отклонено: «" + SpeechService.checkWav(wav(16000, 1, 16000 * 140)) + "»", SpeechService.checkWav(wav(16000, 1, 16000 * 140)) != null);
            byte[] fake = wav(16000, 1, 16000);
            fake[0] = 'X';
            step(out, "Не RIFF отклонено: «" + SpeechService.checkWav(fake) + "»", "Это не файл WAV".equals(SpeechService.checkWav(fake)));

            // ---------- Ответ whisper ----------
            out.println("</ol><h3>Ответ whisper-cli (SpeechService.parse)</h3><ol>");
            List<SpeechService.Segment> parsed = SpeechService.parse("{\"transcription\":["
                    + "{\"offsets\":{\"from\":0,\"to\":1200},\"text\":\" [Музыка]\"},"
                    + "{\"offsets\":{\"from\":1500,\"to\":3480},\"text\":\" Что привело тебя в земли стражей?\"},"
                    + "{\"offsets\":{\"from\":4000,\"to\":5000},\"text\":\" (смех)\"},"
                    + "{\"offsets\":{\"from\":5200,\"to\":6900},\"text\":\" Я ищу дракона.\"}]}");
            step(out, "Пометки [Музыка] и (смех) пропущены, время в секундах: " + parsed.stream()
                            .map(s -> s.start + "–" + s.end + " «" + s.text + "»").collect(Collectors.joining(", ")),
                    parsed.size() == 2 && parsed.get(0).start == 1.5 && parsed.get(0).end == 3.48
                            && "Что привело тебя в земли стражей?".equals(parsed.get(0).text) && "Я ищу дракона.".equals(parsed.get(1).text));

            // Нарезка по предложениям — на фразах, которые whisper действительно выдал для «Хоря и Калиныча»
            List<SpeechService.Segment> lines = SpeechService.toLines(SpeechService.parse("{\"transcription\":["
                    + "{\"offsets\":{\"from\":0,\"to\":6900},\"text\":\" и Калиныч. Кому случалось из Болховского уезда перебираться в Жиздринский, того, вероятно,\"},"
                    + "{\"offsets\":{\"from\":7000,\"to\":11500},\"text\":\" поражала резкая разница между породой людей в Орловской губернии и Калужской породой.\"},"
                    + "{\"offsets\":{\"from\":18000,\"to\":23300},\"text\":\" избенках, ходит на барщину, торговлей не занимается, ест плохо, носит лапти. Калужский\"},"
                    + "{\"offsets\":{\"from\":23300,\"to\":24800},\"text\":\" оброчный мужик. И. С. Тургенев.\"}]}"));
            step(out, "Реплики режутся по предложениям, а не по окнам whisper: " + lines.stream()
                            .map(s -> String.format(java.util.Locale.ROOT, "%.1f–%.1f «%s»", s.start, s.end, s.text)).collect(Collectors.joining(" | ")),
                    lines.size() >= 5 && "и Калиныч.".equals(lines.get(0).text) && lines.get(0).end < 1.5
                            && lines.stream().anyMatch(s -> s.text.startsWith("Калужский оброчный мужик.") && s.start > 22.5)
                            && lines.stream().anyMatch(s -> "И. С. Тургенев.".equals(s.text))
                            && lines.stream().allMatch(s -> s.text.length() <= 110));

            // ---------- Права ----------
            out.println("</ol><h3>Права на /packs/transcribe</h3><ol>");
            User vm = userDAO.findByUsername("VoiceMaster").orElseThrow(() -> new IOException("нет VoiceMaster"));
            Pack local = new Pack(vm.getId(), "Тест речи " + System.currentTimeMillis(), "Sintel", null, 0, 9);
            local.setSourceType(Pack.SourceType.LOCAL);
            local.setVideoUrl("/media/video/test-speech.mp4");
            local.setStatus(Pack.Status.DRAFT);
            localPack = packDAO.create(local);
            Pack vk = new Pack(vm.getId(), "Тест речи VK " + System.currentTimeMillis(), "Проверка", "-22822305_456241864", 0, 20);
            vk.setSourceType(Pack.SourceType.VK);
            vk.setStatus(Pack.Status.DRAFT);
            vkPack = packDAO.create(vk);

            // повторные прогоны проверок не должны упираться в предел «5 расшифровок за 10 минут»
            for (String name : new String[]{"VoiceMaster", "Admin_Yuhnik"}) {
                userDAO.findByUsername(name).ifPresent(u -> com.voicelab.controllers.TranscribeController.TRIES.reset("user:" + u.getId()));
            }
            String vmCookie = TestHttp.login(base, "VoiceMaster", "user123");
            String admin = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String guest = TestHttp.login(base, "Viewer_01", "guest123");
            byte[] silence = wav(16000, 1, 16000);
            TestHttp.Reply r = send(base, guest, localPack, "ru", silence);
            step(out, "Гостю → код " + r.status, r.status == 403);
            String other = otherPlayer(base);
            r = send(base, other, localPack, "ru", silence);
            step(out, "Чужой черновик → код " + r.status, r.status == 404 || r.status == 403);
            r = send(base, vmCookie, 6, "ru", silence);
            step(out, "Опубликованный пак → код " + r.status + " («только свой черновик»)", r.status == 403 || r.status == 404);
            r = send(base, vmCookie, vkPack, "ru", silence);
            step(out, "Пак из VK Видео → код " + r.status + ": звук ролика недоступен", r.status == 400 && r.body.contains("VK Видео"));
            r = send(base, vmCookie, localPack, "xx", silence);
            step(out, "Неизвестный язык → код " + r.status, r.status == 400);
            byte[] stereo = wav(16000, 2, 16000);
            r = send(base, vmCookie, localPack, "ru", stereo);
            step(out, "Стерео вместо моно → код " + r.status, r.status == 400 || r.status == 503);

            // ---------- Распознавание ----------
            out.println("</ol><h3>Распознавание образца (Sintel, 10,5 с, английский)</h3><ol>");
            if (!SpeechService.isConfigured()) {
                r = send(base, vmCookie, localPack, "en", sample());
                step(out, "whisper.cpp на сервере нет → код " + r.status + ": «не настроено», кнопки в редакторе нет",
                        r.status == 503 && r.body.contains("не настроено"));
            } else {
                r = send(base, admin, localPack, "en", sample());     // администратор тоже может расшифровать чужой черновик
                String body = r.body.length() > 400 ? r.body.substring(0, 400) + "…" : r.body;
                step(out, "Распознано (администратор, чужой черновик): " + TestHttp.esc(body),
                        r.status == 200 && r.body.toLowerCase().contains("gatekeeper"));
                step(out, "Фразы с временем внутри 10,5 с", r.status == 200 && r.body.matches("(?s).*\"start\":[0-8]\\.\\d+.*"));
                if (SpeechService.hasAccurateModel()) {
                    out.println("</ol><h3>Русская речь, точная модель (Тургенев «Хорь и Калиныч», LibriVox, 10 с)</h3><ol>");
                    r = send(base, vmCookie, localPack, "ru", "accurate", sample("speech-sample-ru.wav"));
                    String ru = r.body.length() > 400 ? r.body.substring(0, 400) + "…" : r.body;
                    step(out, "Распознано: " + TestHttp.esc(ru), r.status == 200 && r.body.contains("Жиздринск")
                            && r.body.contains("Орловской губернии") && r.body.contains("Калужской"));
                } else {
                    step(out, "Точной модели (whisper.model.accurate) нет — «Точно» в редакторе не показывается",
                            !TestHttp.get(base + "/packs/edit?id=" + localPack, vmCookie).body.contains("value=\"accurate\""));
                }
                step(out, "Кнопка «Расшифровать речь» в редакторе своего пака",
                        TestHttp.get(base + "/packs/edit?id=" + localPack, vmCookie).body.contains("data-transcribe"));
                step(out, "У пака VK кнопки нет", !TestHttp.get(base + "/packs/edit?id=" + vkPack, vmCookie).body.contains("data-transcribe"));
            }
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>");
        } finally {
            try {
                if (localPack > 0) packDAO.delete(localPack);
                if (vkPack > 0) packDAO.delete(vkPack);
            } catch (Exception ignored) {
                // временные черновики можно удалить вручную
            }
        }
        out.println("</body></html>");
    }

    private static TestHttp.Reply send(String base, String cookie, int packId, String lang, byte[] wav) throws IOException {
        return send(base, cookie, packId, lang, "fast", wav);
    }

    private static TestHttp.Reply send(String base, String cookie, int packId, String lang, String quality, byte[] wav) throws IOException {
        return TestHttp.multipart(base + "/packs/transcribe?id=" + packId + "&lang=" + lang + "&quality=" + quality, cookie,
                new String[0][], "scene.wav", "audio/wav", wav);
    }

    /** Другой игрок — Admin_Yuhnik не подходит (администратор правит любые паки): берём DubQueen, если она есть, иначе гостя. */
    private String otherPlayer(String base) throws IOException {
        try {
            if (userDAO.findByUsername("DubQueen").isPresent()) return TestHttp.login(base, "DubQueen", "user123");
        } catch (java.sql.SQLException e) {
            // нет — гость
        }
        return TestHttp.login(base, "Viewer_01", "guest123");
    }

    private static byte[] sample() throws IOException {
        return sample("speech-sample.wav");
    }

    /** Образцы речи рядом с классом: speech-sample.wav — Sintel (Blender Foundation, CC BY),
     *  speech-sample-ru.wav — «Хорь и Калиныч» И. С. Тургенева в записи LibriVox (общественное достояние). */
    private static byte[] sample(String name) throws IOException {
        try (InputStream in = SpeechTestServlet.class.getResourceAsStream(name)) {
            if (in == null) throw new IOException("нет образца " + name);
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            in.transferTo(b);
            return b.toByteArray();
        }
    }

    /** Тихий WAV PCM 16 бит заданной частоты, числа каналов и длины в отсчётах. */
    private static byte[] wav(int rate, int channels, int samples) {
        int data = samples * channels * 2;
        ByteBuffer b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + data).put("WAVE".getBytes()).put("fmt ".getBytes())
                .putInt(16).putShort((short) 1).putShort((short) channels).putInt(rate).putInt(rate * channels * 2)
                .putShort((short) (channels * 2)).putShort((short) 16).put("data".getBytes()).putInt(data);
        return b.array();
    }
}
