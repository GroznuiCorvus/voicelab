package com.voicelab.util;

import com.voicelab.models.Pack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Разбор ссылок на ролики YouTube, VK Видео и Rutube и адреса встроенных плееров. */
class VideoLinkUtilTest {

    private static VideoLinkUtil.Link link(String text) {
        Optional<VideoLinkUtil.Link> l = VideoLinkUtil.parse(text);
        assertTrue(l.isPresent(), "ссылка не распознана: " + text);
        return l.get();
    }

    // ===== YouTube =====

    @Test
    void youtubeWatchWithTime() {
        VideoLinkUtil.Link l = link("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1m35s");
        assertEquals(Pack.SourceType.YOUTUBE, l.type);
        assertEquals("dQw4w9WgXcQ", l.id);
        assertEquals(95, l.start);
    }

    @Test
    void youtubeShortLinkWithoutScheme() {
        VideoLinkUtil.Link l = link("youtu.be/dQw4w9WgXcQ?t=42");
        assertEquals("dQw4w9WgXcQ", l.id);
        assertEquals(42, l.start);
    }

    // ===== VK Видео =====

    @Test
    void vkVideoPage() {
        VideoLinkUtil.Link l = link("https://vkvideo.ru/video-22822305_456241864?t=1m5s");
        assertEquals(Pack.SourceType.VK, l.type);
        assertEquals("-22822305_456241864", l.id);
        assertEquals(65, l.start);
    }

    @Test
    void vkPlaylistParameter() {
        assertEquals("-1_2", link("https://vk.com/video?z=video-1_2%2Fpl_cat_trends").id);
    }

    @Test
    void vkEmbedCodeKeepsHash() {
        VideoLinkUtil.Link l = link("<iframe src=\"https://vk.com/video_ext.php?oid=-1&amp;id=2&amp;hash=abc123\" width=\"640\"></iframe>");
        assertEquals("-1_2_abc123", l.id);
        assertNull(l.start);
    }

    // ===== Rutube =====

    @Test
    void rutubeVideo() {
        String id = "0123456789abcdef0123456789abcdef";
        VideoLinkUtil.Link l = link("https://rutube.ru/video/" + id + "/?t=30");
        assertEquals(Pack.SourceType.RUTUBE, l.type);
        assertEquals(id, l.id);
        assertEquals(30, l.start);
    }

    @Test
    void rutubePrivateKey() {
        String id = "0123456789abcdef0123456789abcdef";
        assertEquals(id + ":Key_1", link("https://rutube.ru/video/private/" + id + "/?p=Key_1").id);
    }

    // ===== Чужие и неверные ссылки =====

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "просто текст", "https://vk.com.evil.ru/video-1_2",
            "https://example.com/watch?v=dQw4w9WgXcQ", "https://rutube.ru/video/short/", "https://vk.com/id1"})
    void foreignOrBrokenLinksRejected(String text) {
        assertFalse(VideoLinkUtil.parse(text).isPresent(), text);
    }

    @Test
    void nullAndTooLongRejected() {
        assertFalse(VideoLinkUtil.parse(null).isPresent());
        assertFalse(VideoLinkUtil.parse("https://youtu.be/dQw4w9WgXcQ?x=" + "a".repeat(2000)).isPresent());
    }

    // ===== Отметка времени =====

    @Test
    void timeFormats() {
        assertEquals(95, VideoLinkUtil.seconds("95"));
        assertEquals(95, VideoLinkUtil.seconds("95s"));
        assertEquals(95, VideoLinkUtil.seconds("1m35s"));
        assertEquals(3723, VideoLinkUtil.seconds("1h2m3s"));
        assertNull(VideoLinkUtil.seconds(""));
        assertNull(VideoLinkUtil.seconds("abc"));
        assertNull(VideoLinkUtil.seconds("99h"), "больше суток — не отметка");
    }

    // ===== Адреса плееров =====

    @Test
    void embedUrls() {
        assertEquals("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ?start=10&end=40&rel=0&autoplay=1",
                VideoLinkUtil.embedUrl(Pack.SourceType.YOUTUBE, "dQw4w9WgXcQ", 10, 40));
        assertEquals("https://vk.com/video_ext.php?oid=-1&id=2&hash=ab&autoplay=1&t=1m35s",
                VideoLinkUtil.embedUrl(Pack.SourceType.VK, "-1_2_ab", 95, 120));
        assertTrue(VideoLinkUtil.embedUrl(Pack.SourceType.RUTUBE, "0123456789abcdef0123456789abcdef", 5, 25)
                .contains("?t=5&stopTime=25"));
        assertNull(VideoLinkUtil.embedUrl(Pack.SourceType.VK, "не-id", 0, 10), "чужой идентификатор в адрес не попадает");
        assertNull(VideoLinkUtil.embedUrl(Pack.SourceType.LOCAL, "/media/video/1.mp4", 0, 10));
    }

    @Test
    void watchUrls() {
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=7s", VideoLinkUtil.watchUrl(Pack.SourceType.YOUTUBE, "dQw4w9WgXcQ", 7));
        assertEquals("https://vkvideo.ru/video-1_2?t=0s", VideoLinkUtil.watchUrl(Pack.SourceType.VK, "-1_2", 0));
        assertEquals("https://rutube.ru/video/private/0123456789abcdef0123456789abcdef/?t=3&p=k",
                VideoLinkUtil.watchUrl(Pack.SourceType.RUTUBE, "0123456789abcdef0123456789abcdef:k", 3));
    }
}
