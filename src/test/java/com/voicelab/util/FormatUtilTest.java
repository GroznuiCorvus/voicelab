package com.voicelab.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** JSON, сигнатуры файлов и склонение по числу. */
class FormatUtilTest {

    // ===== JsonUtil =====

    @Test
    void quoteEscapesHtml() {
        assertEquals("\"\\u003cscript\\u003e \\\"a\\\" \\u0026 b\\n\"", JsonUtil.quote("<script> \"a\" & b\n"));
        assertEquals("null", JsonUtil.quote(null));
        assertEquals("\"\\u0001\"", JsonUtil.quote("\u0001"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void parseObjectsAndArrays() {
        Map<String, Object> m = (Map<String, Object>) JsonUtil.parse(
                "{\"name\":\"Пингвин\\u0021\",\"n\":-1.5e1,\"ok\":true,\"none\":null,\"list\":[1,\"два\",[]]}");
        assertEquals("Пингвин!", m.get("name"));
        assertEquals(-15.0, m.get("n"));
        assertEquals(Boolean.TRUE, m.get("ok"));
        assertTrue(m.containsKey("none") && m.get("none") == null);
        assertEquals(List.of(1.0, "два", List.of()), m.get("list"));
        assertEquals(List.of("name", "n", "ok", "none", "list"), List.copyOf(m.keySet()), "порядок ключей сохраняется");
    }

    @Test
    void quoteParseRoundTrip() {
        String s = "Реплика «в кавычках» \"и\" \\ <тег> & \t табуляция";
        assertEquals(s, JsonUtil.parse(JsonUtil.quote(s)));
    }

    @Test
    void badJsonRejected() {
        for (String bad : new String[]{"", "{", "{\"a\":}", "[1,]", "{\"a\":1} лишнее", "'одинарные'", null}) {
            assertThrows(IllegalArgumentException.class, () -> JsonUtil.parse(bad), String.valueOf(bad));
        }
    }

    @Test
    void tooDeepRejected() {
        assertThrows(IllegalArgumentException.class, () -> JsonUtil.parse("[".repeat(100) + "]".repeat(100)));
    }

    // ===== FileSignature =====

    private static Optional<String> detect(byte[] head) {
        return FileSignature.detect(head, head.length);
    }

    private static byte[] bytes(int... b) {
        byte[] out = new byte[b.length];
        for (int i = 0; i < b.length; i++) out[i] = (byte) b[i];
        return out;
    }

    @Test
    void signatures() {
        assertEquals(Optional.of("mp4"), detect("\0\0\0\u0018ftypmp42".getBytes(StandardCharsets.ISO_8859_1)));
        byte[] webm = new byte[40];
        System.arraycopy(bytes(0x1A, 0x45, 0xDF, 0xA3), 0, webm, 0, 4);
        System.arraycopy("webm".getBytes(StandardCharsets.ISO_8859_1), 0, webm, 20, 4);
        assertEquals(Optional.of("webm"), detect(webm));
        assertEquals(Optional.of("png"), detect(bytes(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)));
        assertEquals(Optional.of("jpg"), detect(bytes(0xFF, 0xD8, 0xFF, 0xE0)));
        assertEquals(Optional.of("wav"), detect("RIFF\0\0\0\0WAVEfmt ".getBytes(StandardCharsets.ISO_8859_1)));
        assertEquals(Optional.of("mp3"), detect("ID3\u0004".getBytes(StandardCharsets.ISO_8859_1)));
    }

    @Test
    void renamedProgramIsNotVideo() {
        assertFalse(detect("MZ\u0090\0\u0003\0\0\0".getBytes(StandardCharsets.ISO_8859_1)).isPresent(), ".exe с именем .mp4");
        byte[] mkv = new byte[40];
        System.arraycopy(bytes(0x1A, 0x45, 0xDF, 0xA3), 0, mkv, 0, 4);
        System.arraycopy("matroska".getBytes(StandardCharsets.ISO_8859_1), 0, mkv, 20, 8);
        assertFalse(detect(mkv).isPresent(), "MKV — не WebM");
        assertFalse(detect(new byte[0]).isPresent());
    }

    @Test
    void extensionsAndTypes() {
        assertEquals("jpg", FileSignature.extension("Кадр.JPEG"));
        assertEquals("mp4", FileSignature.extension("a.b.mp4"));
        assertEquals("", FileSignature.extension("без_точки"));
        assertEquals("", FileSignature.extension(null));
        assertEquals("video/webm", FileSignature.contentType("webm"));
        assertEquals("application/octet-stream", FileSignature.contentType("exe"));
    }

    // ===== Ru =====

    @Test
    void plural() {
        assertEquals("1 реплика", Ru.plural(1, "реплика", "реплики", "реплик"));
        assertEquals("3 реплики", Ru.plural(3, "реплика", "реплики", "реплик"));
        assertEquals("5 реплик", Ru.plural(5, "реплика", "реплики", "реплик"));
        assertEquals("11 реплик", Ru.plural(11, "реплика", "реплики", "реплик"));
        assertEquals("14 реплик", Ru.plural(14, "реплика", "реплики", "реплик"));
        assertEquals("21 реплика", Ru.plural(21, "реплика", "реплики", "реплик"));
        assertEquals("112 реплик", Ru.plural(112, "реплика", "реплики", "реплик"));
        assertEquals("0 реплик", Ru.plural(0, "реплика", "реплики", "реплик"));
    }
}
