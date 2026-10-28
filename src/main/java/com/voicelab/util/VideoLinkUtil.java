package com.voicelab.util;

import com.voicelab.models.Pack;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ссылки на ролики YouTube, VK Видео и Rutube для мастера пака.
 * Понимает обычные ссылки, ссылки «Поделиться» с отметкой времени и код встраивания {@code <iframe src="…">}:
 *   YouTube — всё, что понимает {@link YouTubeUtil}, время {@code t=95}, {@code t=1m35s} или {@code start=95};
 *   VK — {@code vk.com/video-22822305_456241864}, {@code vkvideo.ru/video…}, {@code ?z=video…},
 *        {@code video_ext.php?oid=…&id=…&hash=…}, время {@code t=1m35s};
 *   Rutube — {@code rutube.ru/video/ID/}, {@code /play/embed/ID}, {@code /shorts/ID}, закрытые {@code /video/private/ID/?p=КЛЮЧ}, время {@code t=95}.
 * Отметка времени становится началом сцены — не нужно перематывать ролик вручную.
 * В packs.video_url хранится только идентификатор: YouTube — 11 символов; VK — {@code oid_id} или {@code oid_id_hash};
 * Rutube — 32 символа или {@code ID:КЛЮЧ} для закрытого ролика.
 */
public final class VideoLinkUtil {

    private static final Pattern IFRAME_SRC = Pattern.compile("(?i)<iframe[^>]*\\ssrc\\s*=\\s*[\"']([^\"']+)[\"']");
    private static final Pattern VK_PATH = Pattern.compile("video(-?\\d{1,20})_(\\d{1,20})");
    private static final Pattern VK_ID = Pattern.compile("^(-?\\d{1,20})_(\\d{1,20})(?:_([0-9a-f]{1,40}))?$");
    private static final Pattern RUTUBE_PATH = Pattern.compile("^/(?:video(?:/private)?|play/embed|shorts)/([0-9a-f]{32})(?:/.*)?$");
    private static final Pattern RUTUBE_ID = Pattern.compile("^([0-9a-f]{32})(?::([A-Za-z0-9_-]{1,64}))?$");
    private static final Pattern TIME = Pattern.compile("^(?:(\\d{1,2})h)?(?:(\\d{1,4})m)?(?:(\\d{1,6})s?)?$");

    private VideoLinkUtil() {
    }

    /** Разобранная ссылка: откуда ролик, его идентификатор для packs.video_url и отметка времени, если была. */
    public static final class Link {
        /** Сервис ролика. */
        public final Pack.SourceType type;
        /** Идентификатор для packs.video_url. */
        public final String id;
        /** Отметка времени из ссылки, сек; null — ссылка без неё. */
        public final Integer start;

        Link(Pack.SourceType type, String id, Integer start) {
            this.type = type;
            this.id = id;
            this.start = start;
        }
    }

    // ======================== Разбор ссылки ========================

    /**
     * Разбирает ссылку или код встраивания.
     * @param text то, что вставил игрок
     * @return сервис, идентификатор и время; пусто — это не ссылка на ролик YouTube, VK Видео или Rutube
     */
    public static Optional<Link> parse(String text) {
        if (text == null || text.trim().isEmpty() || text.length() > 2000) {
            return Optional.empty();
        }
        String value = text.trim();
        Matcher frame = IFRAME_SRC.matcher(value);
        if (frame.find()) {
            value = frame.group(1).replace("&amp;", "&");
        }
        if (value.startsWith("//")) {
            value = "https:" + value;
        } else if (!value.matches("(?i)^https?://.*")) {
            value = "https://" + value;
        }
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
        if (uri.getHost() == null) {
            return Optional.empty();
        }
        String host = uri.getHost().toLowerCase();
        String path = uri.getPath() == null ? "" : uri.getPath();
        String query = uri.getRawQuery();

        Optional<String> youtube = YouTubeUtil.extractVideoId(value);
        if (youtube.isPresent()) {
            String t = param(query, "t");
            return Optional.of(new Link(Pack.SourceType.YOUTUBE, youtube.get(), seconds(t != null ? t : param(query, "start"))));
        }
        if (isVkHost(host)) {
            return vk(path, query);
        }
        if (host.equals("rutube.ru") || host.equals("www.rutube.ru") || host.equals("m.rutube.ru")) {
            Matcher m = RUTUBE_PATH.matcher(path);
            if (!m.matches()) {
                return Optional.empty();
            }
            String key = param(query, "p");
            String id = m.group(1) + (key != null && key.matches("[A-Za-z0-9_-]{1,64}") ? ":" + key : "");
            return Optional.of(new Link(Pack.SourceType.RUTUBE, id, seconds(param(query, "t"))));
        }
        // Любой другой домен (в т.ч. vk.com.evil.ru) не принимается
        return Optional.empty();
    }

    private static Optional<Link> vk(String path, String query) {
        String oid = null, vid = null, hash = null;
        if (path.equals("/video_ext.php") || path.equals("/video_embed.php")) {
            oid = param(query, "oid");
            vid = param(query, "id");
            hash = param(query, "hash");
        } else {
            Matcher m = VK_PATH.matcher(path);
            if (!m.find()) {
                String z = param(query, "z");     // vk.com/video?z=video-1_2%2Fpl_cat_trends
                m = z == null ? null : VK_PATH.matcher(z);
                if (m == null || !m.find()) {
                    return Optional.empty();
                }
            }
            oid = m.group(1);
            vid = m.group(2);
        }
        if (oid == null || vid == null || !oid.matches("-?\\d{1,20}") || !vid.matches("\\d{1,20}")) {
            return Optional.empty();
        }
        String id = oid + "_" + vid + (hash != null && hash.matches("[0-9a-f]{1,40}") ? "_" + hash : "");
        return Optional.of(new Link(Pack.SourceType.VK, id, seconds(param(query, "t"))));
    }

    private static boolean isVkHost(String host) {
        return host.equals("vk.com") || host.equals("vk.ru") || host.equals("vkvideo.ru")
                || host.equals("www.vk.com") || host.equals("m.vk.com") || host.equals("m.vk.ru")
                || host.equals("www.vkvideo.ru") || host.equals("m.vkvideo.ru");
    }

    // ======================== Адреса для страниц ========================

    /**
     * Встроенный плеер с начала и до конца сцены, для страницы пака (запускается по нажатию).
     * @param type сервис
     * @param id идентификатор из packs.video_url
     * @param start начало сцены, сек
     * @param end конец сцены, сек
     * @return адрес для iframe; null — не встраиваемый источник
     */
    public static String embedUrl(Pack.SourceType type, String id, int start, int end) {
        switch (type) {
            case YOUTUBE:
                return "https://www.youtube-nocookie.com/embed/" + id + "?start=" + start + "&end=" + end + "&rel=0&autoplay=1";
            case VK: {
                Matcher m = VK_ID.matcher(id);
                if (!m.matches()) return null;
                return "https://vk.com/video_ext.php?oid=" + m.group(1) + "&id=" + m.group(2)
                        + (m.group(3) != null ? "&hash=" + m.group(3) : "") + "&autoplay=1&t=" + vkTime(start);
            }
            case RUTUBE: {
                Matcher m = RUTUBE_ID.matcher(id);
                if (!m.matches()) return null;
                return "https://rutube.ru/play/embed/" + m.group(1) + "/?t=" + start + "&stopTime=" + end + "&autoplay=true"
                        + (m.group(2) != null ? "&p=" + m.group(2) : "");
            }
            default:
                return null;
        }
    }

    /**
     * Ролик на сайте сервиса с начала сцены — ссылка для страницы без JavaScript.
     * @param type сервис
     * @param id идентификатор из packs.video_url
     * @param start начало сцены, сек
     * @return адрес страницы ролика
     */
    public static String watchUrl(Pack.SourceType type, String id, int start) {
        switch (type) {
            case YOUTUBE:
                return "https://www.youtube.com/watch?v=" + id + "&t=" + start + "s";
            case VK: {
                Matcher m = VK_ID.matcher(id);
                return m.matches() ? "https://vkvideo.ru/video" + m.group(1) + "_" + m.group(2) + "?t=" + vkTime(start) : null;
            }
            case RUTUBE: {
                Matcher m = RUTUBE_ID.matcher(id);
                return m.matches() ? "https://rutube.ru/video/" + (m.group(2) != null ? "private/" : "") + m.group(1) + "/?t=" + start
                        + (m.group(2) != null ? "&p=" + m.group(2) : "") : null;
            }
            default:
                return null;
        }
    }

    /** Название сервиса для подписей. */
    public static String title(Pack.SourceType type) {
        switch (type) {
            case YOUTUBE: return "YouTube";
            case VK: return "VK Видео";
            case RUTUBE: return "Rutube";
            default: return "файл";
        }
    }

    // ======================== Вспомогательные методы ========================

    /** «95», «95s», «1m35s», «1h2m3s» → секунды; null — нет отметки или она непонятна. */
    static Integer seconds(String t) {
        if (t == null || t.isEmpty()) {
            return null;
        }
        Matcher m = TIME.matcher(t.toLowerCase());
        if (!m.matches() || (m.group(1) == null && m.group(2) == null && m.group(3) == null)) {
            return null;
        }
        long sec = (m.group(1) == null ? 0 : Long.parseLong(m.group(1)) * 3600)
                + (m.group(2) == null ? 0 : Long.parseLong(m.group(2)) * 60)
                + (m.group(3) == null ? 0 : Long.parseLong(m.group(3)));
        return sec > 24 * 3600 ? null : (int) sec;
    }

    /** Время в формате VK: 95 → «1m35s». */
    private static String vkTime(int sec) {
        return (sec >= 3600 ? sec / 3600 + "h" : "") + (sec >= 60 ? sec % 3600 / 60 + "m" : "") + sec % 60 + "s";
    }

    private static String param(String query, String name) {
        if (query == null) {
            return null;
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
