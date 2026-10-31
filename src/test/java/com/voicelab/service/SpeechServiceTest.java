package com.voicelab.service;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Проверка звука, разбор ответа whisper-cli и нарезка текста на реплики — без запуска whisper. */
class SpeechServiceTest {

    /** Заголовок WAV PCM 16 бит и тишина. */
    private static byte[] wav(int rate, int channels, int samples) {
        int data = samples * channels * 2;
        ByteBuffer b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + data).put("WAVE".getBytes(StandardCharsets.US_ASCII))
                .put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) channels)
                .putInt(rate).putInt(rate * channels * 2).putShort((short) (channels * 2)).putShort((short) 16)
                .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(data);
        return b.array();
    }

    private static String json(String... items) {
        return "{\"transcription\":[" + String.join(",", items) + "]}";
    }

    private static String seg(int from, int to, String text) {
        return "{\"offsets\":{\"from\":" + from + ",\"to\":" + to + "},\"text\":\"" + text + "\"}";
    }

    // ===== checkWav =====

    @Test
    void acceptsMono16k() {
        assertNull(SpeechService.checkWav(wav(16000, 1, 16000)));
    }

    @Test
    void rejectsWrongFormat() {
        assertNotNull(SpeechService.checkWav(wav(16000, 2, 16000)), "стерео");
        assertNotNull(SpeechService.checkWav(wav(44100, 1, 44100)), "44,1 кГц");
        assertNotNull(SpeechService.checkWav(wav(16000, 1, 4000)), "короче полсекунды");
        assertNotNull(SpeechService.checkWav(wav(16000, 1, 16000 * 140)), "длиннее 2 минут");
        byte[] program = new byte[20000];
        program[0] = 'M';
        program[1] = 'Z';
        assertEquals("Это не файл WAV", SpeechService.checkWav(program));
    }

    // ===== parse =====

    @Test
    void parseSkipsNoiseTags() {
        List<SpeechService.Segment> s = SpeechService.parse(json(
                seg(0, 1200, " [Музыка]"), seg(1500, 3480, " Что привело тебя в земли стражей?"),
                seg(4000, 5000, " (смех)"), seg(5200, 6900, " Я ищу дракона."), seg(7000, 7500, " ♪")));
        assertEquals(2, s.size());
        assertEquals(1.5, s.get(0).start);
        assertEquals(3.48, s.get(0).end);
        assertEquals("Что привело тебя в земли стражей?", s.get(0).text);
        assertEquals("Я ищу дракона.", s.get(1).text);
    }

    @Test
    void parseToleratesOddAnswers() {
        assertTrue(SpeechService.parse("{}").isEmpty());
        assertTrue(SpeechService.parse("{\"transcription\":[1,{\"text\":\"без времени\"}]}").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> SpeechService.parse("не JSON"));
    }

    // ===== toLines =====

    @Test
    void linesFollowSentencesNotWhisperWindows() {
        List<SpeechService.Segment> lines = SpeechService.toLines(SpeechService.parse(json(
                seg(0, 6900, " и Калиныч. Кому случалось из Болховского уезда перебираться в Жиздринский, того, вероятно,"),
                seg(7000, 11500, " поражала резкая разница между породой людей в Орловской губернии и Калужской породой."),
                seg(18000, 23300, " избенках, ходит на барщину, торговлей не занимается, ест плохо, носит лапти. Калужский"),
                seg(23300, 24800, " оброчный мужик. И. С. Тургенев."))));
        assertEquals("и Калиныч.", lines.get(0).text);
        assertTrue(lines.get(0).end < 1.5, "время первого куска — пропорционально его месту во фразе");
        assertTrue(lines.get(1).text.startsWith("Кому случалось"), "предложение начинается с новой реплики");
        assertEquals("Калужский оброчный мужик.", lines.stream().filter(l -> l.text.startsWith("Калужский")).findFirst()
                .orElseThrow().text, "начало предложения из хвоста фразы whisper склеено с продолжением");
        assertEquals("и Калиныч. Кому случалось из Болховского уезда перебираться в Жиздринский, того, вероятно, поражала",
                String.join(" ", lines.stream().map(l -> l.text).toList()).substring(0, 99), "текст не теряется");
        assertTrue(lines.stream().anyMatch(l -> l.text.equals("Калужский оброчный мужик.") && l.start > 22.5));
        assertEquals("И. С. Тургенев.", lines.get(lines.size() - 1).text, "инициалы не режутся");
        assertTrue(lines.stream().allMatch(l -> l.text.length() <= 110));
    }

    @Test
    void longSentenceSplitAtComma() {
        String half = "очень длинная часть предложения без точки посередине и ещё немного слов";
        List<SpeechService.Segment> lines = SpeechService.toLines(SpeechService.parse(json(
                seg(0, 10000, " " + half + ", " + half + "."))));
        assertEquals(2, lines.size());
        assertEquals(half + ",", lines.get(0).text);
        assertEquals(half + ".", lines.get(1).text);
        assertEquals(lines.get(0).end, lines.get(1).start, 0.15);
    }

    @Test
    void noSegmentsNoLines() {
        assertTrue(SpeechService.toLines(List.of()).isEmpty());
    }
}
