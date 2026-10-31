package com.voicelab.util;

import com.voicelab.models.PackLine;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Субтитры пака в формате SubRip (.srt): номер, «00:00:01,500 --> 00:00:03,200», строка «Персонаж: текст».
 * Время — от начала фрагмента пака, как и у реплик; так субтитры совпадают со скачанной озвучкой.
 */
public final class SubtitleUtil {

    private SubtitleUtil() {
    }

    /**
     * Текст файла .srt. Реплики без текста пропускаются, остальные идут по времени начала.
     * Переводы строк внутри реплики заменяются пробелом: пустая строка в SRT означает конец субтитра.
     * @param lines реплики пака (имя персонажа — PackLine.getCharacter())
     * @return содержимое файла; пустая строка — нет ни одной реплики с текстом
     */
    public static String srt(List<PackLine> lines) {
        List<PackLine> sorted = lines.stream()
                .filter(l -> l.getText() != null && !l.getText().trim().isEmpty())
                .sorted(Comparator.comparingDouble(PackLine::getStartTime))
                .collect(Collectors.toList());
        StringBuilder out = new StringBuilder();
        int n = 0;
        for (PackLine l : sorted) {
            String text = l.getText().trim().replaceAll("\\s*[\\r\\n]+\\s*", " ");
            String who = l.getCharacter() == null || l.getCharacter().trim().isEmpty() ? "" : l.getCharacter().trim() + ": ";
            out.append(++n).append("\r\n")
                    .append(time(l.getStartTime())).append(" --> ").append(time(l.getEndTime())).append("\r\n")
                    .append(who).append(text).append("\r\n\r\n");
        }
        return out.toString();
    }

    /** Секунды → «чч:мм:сс,ммм». */
    public static String time(double sec) {
        long ms = Math.max(0, Math.round(sec * 1000));
        return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000);
    }

    /**
     * Имя файла для скачивания: название пака без символов, запрещённых в именах файлов Windows.
     * @param title название пака
     * @return например «Пингвины — погоня.srt»
     */
    public static String fileName(String title) {
        String name = title == null ? "" : title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        if (name.length() > 80) name = name.substring(0, 80).trim();
        return (name.isEmpty() ? "subtitles" : name) + ".srt";
    }
}
