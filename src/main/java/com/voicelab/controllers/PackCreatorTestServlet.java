package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.PackDAO;
import com.voicelab.models.Pack;
import com.voicelab.util.FileSignature;
import com.voicelab.util.UploadStorage;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 11: http://localhost:8080/VoiceLab/test/packcreator
 * Загрузка файлов (/upload): тип по сигнатуре, предельный размер, права; отдача с перемоткой (/media/*, Range);
 * создание черновика пака (/packs/new) с обрезанным клипом и превью, удаление черновика вместе с файлами.
 * Файлы для проверки собираются в памяти (заголовок MP4, PNG, WAV + случайные байты), в конце всё удаляется.
 */
@WebServlet("/test/packcreator")
public class PackCreatorTestServlet extends HttpServlet {

    private static final Pattern URL_IN_JSON = Pattern.compile("\"url\":\"([^\"]+)\"");
    private static final Pattern PACK_ID = Pattern.compile("/packs/(\\d+)\\?created");

    private final PackDAO packDAO = new PackDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест создателя паков", "День 11 — проверка загрузки видео, перемотки и черновика пака");

        String base = TestHttp.base(req);
        String ctx = req.getContextPath();
        String title = "Тест_" + System.currentTimeMillis();
        int localId = 0;
        int youtubeId = 0;
        String[] uploaded = new String[0];

        try {
            byte[] mp4 = fakeFile(new byte[]{0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 0, 0, 2, 0}, 300_000);
            byte[] png = fakeFile(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}, 20_000);
            byte[] wav = fakeFile("RIFF\0\0\0\0WAVEfmt ".getBytes(StandardCharsets.ISO_8859_1), 50_000);
            byte[] exe = fakeFile("MZ\u0090\0\u0003\0\0\0".getBytes(StandardCharsets.ISO_8859_1), 100_000);

            // ---------- Сигнатуры ----------
            out.println("<h3>Тип файла по первым байтам (FileSignature)</h3><ol>");
            byte[] webm = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0, 0, 'B', (byte) 0x82, 'w', 'e', 'b', 'm'};
            byte[] mkv = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0, 0, 'B', (byte) 0x82, 'm', 'a', 't', 'r'};
            step(out, "MP4 (ftyp), WebM, PNG и WAV распознаются по содержимому",
                    is(mp4, "mp4") && is(webm, "webm") && is(png, "png") && is(wav, "wav"));
            step(out, "Программа .exe (начинается с «MZ») и MKV (тот же EBML, но не WebM) видео не считаются",
                    !FileSignature.detect(exe, exe.length).isPresent() && !FileSignature.detect(mkv, mkv.length).isPresent());

            // ---------- Загрузка ----------
            out.println("</ol><h3>Загрузка (/upload)</h3><ol>");
            String vm = TestHttp.login(base, "VoiceMaster", "user123");
            String guest = TestHttp.login(base, "Viewer_01", "guest123");
            Path root = UploadStorage.root();
            long before = countFiles(root);

            Reply r = upload(base, guest, "video", "clip.mp4", "video/mp4", mp4);
            step(out, "Гость загружать не может → код " + r.status, r.status == 403);

            r = upload(base, vm, "video", "clip.mp4", "video/mp4", exe);
            step(out, "Программа .exe, переименованная в clip.mp4, отклонена → код " + r.status + ": " + error(r),
                    r.status == 415 && error(r).contains("не похоже на MP4"));
            r = upload(base, vm, "video", "clip.avi", "video/x-msvideo", mp4);
            step(out, "Файл .avi отклонён → код " + r.status + ": " + error(r), r.status == 415);
            r = upload(base, vm, "poster", "frame.png", "image/png", mp4);
            step(out, "Видео вместо картинки превью отклонено → код " + r.status, r.status == 415);
            step(out, "Отклонённые файлы на диск не сохранились", countFiles(root) == before);

            int big = oversize(base, vm);
            step(out, "Файл больше 100 МБ (заголовок Content-Length: 105 МБ) отклонён сразу, не дожидаясь передачи → код " + big, big == 413);

            Reply video = upload(base, vm, "video", "sintel.mp4", "video/mp4", mp4);
            Reply poster = upload(base, vm, "poster", "frame.png", "image/png", png);
            Reply audio = upload(base, vm, "audio", "music.wav", "audio/wav", wav);
            String videoUrl = url(video), posterUrl = url(poster), audioUrl = url(audio);
            uploaded = new String[]{videoUrl, posterUrl, audioUrl};
            step(out, "Видео, превью и фоновая дорожка загружены (код " + video.status + "): " + videoUrl,
                    video.status == 201 && poster.status == 201 && audio.status == 201
                            && UploadStorage.isUploadUrl(videoUrl) && UploadStorage.isUploadUrl(audioUrl));
            Optional<Path> stored = UploadStorage.resolve(videoUrl);
            step(out, "Файл лежит вне war-архива, имя — случайный UUID: " + stored.map(p -> p.getFileName().toString()).orElse("-"),
                    stored.isPresent() && !stored.get().startsWith(Path.of(req.getServletContext().getRealPath("/")))
                            && Arrays.equals(Files.readAllBytes(stored.get()), mp4));

            // ---------- Перемотка ----------
            out.println("</ol><h3>Отдача с перемоткой (/media, Range)</h3><ol>");
            Bytes full = get(base + videoUrl, vm, null);
            step(out, "Файл целиком: код " + full.status + ", Accept-Ranges: " + full.acceptRanges + ", " + full.body.length + " байт",
                    full.status == 200 && "bytes".equals(full.acceptRanges) && full.body.length == mp4.length);
            Bytes part = get(base + videoUrl, vm, "bytes=1000-1999");
            step(out, "Запрос «bytes=1000-1999» → код " + part.status + ", " + part.contentRange + ", ровно эти 1000 байт",
                    part.status == 206 && ("bytes 1000-1999/" + mp4.length).equals(part.contentRange)
                            && Arrays.equals(part.body, Arrays.copyOfRange(mp4, 1000, 2000)));
            Bytes tail = get(base + videoUrl, vm, "bytes=-500");
            step(out, "Последние 500 байт («bytes=-500») — так плеер читает конец MP4", tail.status == 206
                    && Arrays.equals(tail.body, Arrays.copyOfRange(mp4, mp4.length - 500, mp4.length)));
            Bytes beyond = get(base + videoUrl, vm, "bytes=" + mp4.length + "-");
            step(out, "Диапазон за концом файла → код " + beyond.status, beyond.status == 416);
            Bytes traversal = get(base + "/media/video/..%2F..%2Fconf%2Fserver.xml", vm, null);
            Bytes stranger = get(base + "/media/video/00000000-0000-0000-0000-000000000000.mp4", vm, null);
            Bytes anonymous = get(base + videoUrl, null, null);
            // путь с закодированным «../» Tomcat отклоняет сам (400), до сервлета он не доходит
            step(out, "Чужой путь «../» и несуществующий файл → " + traversal.status + " и " + stranger.status
                            + ", без входа → " + anonymous.status,
                    (traversal.status == 400 || traversal.status == 404) && stranger.status == 404 && anonymous.status == 302);

            // ---------- Черновик пака ----------
            out.println("</ol><h3>Черновик пака (/packs/new)</h3><ol>");
            r = TestHttp.get(base + "/packs/new", vm);
            step(out, "Мастер открывается: 4 шага, загрузка файла и ссылка YouTube",
                    r.status == 200 && r.body.contains("data-stepper") && r.body.contains("data-upload=\"video\"") && r.body.contains("youtubeUrl"));
            step(out, "Гостю мастер недоступен → код " + TestHttp.get(base + "/packs/new", guest).status,
                    TestHttp.get(base + "/packs/new", guest).status == 403);

            r = createLocal(base, vm, title, videoUrl, posterUrl, audioUrl, "0", "150");
            step(out, "Фрагмент 0–150 с отклонён: «Фрагмент — не длиннее 2 минут»", r.status == 200 && r.body.contains("не длиннее 2 минут"));
            r = createLocal(base, vm, title, videoUrl, posterUrl, audioUrl, "10", "12");
            step(out, "Фрагмент 2 с отклонён: «не короче 5 секунд»", r.status == 200 && r.body.contains("не короче 5 секунд"));
            r = createLocal(base, guestUploader(base), title, videoUrl, posterUrl, "", "0", "30");
            step(out, "Чужое загруженное видео к своему паку не прикрепить", r.status == 200 && r.body.contains("Загрузите видео"));

            r = createLocal(base, vm, title, videoUrl, posterUrl, audioUrl, "2,5", "40");
            Matcher m = PACK_ID.matcher(r.location == null ? "" : r.location);
            localId = m.find() ? Integer.parseInt(m.group(1)) : 0;
            Pack local = localId > 0 ? packDAO.findById(localId, 0).orElse(null) : null;
            step(out, "Черновик создан → " + r.location + ": " + (local == null ? "-" : local.getStatus() + ", " + local.getSourceType()
                            + ", фрагмент " + local.getClipStart() + "–" + local.getClipEnd() + " с"),
                    local != null && local.isDraft() && local.getSourceType() == Pack.SourceType.LOCAL
                            && local.getClipStart() == 2.5 && local.getClipEnd() == 40.0);
            step(out, "У черновика есть превью-кадр и фоновая дорожка",
                    local != null && posterUrl.equals(local.getOwnPosterUrl()) && audioUrl.equals(local.getBackgroundUrl()));
            r = createLocal(base, vm, title + "b", videoUrl, posterUrl, "", "0", "30");
            step(out, "То же видео во второй пак не прикрепить (файл уже принадлежит черновику)",
                    r.status == 200 && r.body.contains("Загрузите видео"));

            r = TestHttp.get(base + "/packs/" + localId, vm);
            step(out, "Страница черновика: плеер своего файла только на фрагмент (#t=2.5,40.0), кнопка «Удалить черновик»",
                    r.status == 200 && r.body.contains(ctx + videoUrl + "#t=2.5,40.0") && r.body.contains("Удалить черновик"));
            step(out, "Чужой черновик не открывается → код " + TestHttp.get(base + "/packs/" + localId, guest).status,
                    TestHttp.get(base + "/packs/" + localId, guest).status == 404);
            step(out, "Черновик не попадает в каталог, но есть во вкладке «Мои паки»",
                    !TestHttp.get(base + "/api/packs?q=" + enc(title), vm).body.contains("\"id\":" + localId + ",")
                            && TestHttp.get(base + "/api/packs?tab=mine&q=" + enc(title), vm).body.contains("\"draft\":true"));

            r = TestHttp.post(base + "/packs/new", vm, "source", "YOUTUBE", "youtubeUrl", "https://youtu.be/eRsGyueVLvQ?t=30",
                    "clipStart", "180", "clipEnd", "250", "title", title + "_yt", "film", "Sintel", "credit", "Blender Foundation, CC BY");
            m = PACK_ID.matcher(r.location == null ? "" : r.location);
            youtubeId = m.find() ? Integer.parseInt(m.group(1)) : 0;
            Pack yt = youtubeId > 0 ? packDAO.findById(youtubeId, 0).orElse(null) : null;
            step(out, "Черновик по ссылке youtu.be: сохранён ID ролика " + (yt == null ? "-" : yt.getVideoUrl()) + ", превью — с YouTube",
                    yt != null && "eRsGyueVLvQ".equals(yt.getVideoUrl()) && yt.getOwnPosterUrl() == null && yt.isYoutube());

            // ---------- Удаление ----------
            out.println("</ol><h3>Удаление черновика</h3><ol>");
            step(out, "GET /packs/delete не удаляет → код " + TestHttp.get(base + "/packs/delete?id=" + localId, vm).status,
                    TestHttp.get(base + "/packs/delete?id=" + localId, vm).status == 405);
            r = TestHttp.post(base + "/packs/delete", guest, "id", String.valueOf(localId));
            step(out, "Чужой черновик удалить нельзя → код " + r.status, r.status == 403 && packDAO.findById(localId, 0).isPresent());
            r = TestHttp.post(base + "/packs/delete", vm, "id", String.valueOf(localId));
            boolean filesGone = !UploadStorage.resolve(videoUrl).isPresent() && !UploadStorage.resolve(posterUrl).isPresent()
                    && !UploadStorage.resolve(audioUrl).isPresent();
            step(out, "Автор удалил черновик → " + r.location + "; запись в базе и все три файла удалены",
                    r.status == 302 && !packDAO.findById(localId, 0).isPresent() && filesGone);
            localId = 0;
            step(out, "Черновик YouTube удалён", packDAO.delete(youtubeId));
            youtubeId = 0;
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>");
        } finally {
            cleanup(localId, youtubeId, uploaded);
        }
        out.println("</body></html>");
    }

    // ======================== HTTP-запросы ========================

    /** multipart/form-data с одним файлом в поле «file», как отправляет браузер. */
    private static Reply upload(String base, String cookie, String kind, String name, String mime, byte[] data) throws IOException {
        String boundary = "----VoiceLabTest" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name
                + "\"\r\nContent-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(data);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpURLConnection con = (HttpURLConnection) new URL(base + "/upload?kind=" + kind).openConnection();
        con.setInstanceFollowRedirects(false);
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

    /**
     * Запрос на 105 МБ «вручную» через сокет: отправляются только заголовки и начало файла.
     * Сервер должен ответить 413 по заголовку Content-Length, не читая остальное. @return код ответа
     */
    private static int oversize(String base, String cookie) throws IOException {
        URL url = new URL(base + "/upload?kind=video");
        String boundary = "----VoiceLabBig";
        String partHead = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"big.mp4\"\r\n"
                + "Content-Type: video/mp4\r\n\r\n";
        long length = 105L * 1024 * 1024;
        try (Socket socket = new Socket(url.getHost(), url.getPort())) {
            socket.setSoTimeout(10000);
            OutputStream os = socket.getOutputStream();
            os.write(("POST " + url.getFile() + " HTTP/1.1\r\nHost: " + url.getHost() + ":" + url.getPort() + "\r\n"
                    + "Cookie: " + cookie + "\r\nContent-Type: multipart/form-data; boundary=" + boundary + "\r\n"
                    + "Content-Length: " + length + "\r\nConnection: close\r\n\r\n" + partHead).getBytes(StandardCharsets.UTF_8));
            os.write(new byte[64 * 1024]);
            os.flush();
            String statusLine = new String(socket.getInputStream().readNBytes(12), StandardCharsets.ISO_8859_1);
            return Integer.parseInt(statusLine.substring(9, 12));
        }
    }

    /** Ответ с байтами тела и заголовками перемотки. */
    private static final class Bytes {
        int status;
        byte[] body = new byte[0];
        String acceptRanges;
        String contentRange;
    }

    private static Bytes get(String url, String cookie, String range) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setInstanceFollowRedirects(false);
        if (cookie != null) con.setRequestProperty("Cookie", cookie);
        if (range != null) con.setRequestProperty("Range", range);
        Bytes b = new Bytes();
        b.status = con.getResponseCode();
        b.acceptRanges = con.getHeaderField("Accept-Ranges");
        b.contentRange = con.getHeaderField("Content-Range");
        InputStream in = b.status >= 400 ? con.getErrorStream() : con.getInputStream();
        if (in != null && b.status < 300) {
            b.body = in.readAllBytes();
        }
        con.disconnect();
        return b;
    }

    private static Reply createLocal(String base, String cookie, String title, String video, String poster,
                                     String audio, String start, String end) throws IOException {
        return TestHttp.post(base + "/packs/new", cookie, "source", "LOCAL", "videoUrl", video, "posterUrl", poster,
                "backgroundUrl", audio, "clipStart", start, "clipEnd", end, "title", title, "film", "Sintel", "credit", "");
    }

    /** Отдельная сессия Admin_Yuhnik: в ней чужие файлы VoiceMaster не числятся загруженными. */
    private static String guestUploader(String base) throws IOException {
        return TestHttp.login(base, "Admin_Yuhnik", "admin123");
    }

    // ======================== Вспомогательные методы ========================

    private static byte[] fakeFile(byte[] header, int size) {
        byte[] data = new byte[size];
        new Random(size).nextBytes(data);
        System.arraycopy(header, 0, data, 0, header.length);
        return data;
    }

    private static String enc(String s) throws IOException {
        return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8.name());
    }

    private static boolean is(byte[] data, String ext) {
        return FileSignature.detect(data, data.length).map(ext::equals).orElse(false);
    }

    private static String url(Reply r) {
        Matcher m = URL_IN_JSON.matcher(r.body);
        return m.find() ? m.group(1) : "";
    }

    private static String error(Reply r) {
        Matcher m = Pattern.compile("\"error\":\"([^\"]+)\"").matcher(r.body);
        return m.find() ? m.group(1) : "";
    }

    private static long countFiles(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).count();
        }
    }

    private void cleanup(int localId, int youtubeId, String[] uploaded) {
        try {
            if (localId > 0) packDAO.delete(localId);
            if (youtubeId > 0) packDAO.delete(youtubeId);
            for (String url : uploaded) UploadStorage.delete(url);
        } catch (Exception ignored) {
            // временные записи и файлы останутся, их можно удалить вручную
        }
    }
}
