package com.voicelab.controllers;

import com.voicelab.dao.PackDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.User;
import com.voicelab.service.SpeechService;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.RateLimiter;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.io.InputStream;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;

/**
 * Расшифровка реплик в редакторе разметки (после плана, 31.10.2026).
 *   POST /packs/transcribe?id=N&amp;lang=ru&amp;quality=accurate — тело multipart, часть file: звук сцены WAV моно 16 кГц (VLWave.wav16k);
 *   ответ — {"segments":[{"start":1.2,"end":3.4,"text":"…"}],"seconds":12.3}, время — от начала сцены.
 * Как и разметка: только черновик, только автор или администратор, только пак из своего файла (звук роликов
 * YouTube, VK Видео и Rutube браузеру недоступен). Распознавание долгое — не чаще 5 раз за 10 минут на игрока.
 */
@WebServlet("/packs/transcribe")
@MultipartConfig(maxFileSize = SpeechService.MAX_WAV_BYTES, maxRequestSize = SpeechService.MAX_WAV_BYTES + 64 * 1024)
public class TranscribeController extends BaseController {

    private static final long serialVersionUID = 1L;

    /** 5 распознаваний за 10 минут на игрока (ключ — «user:ID»; проверочная страница /test/speech его сбрасывает). */
    public static final RateLimiter TRIES = new RateLimiter(5, 10 * 60 * 1000L);

    private final PackDAO packDAO = new PackDAO();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = currentUser(req);
        if (user == null || !user.canManageRooms()) {
            error(resp, HttpServletResponse.SC_FORBIDDEN, "Расшифровка доступна автору пака");
            return;
        }
        Integer id = id(req.getParameter("id"));
        Optional<Pack> pack;
        try {
            pack = id == null ? Optional.empty() : packDAO.findById(id, user.getId());
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
        if (!pack.isPresent()) {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Пак не найден");
            return;
        }
        Pack p = pack.get();
        if (!p.canBeEditedBy(user) || !p.isDraft()) {
            error(resp, HttpServletResponse.SC_FORBIDDEN, "Расшифровать можно только свой черновик");
            return;
        }
        if (p.isEmbed()) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Звук ролика " + p.getSourceTitle() + " недоступен — расшифровка работает для пака из своего видео");
            return;
        }
        String lang = Validator.clean(req.getParameter("lang")).toLowerCase(Locale.ROOT);
        if (lang.isEmpty()) lang = "ru";
        if (!SpeechService.LANGUAGES.contains(lang)) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Язык: ru, en или auto");
            return;
        }
        if (!SpeechService.isConfigured()) {
            error(resp, HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Распознавание речи не настроено на этом сервере");
            return;
        }

        byte[] wav;
        try {
            Part part = req.getPart("file");
            if (part == null) {
                error(resp, HttpServletResponse.SC_BAD_REQUEST, "Нет звука сцены");
                return;
            }
            try (InputStream in = part.getInputStream()) {
                wav = in.readNBytes(SpeechService.MAX_WAV_BYTES + 1);
            }
        } catch (IllegalStateException | ServletException e) {
            error(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "Звук длиннее 2 минут");
            return;
        }
        String bad = SpeechService.checkWav(wav);
        if (bad != null) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, bad);
            return;
        }
        if (!TRIES.tryAcquire("user:" + user.getId())) {
            error(resp, 429, "Расшифровка — не чаще 5 раз за 10 минут");
            return;
        }

        long t0 = System.currentTimeMillis();
        try {
            // accurate (по умолчанию) — точная модель, fast — быстрая
            boolean accurate = !"fast".equals(req.getParameter("quality"));
            List<SpeechService.Segment> segments = SpeechService.transcribe(wav, lang, accurate);
            json(resp, "{\"segments\":[" + segments.stream().map(s -> String.format(Locale.ROOT,
                    "{\"start\":%.2f,\"end\":%.2f,\"text\":%s}", s.start, s.end, JsonUtil.quote(s.text)))
                    .collect(Collectors.joining(",")) + "],\"seconds\":"
                    + String.format(Locale.ROOT, "%.1f", (System.currentTimeMillis() - t0) / 1000.0) + "}");
        } catch (IOException e) {
            error(resp, HttpServletResponse.SC_SERVICE_UNAVAILABLE, e.getMessage());
        }
    }
}
