package com.voicelab.service;

import com.voicelab.util.JsonUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Распознавание речи для разметки реплик (после плана, 31.10.2026): программа whisper.cpp на сервере.
 * Браузер присылает звук сцены — WAV моно 16 кГц, PCM 16 бит (VLWave.wav16k); сервис запускает whisper-cli
 * и возвращает фразы с началом и концом. Платных сервисов и интернета не нужно.
 * Пути — в conf/voicelab.properties сервера Tomcat: {@code whisper.cli} (программа whisper-cli.exe)
 * и {@code whisper.model} (модель ggml, например ggml-small.bin); без них распознавание выключено.
 * Распознавание занимает процессор целиком, поэтому одновременно идёт только одно.
 */
public final class SpeechService {

    private static final Logger LOG = Logger.getLogger(SpeechService.class.getName());

    /** Языки, которые можно выбрать в редакторе; auto — определить по звуку. */
    public static final Set<String> LANGUAGES = Set.of("ru", "en", "auto");
    /** Сцена — до 2 минут: 120 с × 16000 × 2 байта и запас. */
    public static final int MAX_WAV_BYTES = 4 * 1024 * 1024;
    private static final int RATE = 16000;
    private static final long TIMEOUT_SEC = 180;
    private static final Semaphore ONE_AT_A_TIME = new Semaphore(1);

    private SpeechService() {
    }

    /** Распознанная фраза: секунды от начала сцены и текст. */
    public static final class Segment {
        /** Начало фразы, сек. */
        public final double start;
        /** Конец фразы, сек. */
        public final double end;
        /** Текст фразы. */
        public final String text;

        Segment(double start, double end, String text) {
            this.start = start;
            this.end = end;
            this.text = text;
        }
    }

    /** Распознавание настроено: программа и модель на месте. */
    public static boolean isConfigured() {
        Path cli = path("whisper.cli"), model = path("whisper.model");
        return cli != null && model != null && Files.isRegularFile(cli) && Files.isRegularFile(model);
    }

    /**
     * Проверяет, что это WAV, который понимает whisper.cpp: PCM 16 бит, моно, 16 кГц, не длиннее 2 минут.
     * @param wav содержимое файла
     * @return текст ошибки для человека или null, если файл подходит
     */
    public static String checkWav(byte[] wav) {
        if (wav == null || wav.length < 44 + RATE * 2 / 2) return "Нет звука или он короче полсекунды";
        if (wav.length > MAX_WAV_BYTES) return "Звук длиннее 2 минут";
        String riff = new String(wav, 0, 4, StandardCharsets.US_ASCII), wave = new String(wav, 8, 4, StandardCharsets.US_ASCII);
        if (!"RIFF".equals(riff) || !"WAVE".equals(wave)) return "Это не файл WAV";
        int format = u16(wav, 20), channels = u16(wav, 22), bits = u16(wav, 34);
        long rate = u32(wav, 24);
        if (format != 1 || channels != 1 || bits != 16 || rate != RATE) return "Нужен WAV: PCM 16 бит, моно, 16 кГц";
        return null;
    }

    /**
     * Распознаёт речь. Ошибки программы — исключение с понятным текстом.
     * @param wav WAV моно 16 кГц (проверен {@link #checkWav})
     * @param language ru, en или auto
     * @return фразы по порядку
     * @throws IOException не настроено, уже идёт другое распознавание, программа упала или не уложилась в 3 минуты
     */
    public static List<Segment> transcribe(byte[] wav, String language) throws IOException {
        if (!isConfigured()) throw new IOException("Распознавание речи не настроено на этом сервере");
        if (!LANGUAGES.contains(language)) throw new IOException("Неизвестный язык");
        if (!ONE_AT_A_TIME.tryAcquire()) throw new IOException("Сервер уже распознаёт речь для другого пака — попробуйте через минуту");
        Path dir = Files.createTempDirectory("voicelab-speech-");
        try {
            Path in = dir.resolve("scene.wav"), out = dir.resolve("scene");
            Files.write(in, wav);
            int threads = Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors()));
            ProcessBuilder pb = new ProcessBuilder(Arrays.asList(path("whisper.cli").toString(),
                    "-m", path("whisper.model").toString(), "-f", in.toString(), "-l", language,
                    "-t", String.valueOf(threads), "-oj", "-of", out.toString(), "-np"))
                    .redirectErrorStream(true).redirectOutput(dir.resolve("log.txt").toFile());
            Process p = pb.start();
            boolean done;
            try {
                done = p.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                done = false;
            }
            if (!done) {
                p.destroyForcibly();
                throw new IOException("Распознавание не уложилось в 3 минуты");
            }
            Path json = dir.resolve("scene.json");
            if (p.exitValue() != 0 || !Files.exists(json)) {
                LOG.log(Level.WARNING, "whisper-cli завершился с кодом {0}", p.exitValue());
                throw new IOException("Программа распознавания завершилась с ошибкой");
            }
            return parse(new String(Files.readAllBytes(json), StandardCharsets.UTF_8));
        } finally {
            ONE_AT_A_TIME.release();
            try (java.util.stream.Stream<Path> files = Files.list(dir)) {
                files.forEach(f -> f.toFile().delete());
            }
            Files.deleteIfExists(dir);
        }
    }

    // ======================== Вспомогательные методы ========================

    /**
     * Разбирает ответ whisper-cli -oj: {"transcription":[{"offsets":{"from":мс,"to":мс},"text":"…"}]}.
     * Пометки вместо речи — «[Музыка]», «(смех)», «♪» — пропускаются.
     * @param json содержимое файла JSON
     * @return фразы с временем в секундах
     */
    public static List<Segment> parse(String json) {
        List<Segment> segments = new ArrayList<>();
        Object root = JsonUtil.parse(json);
        Object list = root instanceof Map ? ((Map<?, ?>) root).get("transcription") : null;
        if (!(list instanceof List)) return segments;
        for (Object item : (List<?>) list) {
            if (!(item instanceof Map)) continue;
            Object offsets = ((Map<?, ?>) item).get("offsets");
            Object text = ((Map<?, ?>) item).get("text");
            if (!(offsets instanceof Map) || !(text instanceof String)) continue;
            Object from = ((Map<?, ?>) offsets).get("from"), to = ((Map<?, ?>) offsets).get("to");
            String t = ((String) text).trim();
            // whisper помечает музыку и шум словами в скобках — это не реплики
            if (!(from instanceof Double) || !(to instanceof Double) || t.isEmpty() || t.matches("^[\\[(*♪].*[\\])*♪]$")) continue;
            segments.add(new Segment((Double) from / 1000.0, (Double) to / 1000.0, t.length() > 500 ? t.substring(0, 500) : t));
        }
        return segments;
    }

    private static Path path(String name) {
        String value = ExternalApi.config(name);
        if (value == null) {
            value = "whisper.cli".equals(name) ? "C:\\dev\\whisper\\bin\\Release\\whisper-cli.exe" : "C:\\dev\\whisper\\ggml-small.bin";
        }
        return Paths.get(value);
    }

    private static int u16(byte[] b, int at) {
        return (b[at] & 0xff) | (b[at + 1] & 0xff) << 8;
    }

    private static long u32(byte[] b, int at) {
        return u16(b, at) | (long) u16(b, at + 2) << 16;
    }
}
