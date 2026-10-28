package com.voicelab.service;

import com.voicelab.models.Pack;
import com.voicelab.util.VideoLinkUtil;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Сведения о ролике по ссылке для мастера пака: название, превью и длительность.
 * YouTube — превью по известному адресу; Rutube — открытый API {@code rutube.ru/api/video/ID/};
 * у VK Видео без ключа API сведений нет — пак получает заглушку превью.
 */
public final class VideoInfoService {

    private static final Logger LOG = Logger.getLogger(VideoInfoService.class.getName());

    private VideoInfoService() {
    }

    /** Что удалось узнать о ролике; пустые поля — неизвестно. */
    public static final class Info {
        /** Название ролика на сервисе. */
        public String title;
        /** Адрес превью-картинки. */
        public String thumbnail;
        /** Длительность ролика, сек; null — неизвестна. */
        public Integer duration;
    }

    /**
     * Узнаёт название, превью и длительность ролика. Ошибки сети не мешают создать пак — поля просто остаются пустыми.
     * @param link разобранная ссылка
     * @return сведения о ролике
     */
    public static Info info(VideoLinkUtil.Link link) {
        Info info = new Info();
        if (link.type == Pack.SourceType.YOUTUBE) {
            info.thumbnail = "https://i.ytimg.com/vi/" + link.id + "/hqdefault.jpg";
        } else if (link.type == Pack.SourceType.RUTUBE) {
            String[] parts = link.id.split(":", 2);
            String url = "https://rutube.ru/api/video/" + parts[0] + "/" + (parts.length > 1 ? "?p=" + parts[1] : "");
            try {
                ExternalApi.Reply r = ExternalApi.getJson(url, null, null);
                if (r.status == 200) {
                    info.title = ExternalApi.str(r.json, "title");
                    String thumb = ExternalApi.str(r.json, "thumbnail_url");
                    // только хосты, разрешённые в img-src (SecurityHeadersFilter): иначе браузер не покажет картинку
                    info.thumbnail = thumb != null && thumb.matches("https://pic\\.(rtbcdn|rutubelist)\\.ru/[^\"'<>\\s]{1,400}") ? thumb : null;
                    String d = ExternalApi.str(r.json, "duration");
                    info.duration = d != null && d.matches("\\d{1,6}") ? Integer.valueOf(d) : null;
                }
            } catch (IOException e) {
                LOG.log(Level.INFO, "Rutube не ответил: {0}", e.getMessage());
            }
        }
        return info;
    }
}
