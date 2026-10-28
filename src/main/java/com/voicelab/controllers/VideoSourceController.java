package com.voicelab.controllers;

import com.voicelab.models.User;
import com.voicelab.service.KinopoiskService;
import com.voicelab.service.VideoInfoService;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.RateLimiter;
import com.voicelab.util.Validator;
import com.voicelab.util.VideoLinkUtil;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Источники видео для мастера пака (после плана, 28.10.2026).
 *   GET /api/video-info?url=…        — что это за ролик: сервис, ID, отметка времени, название, превью, длительность
 *   GET /api/films?q=…               — поиск фильма на Кинопоиске: название, год, постер
 *   GET /api/films/{id}/videos       — трейлеры и отрывки фильма, которые можно встроить (YouTube, VK Видео, Rutube)
 * Только для игроков, которые могут создавать паки; запросы к чужим сервисам — не чаще 30 в минуту на игрока.
 */
@WebServlet(urlPatterns = {"/api/video-info", "/api/films", "/api/films/*"})
public class VideoSourceController extends BaseController {

    private static final long serialVersionUID = 1L;

    /** 30 запросов к чужим сервисам в минуту на игрока: дневной лимит ключа Кинопоиска общий на всех. */
    static final RateLimiter LOOKUPS = new RateLimiter(30, 60 * 1000L);

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = currentUser(req);
        if (user == null || !user.canManageRooms()) {
            error(resp, HttpServletResponse.SC_FORBIDDEN, "Искать видео может игрок, который создаёт паки");
            return;
        }
        if (!LOOKUPS.tryAcquire("user:" + user.getId())) {
            error(resp, 429, "Слишком много запросов — подождите минуту");
            return;
        }
        if ("/api/video-info".equals(req.getServletPath())) {
            videoInfo(req, resp);
            return;
        }
        String path = req.getPathInfo();
        if (path == null || "/".equals(path)) {
            searchFilms(req, resp);
        } else if (path.matches("/\\d{1,9}/videos")) {
            filmVideos(Integer.parseInt(path.substring(1, path.indexOf('/', 1))), resp);
        } else {
            error(resp, HttpServletResponse.SC_NOT_FOUND, "Нет такого запроса");
        }
    }

    // ======================== Ссылка на ролик ========================

    private void videoInfo(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Optional<VideoLinkUtil.Link> link = VideoLinkUtil.parse(req.getParameter("url"));
        if (!link.isPresent()) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Это не ссылка на ролик YouTube, VK Видео или Rutube");
            return;
        }
        VideoLinkUtil.Link l = link.get();
        VideoInfoService.Info info = VideoInfoService.info(l);
        json(resp, "{\"source\":" + JsonUtil.quote(l.type.name())
                + ",\"sourceTitle\":" + JsonUtil.quote(VideoLinkUtil.title(l.type))
                + ",\"id\":" + JsonUtil.quote(l.id)
                + ",\"start\":" + (l.start == null ? "null" : l.start)
                + ",\"title\":" + JsonUtil.quote(info.title)
                + ",\"thumbnail\":" + JsonUtil.quote(info.thumbnail)
                + ",\"duration\":" + (info.duration == null ? "null" : info.duration) + "}");
    }

    // ======================== Кинопоиск ========================

    private void searchFilms(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String q = Validator.clean(req.getParameter("q"));
        if (q.length() < 2 || q.length() > 100) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Введите название фильма — от 2 до 100 символов");
            return;
        }
        if (!KinopoiskService.isConfigured()) {
            error(resp, HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Поиск по Кинопоиску не настроен на этом сервере");
            return;
        }
        try {
            List<KinopoiskService.Film> films = KinopoiskService.search(q);
            json(resp, "{\"films\":[" + films.stream().map(f -> "{\"id\":" + f.id
                    + ",\"name\":" + JsonUtil.quote(f.name)
                    + ",\"year\":" + JsonUtil.quote(f.year)
                    + ",\"poster\":" + JsonUtil.quote(f.poster) + "}").collect(Collectors.joining(",")) + "]}");
        } catch (IOException e) {
            error(resp, HttpServletResponse.SC_BAD_GATEWAY, e.getMessage());
        }
    }

    private void filmVideos(int filmId, HttpServletResponse resp) throws IOException {
        if (!KinopoiskService.isConfigured()) {
            error(resp, HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Поиск по Кинопоиску не настроен на этом сервере");
            return;
        }
        try {
            List<KinopoiskService.Video> videos = KinopoiskService.videos(filmId);
            json(resp, "{\"videos\":[" + videos.stream().map(v -> "{\"name\":" + JsonUtil.quote(v.name)
                    + ",\"url\":" + JsonUtil.quote(v.url)
                    + ",\"source\":" + JsonUtil.quote(v.source) + "}").collect(Collectors.joining(",")) + "]}");
        } catch (IOException e) {
            error(resp, HttpServletResponse.SC_BAD_GATEWAY, e.getMessage());
        }
    }
}
