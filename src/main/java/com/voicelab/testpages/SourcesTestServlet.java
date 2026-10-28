package com.voicelab.testpages;

import static com.voicelab.testpages.TestHttp.step;

import com.voicelab.testpages.TestHttp.Reply;
import com.voicelab.dao.PackDAO;
import com.voicelab.models.Pack;
import com.voicelab.service.KinopoiskService;
import com.voicelab.util.VideoLinkUtil;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница источников видео (после плана, 28.10.2026): http://localhost:8080/VoiceLab/test/sources
 * Разбор ссылок YouTube, VK Видео и Rutube с отметкой времени, адреса встроенных плееров, CSP для их фреймов,
 * /api/video-info, черновики паков из VK и Rutube через мастер, поиск по Кинопоиску (если на сервере есть ключ).
 * Временные черновики в конце удаляются.
 */
@WebServlet("/test/sources")
public class SourcesTestServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final Pattern PACK_ID = Pattern.compile("/packs/(\\d+)");
    /** Открытый ролик Rutube из примера документации плеера. */
    private static final String RUTUBE_ID = "9e4cd81a6b2566e9d949881dbb53905e";

    private final PackDAO packDAO = new PackDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест источников видео", "Источники видео: YouTube, VK Видео, Rutube и поиск на Кинопоиске");
        String base = TestHttp.base(req);
        int vkPack = 0, rutubePack = 0;
        try {
            // ---------- Разбор ссылок ----------
            out.println("<h3>Ссылки на ролики (VideoLinkUtil)</h3><ol>");
            link(out, "YouTube «Поделиться» с отметкой: youtu.be/ID?t=95", "https://youtu.be/eRsGyueVLvQ?t=95", Pack.SourceType.YOUTUBE, "eRsGyueVLvQ", 95);
            link(out, "YouTube с t=1m35s", "https://www.youtube.com/watch?v=eRsGyueVLvQ&t=1m35s", Pack.SourceType.YOUTUBE, "eRsGyueVLvQ", 95);
            link(out, "VK: vk.com/video-22822305_456241864", "https://vk.com/video-22822305_456241864", Pack.SourceType.VK, "-22822305_456241864", null);
            link(out, "VK: vkvideo.ru с отметкой t=1m5s", "https://vkvideo.ru/video-22822305_456241864?t=1m5s", Pack.SourceType.VK, "-22822305_456241864", 65);
            link(out, "VK: ролик из ленты ?z=video…", "https://vk.com/video?z=video-22822305_456241864%2Fpl_cat_trends", Pack.SourceType.VK, "-22822305_456241864", null);
            link(out, "VK: код встраивания с ключом hash",
                    "<iframe src=\"https://vk.com/video_ext.php?oid=-22822305&amp;id=456241864&amp;hash=e037414127166efe&amp;hd=2\" width=\"853\"></iframe>",
                    Pack.SourceType.VK, "-22822305_456241864_e037414127166efe", null);
            link(out, "Rutube: rutube.ru/video/ID/?t=30", "https://rutube.ru/video/" + RUTUBE_ID + "/?t=30", Pack.SourceType.RUTUBE, RUTUBE_ID, 30);
            link(out, "Rutube: встроенный плеер /play/embed/ID", "https://rutube.ru/play/embed/" + RUTUBE_ID, Pack.SourceType.RUTUBE, RUTUBE_ID, null);
            link(out, "Rutube: закрытый ролик с ключом p", "https://rutube.ru/video/private/" + RUTUBE_ID + "/?p=Ab3_x-9", Pack.SourceType.RUTUBE, RUTUBE_ID + ":Ab3_x-9", null);
            step(out, "Чужие домены не принимаются: vk.com.evil.ru, rutube.ru.evil.com, javascript:",
                    !VideoLinkUtil.parse("https://vk.com.evil.ru/video-1_2").isPresent()
                            && !VideoLinkUtil.parse("https://rutube.ru.evil.com/video/" + RUTUBE_ID + "/").isPresent()
                            && !VideoLinkUtil.parse("javascript:alert(1)").isPresent());
            step(out, "Неполные ссылки не принимаются: rutube.ru/video/abc/, vk.com/video, пустая строка",
                    !VideoLinkUtil.parse("https://rutube.ru/video/abc/").isPresent() && !VideoLinkUtil.parse("https://vk.com/video").isPresent()
                            && !VideoLinkUtil.parse("").isPresent());

            // ---------- Адреса плееров ----------
            out.println("</ol><h3>Встроенные плееры и CSP</h3><ol>");
            String vkEmbed = VideoLinkUtil.embedUrl(Pack.SourceType.VK, "-22822305_456241864_e037414127166efe", 95, 125);
            step(out, "VK: " + TestHttp.esc(vkEmbed), "https://vk.com/video_ext.php?oid=-22822305&id=456241864&hash=e037414127166efe&autoplay=1&t=1m35s".equals(vkEmbed));
            String rtEmbed = VideoLinkUtil.embedUrl(Pack.SourceType.RUTUBE, RUTUBE_ID, 30, 60);
            step(out, "Rutube: " + TestHttp.esc(rtEmbed), ("https://rutube.ru/play/embed/" + RUTUBE_ID + "/?t=30&stopTime=60&autoplay=true").equals(rtEmbed));
            String csp = cspOf(base + "/login");
            step(out, "Content-Security-Policy: frame-src с vk.com, vk.ru, vkvideo.ru, rutube.ru; img-src с pic.rtbcdn.ru",
                    csp.contains("https://vk.com") && csp.contains("https://vk.ru") && csp.contains("https://vkvideo.ru")
                            && csp.contains("https://rutube.ru") && csp.contains("https://pic.rtbcdn.ru")
                            && !csp.matches(".*script-src[^;]*(vk|rutube).*"));

            // ---------- /api/video-info ----------
            out.println("</ol><h3>Сведения о ролике (/api/video-info)</h3><ol>");
            String vm = TestHttp.login(base, "VoiceMaster", "user123");
            String guest = TestHttp.login(base, "Viewer_01", "guest123");
            Reply r = TestHttp.get(base + "/api/video-info?url=" + enc("https://vk.com/video-22822305_456241864"), null);
            step(out, "Без входа → код " + r.status, r.status == 403);
            r = TestHttp.get(base + "/api/video-info?url=" + enc("https://vk.com/video-22822305_456241864"), guest);
            step(out, "Гостю → код " + r.status + " (паки создают игроки)", r.status == 403);
            r = TestHttp.get(base + "/api/video-info?url=" + enc("https://example.com/video/1"), vm);
            step(out, "Не ссылка на ролик → код " + r.status, r.status == 400 && r.body.contains("VK Видео или Rutube"));
            r = TestHttp.get(base + "/api/video-info?url=" + enc("https://vkvideo.ru/video-22822305_456241864?t=1m5s"), vm);
            step(out, "VK: " + TestHttp.esc(r.body), r.status == 200 && r.body.contains("\"source\":\"VK\"") && r.body.contains("\"start\":65"));
            r = TestHttp.get(base + "/api/video-info?url=" + enc("https://rutube.ru/video/" + RUTUBE_ID + "/?t=30"), vm);
            boolean rutubeNet = r.body.contains("\"thumbnail\":\"https://pic.");
            step(out, "Rutube: сервис, начало 30 с" + (rutubeNet ? ", название и превью с rutube.ru" : " (rutube.ru не ответил — название и превью пустые)")
                    + ": " + TestHttp.esc(r.body.length() > 300 ? r.body.substring(0, 300) + "…" : r.body),
                    r.status == 200 && r.body.contains("\"source\":\"RUTUBE\"") && r.body.contains("\"start\":30"));

            // ---------- Черновики из VK и Rutube ----------
            out.println("</ol><h3>Черновик пака по ссылке VK Видео и Rutube</h3><ol>");
            r = TestHttp.post(base + "/packs/new", vm, "source", "LINK", "link", "https://vk.com/video-22822305_456241864",
                    "clipStart", "10", "clipEnd", "40", "title", "Тест VK " + System.currentTimeMillis(), "film", "Проверка", "credit", "");
            vkPack = idOf(r);
            Pack vk = vkPack > 0 ? packDAO.findById(vkPack, 0).orElse(null) : null;
            step(out, "VK: черновик " + r.location + ", source_type " + (vk == null ? "-" : vk.getSourceType() + ", video_url " + vk.getVideoUrl()),
                    vk != null && vk.getSourceType() == Pack.SourceType.VK && "-22822305_456241864".equals(vk.getVideoUrl()) && vk.isEmbed());
            r = TestHttp.get(base + "/packs/" + vkPack, vm);
            step(out, "Страница пака VK: плеер vk.com по нажатию с 10 с и заглушка превью",
                    r.status == 200 && r.body.contains("https://vk.com/video_ext.php?oid=-22822305&id=456241864&autoplay=1&t=10s")
                            && r.body.contains(Pack.NO_POSTER));
            r = TestHttp.get(base + "/packs/edit?id=" + vkPack, vm);
            step(out, "Редактор разметки VK: data-source=\"VK\", ID ролика для плеера",
                    r.status == 200 && r.body.contains("data-source=\"VK\"") && r.body.contains("data-video-src=\"-22822305_456241864\""));
            r = TestHttp.get(base + "/api/packs/" + vkPack + "/script", vm);
            step(out, "Сценарий для студии: \"source\":\"VK\" и ID ролика", r.status == 200 && r.body.contains("\"source\":\"VK\"")
                    && r.body.contains("\"video\":\"-22822305_456241864\""));

            r = TestHttp.post(base + "/packs/new", vm, "source", "LINK", "link", "https://rutube.ru/video/" + RUTUBE_ID + "/",
                    "clipStart", "0", "clipEnd", "30", "title", "Тест Rutube " + System.currentTimeMillis(), "film", "Проверка", "credit", "");
            rutubePack = idOf(r);
            Pack rt = rutubePack > 0 ? packDAO.findById(rutubePack, 0).orElse(null) : null;
            step(out, "Rutube: черновик " + r.location + ", source_type " + (rt == null ? "-" : rt.getSourceType())
                            + ", превью " + (rt == null ? "-" : TestHttp.esc(String.valueOf(rt.getOwnPosterUrl()))),
                    rt != null && rt.getSourceType() == Pack.SourceType.RUTUBE && RUTUBE_ID.equals(rt.getVideoUrl())
                            && (!rutubeNet || (rt.getOwnPosterUrl() != null && rt.getOwnPosterUrl().startsWith("https://pic."))));
            if (rutubeNet) {
                r = TestHttp.post(base + "/packs/new", vm, "source", "LINK", "link", "https://rutube.ru/video/" + RUTUBE_ID + "/",
                        "clipStart", "350", "clipEnd", "380", "title", "Тест", "film", "Проверка", "credit", "");
                step(out, "Rutube: сцена 350–380 с у ролика 6:04 отклонена — «конец сцены не может быть позже»",
                        r.status == 200 && r.body.contains("Ролик длится 6:04"));
            }
            r = TestHttp.post(base + "/packs/new", vm, "source", "LINK", "link", "https://vk.com.evil.ru/video-1_2",
                    "clipStart", "0", "clipEnd", "30", "title", "Тест", "film", "Проверка", "credit", "");
            step(out, "Чужой домен в мастере отклонён: «не ссылка на ролик YouTube, VK Видео или Rutube»",
                    r.status == 200 && r.body.contains("Это не ссылка на ролик YouTube, VK Видео или Rutube"));

            // ---------- Кинопоиск ----------
            out.println("</ol><h3>Поиск фильма на Кинопоиске (/api/films)</h3><ol>");
            r = TestHttp.get(base + "/api/films?q=" + enc("Шрек"), guest);
            step(out, "Гостю → код " + r.status, r.status == 403);
            r = TestHttp.get(base + "/api/films?q=" + enc("Ш"), vm);
            step(out, "Слишком короткий запрос → код " + r.status, r.status == 400);
            if (!KinopoiskService.isConfigured()) {
                r = TestHttp.get(base + "/api/films?q=" + enc("Шрек"), vm);
                step(out, "Ключа kinopoisk.apiKey нет → код " + r.status + ": «не настроен», мастер показывает подсказку вместо поиска",
                        r.status == 503 && r.body.contains("не настроен") && TestHttp.get(base + "/packs/new", vm).body.contains("kinopoisk.apiKey"));
            } else {
                r = TestHttp.get(base + "/api/films?q=" + enc("Шрек"), vm);
                Matcher film = Pattern.compile("\"id\":(\\d+)").matcher(r.body);
                step(out, "«Шрек»: " + TestHttp.esc(r.body.length() > 200 ? r.body.substring(0, 200) + "…" : r.body),
                        r.status == 200 && r.body.contains("Шрек") && film.find());
                int filmId = film.find(0) ? Integer.parseInt(film.group(1)) : 0;
                r = TestHttp.get(base + "/api/films/" + filmId + "/videos", vm);
                step(out, "Ролики фильма " + filmId + ": только YouTube, VK Видео и Rutube — " + TestHttp.esc(r.body.length() > 200 ? r.body.substring(0, 200) + "…" : r.body),
                        r.status == 200 && r.body.startsWith("{\"videos\":[") && !r.body.contains("KINOPOISK_WIDGET"));
                step(out, "Мастер показывает поиск фильма", TestHttp.get(base + "/packs/new", vm).body.contains("data-film-search"));
            }
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>");
        } finally {
            try {
                if (vkPack > 0) packDAO.delete(vkPack);
                if (rutubePack > 0) packDAO.delete(rutubePack);
            } catch (Exception ignored) {
                // временные черновики можно удалить вручную
            }
        }
        out.println("</body></html>");
    }

    private static void link(PrintWriter out, String text, String url, Pack.SourceType type, String id, Integer start) {
        Optional<VideoLinkUtil.Link> l = VideoLinkUtil.parse(url);
        step(out, text + " → " + l.map(x -> x.type + " " + x.id + (x.start == null ? "" : ", начало " + x.start + " с")).orElse("не распознана"),
                l.isPresent() && l.get().type == type && id.equals(l.get().id) && java.util.Objects.equals(start, l.get().start));
    }

    private static int idOf(Reply r) {
        Matcher m = PACK_ID.matcher(r.location == null ? "" : r.location);
        return r.status == 302 && m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static String cspOf(String url) throws IOException {
        java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        try {
            String csp = con.getHeaderField("Content-Security-Policy");
            return csp == null ? "" : csp;
        } finally {
            con.disconnect();
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
