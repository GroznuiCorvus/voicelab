package com.voicelab.service;

import com.voicelab.util.VideoLinkUtil;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Поиск фильма на Кинопоиске для мастера пака (Kinopoisk API Unofficial, kinopoiskapiunofficial.tech):
 * название, год и постер фильма и его трейлеры и отрывки, которые можно встроить (YouTube, VK Видео, Rutube).
 * Самих фильмов API не отдаёт — только описание и ссылки на ролики.
 * Ключ — параметр {@code kinopoisk.apiKey} в conf/voicelab.properties сервера Tomcat; без него поиск выключен.
 */
public final class KinopoiskService {

    private static final String API = "https://kinopoiskapiunofficial.tech/api";
    private static final String KEY_PARAM = "kinopoisk.apiKey";
    private static final int MAX_FILMS = 10;

    private KinopoiskService() {
    }

    /** Фильм из результатов поиска. */
    public static final class Film {
        /** ID фильма на Кинопоиске. */
        public int id;
        /** Название по-русски (или по-английски, если русского нет). */
        public String name;
        /** Год выхода. */
        public String year;
        /** Маленький постер. */
        public String poster;
    }

    /** Ролик фильма, который можно сделать сценой пака. */
    public static final class Video {
        /** Название ролика: «Трейлер», «Отрывок» и т.п. */
        public String name;
        /** Ссылка на ролик. */
        public String url;
        /** Сервис ролика: YOUTUBE, VK или RUTUBE. */
        public String source;
    }

    /** Поиск настроен: в conf/voicelab.properties есть ключ API. */
    public static boolean isConfigured() {
        return ExternalApi.config(KEY_PARAM) != null;
    }

    /**
     * Ищет фильмы по названию.
     * @param keyword название целиком или частью
     * @return до 10 фильмов
     * @throws IOException ключ не задан, неверен, исчерпан лимит или Кинопоиск не ответил
     */
    public static List<Film> search(String keyword) throws IOException {
        ExternalApi.Reply r = call("/v2.1/films/search-by-keyword?page=1&keyword=" + URLEncoder.encode(keyword, StandardCharsets.UTF_8));
        List<Film> films = new ArrayList<>();
        Object list = r.json instanceof Map ? ((Map<?, ?>) r.json).get("films") : null;
        if (list instanceof List) {
            for (Object f : (List<?>) list) {
                String id = ExternalApi.str(f, "filmId");
                if (id == null || !id.matches("\\d{1,9}")) continue;
                Film film = new Film();
                film.id = Integer.parseInt(id);
                film.name = Optional.ofNullable(ExternalApi.str(f, "nameRu")).orElse(ExternalApi.str(f, "nameEn"));
                if (film.name == null) continue;
                String year = ExternalApi.str(f, "year");
                film.year = year != null && year.matches("\\d{4}") ? year : null;
                String poster = ExternalApi.str(f, "posterUrlPreview");
                // постеры отдаёт сам сервис — только этот хост разрешён в img-src
                film.poster = poster != null && poster.startsWith("https://kinopoiskapiunofficial.tech/") ? poster : null;
                films.add(film);
                if (films.size() == MAX_FILMS) break;
            }
        }
        return films;
    }

    /**
     * Трейлеры и отрывки фильма, которые встраиваются в плеер пака.
     * Ролики «виджета Кинопоиска» и Яндекс Диска не встраиваются — они пропускаются.
     * @param filmId ID фильма на Кинопоиске
     * @return ролики YouTube, VK Видео и Rutube
     * @throws IOException ключ не задан, неверен, исчерпан лимит или Кинопоиск не ответил
     */
    public static List<Video> videos(int filmId) throws IOException {
        ExternalApi.Reply r = call("/v2.2/films/" + filmId + "/videos");
        List<Video> videos = new ArrayList<>();
        Object items = r.json instanceof Map ? ((Map<?, ?>) r.json).get("items") : null;
        if (items instanceof List) {
            for (Object item : (List<?>) items) {
                String url = ExternalApi.str(item, "url");
                Optional<VideoLinkUtil.Link> link = VideoLinkUtil.parse(url);
                if (!link.isPresent()) continue;
                Video v = new Video();
                v.name = Optional.ofNullable(ExternalApi.str(item, "name")).orElse("Ролик");
                v.url = url;
                v.source = link.get().type.name();
                videos.add(v);
            }
        }
        return videos;
    }

    private static ExternalApi.Reply call(String path) throws IOException {
        String key = ExternalApi.config(KEY_PARAM);
        if (key == null) {
            throw new IOException("Поиск по Кинопоиску не настроен: нет ключа " + KEY_PARAM + " в conf/voicelab.properties");
        }
        ExternalApi.Reply r = ExternalApi.getJson(API + path, "X-API-KEY", key);
        if (r.status == 401) throw new IOException("Кинопоиск не принял ключ API");
        if (r.status == 402) throw new IOException("Дневной лимит запросов к Кинопоиску исчерпан — попробуйте завтра");
        if (r.status == 429) throw new IOException("Слишком много запросов к Кинопоиску — подождите немного");
        if (r.status == 404) throw new IOException("Фильм не найден на Кинопоиске");
        if (r.status != 200 || r.json == null) throw new IOException("Кинопоиск не ответил (код " + r.status + ")");
        return r;
    }
}
