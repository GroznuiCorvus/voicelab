package com.voicelab.util;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

/**
 * Определение типа файла по первым байтам (сигнатуре), а не по имени (день 11).
 * Имя и MIME-тип присылает браузер, их легко подделать: программа .exe, переименованная в .mp4,
 * начинается с «MZ» и здесь не определится как видео.
 */
public final class FileSignature {

    /** Сколько первых байтов файла нужно для проверки. */
    public static final int HEAD_BYTES = 4096;

    private FileSignature() {
    }

    /** Расширение по содержимому: mp4, webm, png, jpg, mp3, wav; пусто — тип не распознан. */
    public static Optional<String> detect(byte[] head, int length) {
        if (length >= 12 && ascii(head, 4, 4).equals("ftyp")) {
            return Optional.of("mp4");                     // ISO BMFF: размер блока, затем «ftyp»
        }
        if (length >= 4 && u(head[0]) == 0x1A && u(head[1]) == 0x45 && u(head[2]) == 0xDF && u(head[3]) == 0xA3) {
            // EBML-заголовок есть и у WebM, и у MKV — WebM отличаем по типу документа «webm»
            return ascii(head, 0, length).contains("webm") ? Optional.of("webm") : Optional.empty();
        }
        if (length >= 8 && u(head[0]) == 0x89 && ascii(head, 1, 3).equals("PNG")) {
            return Optional.of("png");
        }
        if (length >= 3 && u(head[0]) == 0xFF && u(head[1]) == 0xD8 && u(head[2]) == 0xFF) {
            return Optional.of("jpg");
        }
        if (length >= 12 && ascii(head, 0, 4).equals("RIFF") && ascii(head, 8, 4).equals("WAVE")) {
            return Optional.of("wav");
        }
        if (length >= 3 && (ascii(head, 0, 3).equals("ID3") || (u(head[0]) == 0xFF && (u(head[1]) & 0xE0) == 0xE0))) {
            return Optional.of("mp3");                     // тег ID3 или сразу кадр MPEG
        }
        return Optional.empty();
    }

    /** Расширение имени файла в нижнем регистре (jpeg считается jpg). */
    public static String extension(String fileName) {
        if (fileName == null) return "";
        int dot = fileName.lastIndexOf('.');
        String ext = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        return "jpeg".equals(ext) ? "jpg" : ext;
    }

    /** MIME-тип для ответа сервера по расширению. */
    public static String contentType(String ext) {
        switch (ext) {
            case "mp4": return "video/mp4";
            case "webm": return "video/webm";
            case "png": return "image/png";
            case "jpg": return "image/jpeg";
            case "mp3": return "audio/mpeg";
            case "wav": return "audio/wav";
            default: return "application/octet-stream";
        }
    }

    private static int u(byte b) {
        return b & 0xFF;
    }

    private static String ascii(byte[] data, int from, int count) {
        int n = Math.max(0, Math.min(count, data.length - from));
        return new String(data, from, n, StandardCharsets.ISO_8859_1);
    }
}
