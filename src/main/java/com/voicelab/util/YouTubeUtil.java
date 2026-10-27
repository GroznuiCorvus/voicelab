package com.voicelab.util;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Проверка ссылок на YouTube (по ТЗ: «валидация ссылки» при создании комнаты).
 * Понимает все распространённые формы ссылок:
 *   https://www.youtube.com/watch?v=ID      https://youtu.be/ID
 *   https://www.youtube.com/embed/ID        https://www.youtube.com/shorts/ID
 *   {@code https://m.youtube.com/watch?v=ID&t=30s}  (лишние параметры отбрасываются)
 * ID видео на YouTube — всегда 11 символов: латиница, цифры, «-» и «_».
 */
public final class YouTubeUtil {

    private static final Pattern VIDEO_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");

    private YouTubeUtil() {
    }

    /** Достаёт ID видео из ссылки. Пустой Optional — ссылка не является ссылкой на видео YouTube. */
    public static Optional<String> extractVideoId(String url) {
        if (url == null || url.trim().isEmpty()) {
            return Optional.empty();
        }
        String value = url.trim();
        if (!value.matches("(?i)^https?://.*")) {
            value = "https://" + value; // пользователь мог вставить ссылку без https://
        }

        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
        String host = uri.getHost();
        String path = uri.getPath() == null ? "" : uri.getPath();
        if (host == null) {
            return Optional.empty();
        }
        host = host.toLowerCase();

        String id = null;
        if (host.equals("youtu.be")) {
            id = firstSegment(path);
        } else if (host.equals("youtube.com") || host.equals("www.youtube.com") || host.equals("m.youtube.com")) {
            if (path.equals("/watch")) {
                id = queryParam(uri.getRawQuery(), "v");
            } else if (path.startsWith("/embed/") || path.startsWith("/shorts/") || path.startsWith("/live/")) {
                id = firstSegment(path.substring(path.indexOf('/', 1)));
            }
        }
        // Любой другой домен (в т.ч. youtube.com.evil.com) не принимается
        return id != null && VIDEO_ID.matcher(id).matches() ? Optional.of(id) : Optional.empty();
    }

    /** Это ссылка на ролик YouTube, из которой можно взять ID. */
    public static boolean isValid(String url) {
        return extractVideoId(url).isPresent();
    }

    /** Приводит ссылку к единому виду https://www.youtube.com/watch?v=ID — так она хранится в БД. */
    public static Optional<String> normalize(String url) {
        return extractVideoId(url).map(id -> "https://www.youtube.com/watch?v=" + id);
    }

    /** Превью-кадр видео 320×180 для списка комнат (картинка с серверов YouTube). */
    public static Optional<String> thumbnailUrl(String url) {
        return extractVideoId(url).map(id -> "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg");
    }

    /** Адрес для встраивания в плеер студии (YouTube IFrame, день 13). */
    public static Optional<String> embedUrl(String url) {
        return extractVideoId(url).map(id -> "https://www.youtube.com/embed/" + id);
    }

    // ======================== Вспомогательные методы ========================

    /** "/ID/что-то" → "ID" */
    private static String firstSegment(String path) {
        if (path == null || path.length() < 2) {
            return null;
        }
        String rest = path.substring(1);
        int slash = rest.indexOf('/');
        return slash >= 0 ? rest.substring(0, slash) : rest;
    }

    /** Значение параметра из строки запроса "v=ID&t=30s". */
    private static String queryParam(String query, String name) {
        if (query == null) {
            return null;
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return pair.substring(eq + 1);
            }
        }
        return null;
    }
}
