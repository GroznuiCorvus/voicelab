package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Raw;
import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.ExportDAO;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.RoundService;
import com.voicelab.models.Export;
import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.PackLine;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.util.DBConnection;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.UploadStorage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 19: http://localhost:8080/VoiceLab/test/exports
 * Сервер: схема exports и export_likes, приём готовых файлов (кто, когда, какой формат и размер, сигнатура, лимит 20),
 * отдача с перемоткой и скачиванием, права на просмотр, ссылка «Поделиться» без входа, лайки, галерея недели, удаление.
 * Браузер: кодирование WAV и MP3 в Web Worker, сведение в OfflineAudioContext (место дубля с задержкой микрофона,
 * выравнивание громкости, приглушение оригинала, эффект) и длительность в WebM из MediaRecorder.
 * Всё временное (пак, лобби, раунды, файлы, пользователь) в конце удаляется.
 */
@WebServlet("/test/exports")
public class ExportTestServlet extends HttpServlet {

    private static final int YT_PACK = 8;          // «Утро перед парами»: YouTube, 2 персонажа, 2 реплики, сцена 60 с

    private final UserDAO userDAO = new UserDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final RoundDAO roundDAO = new RoundDAO();
    private final PackDAO packDAO = new PackDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final ExportDAO exportDAO = new ExportDAO();

    @Override
    @SuppressWarnings("unchecked")
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест экспорта", "День 19 — проверка сведения и экспорта озвучки");

        String base = TestHttp.base(req);
        Room room = null;
        User temp = null;
        int localPack = 0;
        String videoUrl = null;
        List<Integer> rounds = new ArrayList<>();
        List<Integer> fillers = new ArrayList<>();
        int notesFrom = 0;
        try {
            notesFrom = count("SELECT COALESCE(MAX(id), 0) FROM notifications");   // лайки создают уведомления (день 20)
            User vm = userDAO.findByUsername("VoiceMaster").get();
            User admin = userDAO.findByUsername("Admin_Yuhnik").get();
            temp = new User("export" + (System.currentTimeMillis() % 1_000_000), "export" + System.nanoTime() + "@voicelab.test", User.Role.MAIN_USER, null);
            userDAO.create(temp, "secret123");
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String tmS = TestHttp.login(base, temp.getUsername(), "secret123");
            String guestS = TestHttp.login(base, "Viewer_01", "guest123");

            // ===== Свой клип на 6 с (два персонажа) и пак с YouTube; раунды «По ролям» и параллельный с итогами =====
            byte[] mp4 = new byte[4096];
            System.arraycopy(new byte[]{0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'}, 0, mp4, 0, 12);
            videoUrl = UploadStorage.save(UploadStorage.Kind.VIDEO, "mp4", new ByteArrayInputStream(mp4));
            Pack pack = new Pack(vm.getId(), "Тест_экспорта", "Sintel", "x", 0, 6);
            pack.setSourceType(Pack.SourceType.LOCAL);
            pack.setVideoUrl(videoUrl);
            pack.setStatus(Pack.Status.PUBLISHED);
            localPack = packDAO.createWithContent(pack,
                    Arrays.asList(new PackCharacter("Синтел", "#ff6fb1"), new PackCharacter("Старик", "#d9b38c")),
                    Arrays.asList(new PackLine(0, 1.0, 2.5, "Я ищу дракона."), new PackLine(1, 3.0, 4.5, "Иди на север.")));
            List<PackCharacter> chars = packDAO.findCharacters(localPack);
            List<PackLine> lines = packDAO.findLines(localPack);
            List<PackLine> ytLines = packDAO.findLines(YT_PACK);

            room = new Room("Тест экспорта", null, Room.Privacy.PUBLIC, vm.getId());
            roomDAO.create(room);
            int r1 = round(room, localPack, Round.GameMode.CHARACTER, Round.Phase.RESULTS, rounds);
            roundDAO.addPlayer(r1, vm.getId(), chars.get(0).getId());
            roundDAO.addPlayer(r1, admin.getId(), chars.get(1).getId());
            take(r1, vm.getId(), lines.get(0).getId());
            take(r1, admin.getId(), lines.get(1).getId());
            int r2 = round(room, YT_PACK, Round.GameMode.PARALLEL, Round.Phase.RESULTS, rounds);
            roundDAO.addPlayer(r2, vm.getId(), null);
            roundDAO.addPlayer(r2, admin.getId(), null);
            take(r2, vm.getId(), ytLines.get(0).getId());
            int r3 = round(room, localPack, Round.GameMode.CHARACTER, Round.Phase.RECORDING, rounds);
            roundDAO.addPlayer(r3, vm.getId(), chars.get(0).getId());

            // ================= Схема =================
            out.println("<h3>База: exports и export_likes</h3><ol>");
            Set<String> cols = columns("exports");
            step(out, "В exports добавлены user_id, round_id, version_of, kind, file_size, duration_ms, share_key, is_public",
                    cols.containsAll(Arrays.asList("user_id", "round_id", "version_of", "kind", "file_size", "duration_ms", "share_key", "is_public")));
            step(out, "file_format принимает WEBM, kind — AUDIO и VIDEO; таблица export_likes есть",
                    columnType("exports", "file_format").contains("'WEBM'") && columnType("exports", "kind").contains("'VIDEO'") && columns("export_likes").contains("export_id"));

            // ================= Приём файла =================
            out.println("</ol><h3>Сохранение файла (POST /api/exports)</h3><ol>");
            Reply wav = upload(base, vmS, r1, "WAV", "5980", "dub.wav", wav());
            Map<String, Object> wavE = wav.status == 201 ? (Map<String, Object>) ((Map<String, Object>) JsonUtil.parse(wav.body)).get("export") : null;
            int wavId = wavE == null ? 0 : num(wavE.get("id"));
            step(out, "Игрок сохранил общую озвучку «По ролям» в WAV → " + wav.status + ", тип AUDIO, общая",
                    wavE != null && "AUDIO".equals(wavE.get("kind")) && Boolean.TRUE.equals(wavE.get("joint")));
            Reply webm = upload(base, adS, r1, "WEBM", "5990", "dub.webm", webm());
            Map<String, Object> webmE = webm.status == 201 ? (Map<String, Object>) ((Map<String, Object>) JsonUtil.parse(webm.body)).get("export") : null;
            int webmId = webmE == null ? 0 : num(webmE.get("id"));
            step(out, "Второй игрок сохранил видео WebM своего клипа → " + webm.status + ", тип VIDEO, размер " + (webmE == null ? "?" : webmE.get("sizeText")),
                    webmE != null && "VIDEO".equals(webmE.get("kind")) && num(webmE.get("size")) == 1_500_000);
            Reply mp3 = upload(base, vmS, r2, "MP3", "60000", "dub.mp3", mp3());
            Map<String, Object> mp3E = mp3.status == 201 ? (Map<String, Object>) ((Map<String, Object>) JsonUtil.parse(mp3.body)).get("export") : null;
            int mp3Id = mp3E == null ? 0 : num(mp3E.get("id"));
            Export mp3Row = mp3Id > 0 ? exportDAO.findById(mp3Id, 0).orElse(null) : null;
            step(out, "Параллельный режим: своя версия в MP3 → " + mp3.status + ", в базе version_of = автор",
                    mp3Row != null && Integer.valueOf(vm.getId()).equals(mp3Row.getVersionOf()) && mp3Row.getRoundId() == r2);
            Reply noTakes = upload(base, adS, r2, "WAV", "60000", "dub.wav", wav());
            Reply ytVideo = upload(base, vmS, r2, "WEBM", "60000", "dub.webm", webm());
            step(out, "Без своих реплик сохранять нечего → " + noTakes.status + " «" + error(noTakes) + "»; видео пака с YouTube → "
                    + ytVideo.status + " «" + error(ytVideo) + "»", noTakes.status == 409 && ytVideo.status == 400);
            Reply outsider = upload(base, tmS, r1, "WAV", "5980", "dub.wav", wav());
            Reply guest = upload(base, guestS, r1, "WAV", "5980", "dub.wav", wav());
            Reply anon = upload(base, null, r1, "WAV", "5980", "dub.wav", wav());
            step(out, "Не игрок раунда → " + outsider.status + ", гость → " + guest.status + ", без входа → " + anon.status,
                    outsider.status == 403 && guest.status == 403 && anon.status == 401);
            Reply early = upload(base, vmS, r3, "WAV", "5980", "dub.wav", wav());
            step(out, "Раунд ещё идёт → " + early.status + " «" + error(early) + "»", early.status == 409);
            Reply fake = upload(base, vmS, r1, "MP3", "5980", "dub.mp3", wav());
            Reply exe = upload(base, vmS, r1, "WAV", "5980", "dub.wav", exe());
            step(out, "Сигнатура не совпала с форматом: WAV под видом MP3 → " + fake.status + ", программа «MZ» под видом WAV → " + exe.status,
                    fake.status == 415 && exe.status == 415);
            Reply longer = upload(base, vmS, r1, "WAV", "20000", "dub.wav", wav());
            step(out, "Файл на 20 с для сцены 6 с → " + longer.status + " «" + error(longer) + "»", longer.status == 400);
            int have = exportDAO.countByUser(vm.getId());
            for (int i = have; i < Export.LIMIT_PER_USER; i++) fillers.add(filler(room.getId(), vm.getId(), r1));
            Reply limit = upload(base, vmS, r1, "WAV", "5980", "dub.wav", wav());
            fillers.forEach(this::dropQuietly);
            step(out, "Лимит " + Export.LIMIT_PER_USER + " файлов на игрока → " + limit.status + " «" + error(limit) + "»", limit.status == 409);

            // ================= Отдача файла и права =================
            out.println("</ol><h3>Файл, перемотка и права на просмотр</h3><ol>");
            Raw own = TestHttp.raw(base + "/api/exports/" + wavId + "/file", vmS, null);
            step(out, "Владелец получает файл целиком: " + own.status + ", " + own.body.length + " байт, тот же, что загружен",
                    own.status == 200 && Arrays.equals(own.body, wav()));
            Raw part = TestHttp.raw(base + "/api/exports/" + wavId + "/file", vmS, "bytes=0-3");
            step(out, "Перемотка: Range bytes=0-3 → " + part.status + " «" + new String(part.body, StandardCharsets.US_ASCII) + "», " + part.header("Content-Range"),
                    part.status == 206 && "RIFF".equals(new String(part.body, StandardCharsets.US_ASCII)));
            Raw dl = TestHttp.raw(base + "/api/exports/" + wavId + "/file?download=1", vmS, null);
            step(out, "Скачивание: " + dl.header("Content-Disposition"), dl.status == 200
                    && ("attachment; filename=\"voicelab-dub-" + wavId + ".wav\"").equals(dl.header("Content-Disposition")));
            Raw partner = TestHttp.raw(base + "/api/exports/" + wavId + "/file", adS, null);
            Raw stranger = TestHttp.raw(base + "/api/exports/" + wavId + "/file", tmS, null);
            Reply strangerPage = TestHttp.get(base + "/replay/" + wavId, tmS);
            step(out, "Партнёр по раунду смотрит (" + partner.status + "), чужой — нет: файл " + stranger.status + ", страница " + strangerPage.status,
                    partner.status == 200 && stranger.status == 404 && strangerPage.status == 403);
            String fileUrl = exportDAO.findById(wavId, 0).map(Export::getFileUrl).orElse("");
            Raw direct = TestHttp.raw(base + fileUrl, vmS, null);
            step(out, "Через /media файл озвучки не отдаётся (" + fileUrl.replaceAll("[0-9a-f-]{36}", "…") + " → " + direct.status + ")",
                    fileUrl.startsWith("/media/export/") && direct.status == 404);
            Reply anonPage = TestHttp.get(base + "/replay/" + wavId, null);
            step(out, "Без входа /replay/{id} ведёт на вход → " + anonPage.status + " " + anonPage.location,
                    anonPage.status == 302 && anonPage.location != null && anonPage.location.contains("/login?redirect="));

            // ================= Поделиться =================
            out.println("</ol><h3>Ссылка «Поделиться» — без входа</h3><ol>");
            Reply notOwner = TestHttp.post(base + "/api/exports/" + wavId + "/share", adS);
            Reply share = TestHttp.post(base + "/api/exports/" + wavId + "/share", vmS);
            Reply again = TestHttp.post(base + "/api/exports/" + wavId + "/share", vmS);
            String key = share.status == 200 ? (String) ((Map<String, Object>) JsonUtil.parse(share.body)).get("key") : "";
            String again2 = again.status == 200 ? (String) ((Map<String, Object>) JsonUtil.parse(again.body)).get("key") : "";
            step(out, "Поделиться может только владелец (" + notOwner.status + "); ключ из " + key.length() + " символов, повторное нажатие — та же ссылка",
                    notOwner.status == 403 && key.matches("[A-Za-z0-9_-]{24}") && key.equals(again2));
            Reply sharedPage = TestHttp.get(base + "/replay/s/" + key, null);
            Raw sharedFile = TestHttp.raw(base + "/api/exports/" + wavId + "/file?key=" + key, null, null);
            step(out, "Без входа: страница по ссылке " + sharedPage.status + " (пак, «Кто озвучивал», «Сыграть самому»), файл по ключу " + sharedFile.status,
                    sharedPage.status == 200 && sharedPage.body.contains("Тест_экспорта") && sharedPage.body.contains("Кто озвучивал")
                            && sharedPage.body.contains("Сыграть самому") && sharedFile.status == 200);
            Reply badPage = TestHttp.get(base + "/replay/s/" + "A".repeat(24), null);
            Raw badFile = TestHttp.raw(base + "/api/exports/" + wavId + "/file?key=" + "A".repeat(24), null, null);
            step(out, "Чужой ключ не подходит: страница " + badPage.status + ", файл " + badFile.status, badPage.status == 404 && badFile.status == 404);
            Raw clip = TestHttp.raw(base + "/api/exports/" + wavId + "/video?key=" + key, null, null);
            TestHttp.post(base + "/api/exports/" + mp3Id + "/share", vmS);
            String mp3Key = exportDAO.findById(mp3Id, 0).map(Export::getShareKey).orElse("");
            Raw ytClip = TestHttp.raw(base + "/api/exports/" + mp3Id + "/video?key=" + mp3Key, null, null);
            step(out, "Звуковая озвучка своего клипа: видео пака по ключу " + clip.status + "; у пака с YouTube своего видео нет → " + ytClip.status,
                    clip.status == 200 && clip.body.length == mp4.length && ytClip.status == 404);
            step(out, "«Кто озвучивал» на странице по ссылке: Синтел — VoiceMaster, Старик — Admin_Yuhnik",
                    sharedPage.body.matches("(?s).*Синтел.*VoiceMaster.*Старик.*Admin_Yuhnik.*"));

            // ================= Лайки и галерея =================
            out.println("</ol><h3>Лайки и галерея лучших озвучек недели</h3><ol>");
            Reply selfLike = TestHttp.post(base + "/api/exports/" + wavId + "/like", vmS, "liked", "true");
            Reply like = TestHttp.post(base + "/api/exports/" + wavId + "/like", adS, "liked", "true");
            Reply hiddenLike = TestHttp.post(base + "/api/exports/" + wavId + "/like", tmS, "liked", "true");
            step(out, "Свою озвучку не лайкнуть (" + selfLike.status + "); партнёр поставил лайк → " + likes(like) + "; кто не видит озвучку — " + hiddenLike.status,
                    selfLike.status == 403 && likes(like) == 1 && hiddenLike.status == 404);
            Reply notOwnerPublic = TestHttp.post(base + "/api/exports/" + wavId + "/public", adS, "public", "true");
            TestHttp.post(base + "/api/exports/" + wavId + "/public", vmS, "public", "true");
            Reply openNow = TestHttp.get(base + "/replay/" + wavId, tmS);
            Reply like2 = TestHttp.post(base + "/api/exports/" + wavId + "/like", tmS, "liked", "true");
            Reply unlike = TestHttp.post(base + "/api/exports/" + wavId + "/like", adS, "liked", "false");
            step(out, "В галерею показывает только владелец (" + notOwnerPublic.status + "); после показа озвучку открывает любой вошедший ("
                    + openNow.status + ") и лайкает → " + likes(like2) + "; партнёр снял лайк → " + likes(unlike),
                    notOwnerPublic.status == 403 && openNow.status == 200 && likes(like2) == 2 && likes(unlike) == 1);
            List<Export> gallery = exportDAO.gallery(0, 7, 50);
            final int wid = wavId, vid = webmId;
            step(out, "Галерея недели: показанная озвучка есть, непоказанное видео — нет",
                    gallery.stream().anyMatch(x -> x.getId() == wid) && gallery.stream().noneMatch(x -> x.getId() == vid));
            Reply home = TestHttp.get(base + "/home", tmS);
            step(out, "Главная: блок «Лучшие озвучки недели» со ссылкой на /replay/" + wavId + " и блок «Мои файлы»",
                    home.body.contains("Лучшие озвучки недели") && home.body.contains("/replay/" + wavId + "\"") && home.body.contains("Мои файлы"));
            packDAO.updateStatus(localPack, Pack.Status.HIDDEN);
            boolean hiddenGone = exportDAO.gallery(0, 7, 50).stream().noneMatch(x -> x.getId() == wid);
            packDAO.updateStatus(localPack, Pack.Status.PUBLISHED);
            step(out, "Пак скрыт администратором — его озвучки уходят из галереи", hiddenGone);

            // ================= Страницы итогов и список файлов =================
            out.println("</ol><h3>Страница итогов и мои файлы</h3><ol>");
            Reply res1 = TestHttp.get(base + "/results/" + r1, vmS);
            step(out, "Итоги «По ролям» (свой клип): «Сохранить файлом» с WAV, MP3 и видео WebM, в списке — сохранённый WAV",
                    res1.status == 200 && res1.body.contains("Сохранить файлом") && res1.body.contains("data-format=\"WEBM\" >")
                            && res1.body.contains("/replay/" + wavId + "\"") && res1.body.contains("id=\"export-data\""));
            Reply res2 = TestHttp.get(base + "/results/" + r2, vmS);
            Reply res2b = TestHttp.get(base + "/results/" + r2, adS);
            step(out, "Итоги параллельного раунда с YouTube: видео отключено с пояснением; у игрока без реплик сохранять нечего",
                    res2.body.contains("data-never") && res2.body.contains("записать нельзя") && res2b.body.contains("есть записанные реплики"));
            Reply mine = TestHttp.get(base + "/api/exports", vmS);
            Map<String, Object> list = mine.status == 200 ? (Map<String, Object>) JsonUtil.parse(mine.body) : null;
            Set<Integer> ids = new HashSet<>();
            if (list != null) ((List<Object>) list.get("items")).forEach(x -> ids.add(num(((Map<String, Object>) x).get("id"))));
            step(out, "GET /api/exports: мои файлы (" + (list == null ? "?" : num(list.get("count"))) + " из " + Export.LIMIT_PER_USER + ") — WAV и MP3, чужого видео нет",
                    ids.contains(wavId) && ids.contains(mp3Id) && !ids.contains(webmId));

            // ================= Удаление =================
            out.println("</ol><h3>Удаление</h3><ol>");
            Reply foreign = TestHttp.post(base + "/api/exports/" + wavId + "/delete", tmS);
            Reply partnerDel = TestHttp.post(base + "/api/exports/" + mp3Id + "/delete", guestS);
            step(out, "Чужую озвучку удалить нельзя: видит, но не владелец → " + foreign.status + " «" + error(foreign) + "»; не видит → " + partnerDel.status,
                    foreign.status == 403 && partnerDel.status == 404);
            Reply del = TestHttp.post(base + "/api/exports/" + wavId + "/delete", vmS);
            boolean gone = !UploadStorage.resolve(fileUrl).isPresent();
            Reply afterShare = TestHttp.get(base + "/replay/s/" + key, null);
            step(out, "Владелец удалил WAV → " + del.status + ": файла на диске нет, ссылка «Поделиться» → " + afterShare.status,
                    del.status == 200 && gone && afterShare.status == 404 && !exportDAO.findById(wavId, 0).isPresent());
            List<String> packFiles = exportDAO.findFilesByPack(localPack);
            String webmFile = exportDAO.findById(webmId, 0).map(Export::getFileUrl).orElse("-");
            step(out, "Удаление пака удалит и файлы его озвучек: в списке на удаление — видео WebM (" + packFiles.size() + " файл)",
                    packFiles.equals(java.util.Collections.singletonList(webmFile)));
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'>Ошибка: " + TestHttp.esc(e.toString()) + "</p>");
        } finally {
            try {
                fillers.forEach(this::dropQuietly);
                for (int r : rounds) {
                    for (Take t : takeDAO.findByRound(r)) UploadStorage.delete(t.getFileUrl());
                    for (String f : exportFiles(r)) UploadStorage.delete(f);
                    RoundService.get().forget(r);
                }
                if (room != null) {
                    LobbyManager.get().forget(room.getJoinCode());
                    roomDAO.delete(room.getId());
                }
                if (localPack > 0) packDAO.delete(localPack);
                if (videoUrl != null) UploadStorage.delete(videoUrl);
                if (temp != null && temp.getId() > 0) userDAO.delete(temp.getId());
                update("DELETE FROM notifications WHERE id > " + notesFrom);
            } catch (Exception ignored) {
                // временные записи можно удалить вручную
            }
        }

        // ---------- Браузер: кодирование, сведение и WebM ----------
        out.println("<h3>Кодирование и сведение (в браузере: Web Worker, OfflineAudioContext, MediaRecorder)</h3>"
                + "<ol id='audio' data-state='running'><li>Идёт обработка звука…</li></ol>");
        String ctx = req.getContextPath();
        out.println("<script src='" + ctx + "/js/effects.js'></script><script src='" + ctx + "/js/export.js'></script>");
        out.println("<script>" + BROWSER_TESTS + "</script>");
        out.println("</body></html>");
    }

    // ======================== Подготовка данных ========================

    private int round(Room room, int packId, Round.GameMode mode, Round.Phase phase, List<Integer> rounds) throws SQLException {
        int id = roundDAO.create(new Round(room.getId(), packId, mode));
        roundDAO.setPhase(id, phase, null);
        rounds.add(id);
        return id;
    }

    /** Дубль в базе; сам файл экспорту не нужен — его сводит браузер. */
    private void take(int roundId, int userId, int lineId) throws SQLException {
        takeDAO.save(new Take(roundId, userId, lineId, "/media/take/" + UUID.randomUUID() + ".webm", 1500));
    }

    /** Запись-заглушка, чтобы дойти до лимита 20 файлов. */
    private int filler(int roomId, int userId, int roundId) throws SQLException {
        Export e = new Export();
        e.setRoomId(roomId);
        e.setUserId(userId);
        e.setRoundId(roundId);
        e.setFileUrl("/media/export/" + UUID.randomUUID() + ".wav");
        e.setFormat(Export.Format.WAV);
        e.setFileSize(100);
        e.setDurationMs(1000);
        return exportDAO.create(e);
    }

    private void dropQuietly(int id) {
        try {
            exportDAO.delete(id);
        } catch (SQLException ignored) {
            // удалится вместе с лобби
        }
    }

    private static int count(String sql) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void update(String sql) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.executeUpdate();
        }
    }

    private static List<String> exportFiles(int roundId) throws SQLException {
        List<String> files = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT audio_url FROM exports WHERE round_id = ?")) {
            ps.setInt(1, roundId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) files.add(rs.getString(1));
            }
        }
        return files;
    }

    private static Set<String> columns(String table) throws SQLException {
        Set<String> result = new HashSet<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = ?")) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(rs.getString(1));
            }
        }
        return result;
    }

    private static String columnType(String table, String column) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT column_type FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?")) {
            ps.setString(1, table);
            ps.setString(2, column);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : "";
            }
        }
    }

    // ======================== Файлы «из браузера» ========================

    private static byte[] wav() {
        byte[] d = new byte[2044];
        byte[] h = "RIFF\0\0\0\0WAVEfmt ".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(h, 0, d, 0, h.length);
        return d;
    }

    private static byte[] mp3() {
        byte[] d = new byte[3000];
        System.arraycopy("ID3".getBytes(StandardCharsets.US_ASCII), 0, d, 0, 3);
        d[3] = 4;
        return d;
    }

    /** Видео больше 1 МБ: Tomcat держит такую часть запроса во временном файле, а не в памяти. */
    private static byte[] webm() {
        byte[] d = new byte[1_500_000];
        byte[] head = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0x9F, 0x42, (byte) 0x86, (byte) 0x81, 0x01, 0x42, (byte) 0x82, (byte) 0x84, 'w', 'e', 'b', 'm'};
        System.arraycopy(head, 0, d, 0, head.length);
        return d;
    }

    private static byte[] exe() {
        byte[] d = new byte[2000];
        d[0] = 'M';
        d[1] = 'Z';
        return d;
    }

    private static Reply upload(String base, String cookie, int roundId, String format, String durationMs, String name, byte[] data) throws IOException {
        String mime = name.endsWith(".webm") ? "video/webm" : name.endsWith(".mp3") ? "audio/mpeg" : "audio/wav";
        return TestHttp.multipart(base + "/api/exports", cookie,
                new String[][]{{"roundId", String.valueOf(roundId)}, {"format", format}, {"durationMs", durationMs}}, name, mime, data);
    }

    private static String error(Reply r) {
        Object m = r.body.startsWith("{") ? ((Map<?, ?>) JsonUtil.parse(r.body)).get("error") : null;
        return m == null ? "" : m.toString();
    }

    private static int likes(Reply r) {
        return r.status == 200 ? num(((Map<?, ?>) JsonUtil.parse(r.body)).get("likes")) : -1;
    }

    private static int num(Object o) {
        return o instanceof Number ? ((Number) o).intValue() : -1;
    }

    /** Проверки в браузере: те же export.js, effects.js и encoder-worker.js, что на странице итогов. */
    private static final String BROWSER_TESTS = """
            (function () {
              var SR = 48000, list = document.getElementById('audio'), results = [];
              function step(text, ok) { results.push('<li class="' + (ok ? 'ok' : 'fail') + '">' + (ok ? '✔ ' : '✘ ') + text + '</li>'); }
              function buffer(sec, fill) { var c = new OfflineAudioContext(2, 1, SR), b = c.createBuffer(2, Math.round(SR * sec), SR);
                for (var ch = 0; ch < 2; ch++) { var d = b.getChannelData(ch); for (var i = 0; i < d.length; i++) d[i] = fill(i / SR); } return b; }
              function tone(freq, amp) { return function (t) { return amp * Math.sin(2 * Math.PI * freq * t); }; }
              function rms(d, a, z) { a = Math.round(a * SR); z = Math.round(z * SR); var s = 0; for (var i = a; i < z; i++) s += d[i] * d[i]; return Math.sqrt(s / Math.max(1, z - a)); }
              function onset(d) { for (var i = 0; i < d.length; i++) if (Math.abs(d[i]) > 0.02) return i / SR; return -1; }
              function freq(d, a, z) { a = Math.round(a * SR); z = Math.round(z * SR); var n = 0; for (var i = a + 1; i < z; i++) if (d[i - 1] < 0 && d[i] >= 0) n++; return n / ((z - a) / SR); }
              function peak(b) { var p = 0, d = b.getChannelData(0); for (var i = 0; i < d.length; i++) p = Math.max(p, Math.abs(d[i])); return p; }
              function url(b) { return VLExport.encode(b, 'WAV').then(function (blob) { return URL.createObjectURL(blob); }); }
              function decode(blob) { return blob.arrayBuffer().then(function (a) { return new OfflineAudioContext(2, 1, SR).decodeAudioData(a); }); }
              function scene(lines, extra) { var s = { source: 'YOUTUBE', clipStart: 0, clipEnd: 3, lines: lines }; for (var k in extra) s[k] = extra[k]; return s; }
              var src = buffer(1.5, tone(440, 0.5)), wavBlob;
              VLExport.encode(src, 'WAV').then(function (blob) {
                wavBlob = blob;
                step('WAV, PCM 16 бит: 1,5 с стерео 48 кГц → ' + blob.size + ' байт (44 заголовок + 1,5 × 48000 × 2 × 2 = 288044)', blob.size === 288044);
                return decode(blob);
              }).then(function (back) {
                step('WAV открывается обратно: ' + back.duration.toFixed(3) + ' с, 440 Гц → ' + freq(back.getChannelData(0), 0.2, 1.2).toFixed(0) + ' Гц',
                  Math.abs(back.duration - 1.5) < 0.001 && Math.abs(freq(back.getChannelData(0), 0.2, 1.2) - 440) < 5);
                return VLExport.encode(src, 'MP3');
              }).then(function (blob) {
                var kbps = blob.size * 8 / 1.5 / 1000;
                step('MP3 (lamejs в Web Worker): ' + blob.size + ' байт ≈ ' + kbps.toFixed(0) + ' кбит/с при заданных 192', kbps > 165 && kbps < 230);
                return decode(blob);
              }).then(function (back) {
                step('MP3 открывается обратно: ' + back.duration.toFixed(2) + ' с, 440 Гц → ' + freq(back.getChannelData(0), 0.3, 1.2).toFixed(0) + ' Гц',
                  Math.abs(back.duration - 1.5) < 0.1 && Math.abs(freq(back.getChannelData(0), 0.3, 1.2) - 440) < 5);
                return Promise.all([url(buffer(0.5, tone(300, 0.3))), url(buffer(0.5, tone(300, 0.04))), url(buffer(0.6, tone(440, 0.4)))]);
              }).then(function (u) {
                // дубль начинается за 0,3 с до реплики, микрофон запаздывает на 100 мс: голос ставится на 1,0 − 0,3 − 0,1 = 0,6 с
                var lines = [{ id: 1, start: 1.0, end: 1.6 }, { id: 2, start: 2.0, end: 2.6 }];
                var version = { latencyMs: 0, takes: [{ lineId: 1, url: u[0], effect: 'NONE', offsetMs: 300, latencyMs: 100 },
                                                      { lineId: 2, url: u[1], effect: 'NONE', offsetMs: 0, latencyMs: 0 }] };
                return VLExport.mix({ script: scene(lines), version: version }).then(function (m) {
                  var d = m.getChannelData(0), loud = rms(d, 0.65, 1.05), quiet = rms(d, 2.05, 2.45);
                  step('Сведение: длина = сцена 3 с (' + m.duration.toFixed(3) + ' с), голос стоит на ' + onset(d).toFixed(3) + ' с (реплика 1,0 − запись раньше на 0,3 − задержка 0,1)',
                    Math.abs(m.duration - 3) < 0.001 && Math.abs(onset(d) - 0.6) < 0.01);
                  step('Громкость дублей выровнена: был разрыв 0,30 / 0,04 = 7,5 раза, стал ' + (loud / quiet).toFixed(2) + '; пик после нормализации ' + peak(m).toFixed(2) + ' (−1 дБ = 0,89)',
                    loud / quiet < 2.6 && Math.abs(peak(m) - 0.89) < 0.01);
                  return Promise.all([url(buffer(3, tone(220, 0.3))), url(buffer(0.6, function () { return 0; })), u[2]]);
                });
              }).then(function (u) {
                var lines = [{ id: 1, start: 1.0, end: 2.0 }];
                var silent = { latencyMs: 0, takes: [{ lineId: 1, url: u[1], effect: 'NONE', offsetMs: 0, latencyMs: 0 }] };
                return Promise.all([
                  VLExport.mix({ script: scene(lines, { source: 'LOCAL', video: u[0] }), version: silent }),
                  VLExport.mix({ script: scene(lines, { background: u[0] }), version: silent }),
                  VLExport.mix({ script: scene([{ id: 1, start: 1.0, end: 1.6 }]), version: { latencyMs: 0, takes: [{ lineId: 1, url: u[2], effect: 'CHIPMUNK', offsetMs: 0, latencyMs: 0 }] } })
                ]);
              }).then(function (m) {
                var o = m[0].getChannelData(0), ratio = rms(o, 1.35, 1.9) / rms(o, 0.2, 0.9);
                step('Оригинал своего клипа на реплике приглушается: громкость ' + (ratio * 100).toFixed(0) + ' % от обычной (в игре — 10 %, компрессор поджимает громкие места)', ratio > 0.05 && ratio < 0.25);
                var b = m[1].getChannelData(0);
                step('Фоновая дорожка звучит только на реплике, вместо оригинала: вне реплики ' + rms(b, 0.2, 0.7).toFixed(3) + ', на реплике ' + rms(b, 1.35, 1.9).toFixed(3),
                  rms(b, 0.2, 0.7) < 0.005 && rms(b, 1.35, 1.9) > 0.1);
                var f = freq(m[2].getChannelData(0), 1.1, 1.5);
                step('Эффект дубля — тот же effects.js: «Бурундук» в сведении 440 → ' + f.toFixed(0) + ' Гц (659)', Math.abs(f - 659) < 659 * 0.05);
                // WebM из MediaRecorder: без длительности; fixDuration дописывает её в раздел Info
                var canvas = document.createElement('canvas'); canvas.width = 160; canvas.height = 90;
                var g = canvas.getContext('2d'), rec = new MediaRecorder(canvas.captureStream(25), { mimeType: 'video/webm' }), chunks = [], t0 = performance.now();
                rec.ondataavailable = function (e) { chunks.push(e.data); };
                (function draw() { g.fillStyle = 'hsl(' + ((performance.now() - t0) / 5 % 360) + ',70%,50%)'; g.fillRect(0, 0, 160, 90); if (rec.state === 'recording') requestAnimationFrame(draw); })();
                rec.start(200);
                return new Promise(function (ok) { setTimeout(function () { rec.onstop = function () { ok(new Blob(chunks, { type: 'video/webm' })); }; rec.stop(); }, 1200); });
              }).then(function (raw) {
                function duration(blob) { return new Promise(function (ok) { var v = document.createElement('video'); v.preload = 'metadata';
                  v.onloadedmetadata = function () { ok(v.duration); }; v.onerror = function () { ok(NaN); }; v.src = URL.createObjectURL(blob); }); }
                return Promise.all([duration(raw), VLExport.fixDuration(raw, 1200).then(duration)]);
              }).then(function (d) {
                step('Видео WebM: у записи MediaRecorder длительность ' + (isFinite(d[0]) ? d[0].toFixed(2) + ' с' : 'не указана (' + d[0] + ')') + ', после fixDuration — ' + d[1].toFixed(2) + ' с: плеер может перематывать',
                  isFinite(d[1]) && Math.abs(d[1] - 1.2) < 0.05);
              }).catch(function (e) { step('Ошибка: ' + e, false); }).then(function () {
                list.innerHTML = results.join(''); list.setAttribute('data-state', 'done');
              });
            })();
            """;
}
