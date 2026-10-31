package com.voicelab.util;

import com.voicelab.models.PackLine;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Субтитры пака в формате SubRip. */
class SubtitleUtilTest {

    private static PackLine line(String who, double start, double end, String text) {
        PackLine l = new PackLine(1, start, end, text);
        l.setCharacter(who);
        return l;
    }

    @Test
    void timeFormat() {
        assertEquals("00:00:00,000", SubtitleUtil.time(0));
        assertEquals("00:00:01,500", SubtitleUtil.time(1.5));
        assertEquals("00:01:05,250", SubtitleUtil.time(65.25));
        assertEquals("01:00:00,000", SubtitleUtil.time(3600));
        assertEquals("00:00:00,000", SubtitleUtil.time(-2), "отрицательное время — ноль");
    }

    @Test
    void srtSortedNumberedWithNames() {
        String srt = SubtitleUtil.srt(List.of(
                line("Рико", 5, 7.2, "Кабум!"),
                line("Шкипер", 1, 3.5, "Улыбаемся и машем.")));
        assertEquals("1\r\n00:00:01,000 --> 00:00:03,500\r\nШкипер: Улыбаемся и машем.\r\n\r\n"
                + "2\r\n00:00:05,000 --> 00:00:07,200\r\nРико: Кабум!\r\n\r\n", srt);
    }

    @Test
    void emptyLinesSkippedAndBreaksFlattened() {
        String srt = SubtitleUtil.srt(List.of(
                line("Шкипер", 1, 2, "   "),
                line("Ковальски", 3, 4, "Вариантов\n\nнет"),
                line(null, 5, 6, "Без имени")));
        assertTrue(srt.startsWith("1\r\n00:00:03,000"), "пустая реплика пропущена, нумерация с 1");
        assertTrue(srt.contains("Ковальски: Вариантов нет\r\n"), "пустая строка внутри реплики оборвала бы субтитр");
        assertTrue(srt.contains("\r\nБез имени\r\n"));
        assertEquals("", SubtitleUtil.srt(List.of()));
    }

    @Test
    void fileNames() {
        assertEquals("Пингвины — погоня.srt", SubtitleUtil.fileName("Пингвины — погоня"));
        assertEquals("a b c.srt", SubtitleUtil.fileName("a/b:c"));
        assertEquals("subtitles.srt", SubtitleUtil.fileName(" ?* "));
        assertEquals("subtitles.srt", SubtitleUtil.fileName(null));
        assertEquals(84, SubtitleUtil.fileName("х".repeat(200)).length());
    }
}
