package com.voicelab.models;

import com.voicelab.util.JsonUtil;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Разметка пака из автосохранения редактора и проверка перед публикацией. */
class PackMarkupTest {

    private static final String BLUE = "\"#5b9dff\"";
    private static final String TEAL = "\"#4dd4e8\"";

    private static PackMarkup markup(String characters, String lines) {
        return PackMarkup.fromJson(JsonUtil.parse("{\"characters\":[" + characters + "],\"lines\":[" + lines + "]}"), 20);
    }

    private static String chr(String name, String color) {
        return "{\"name\":\"" + name + "\",\"color\":" + color + "}";
    }

    private static String line(int who, double start, double end, String text) {
        return "{\"character\":" + who + ",\"start\":" + start + ",\"end\":" + end + ",\"text\":\"" + text + "\"}";
    }

    private static void rejected(String characters, String lines, String message) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> markup(characters, lines));
        assertTrue(e.getMessage().contains(message), e.getMessage());
    }

    @Test
    void validMarkupSortedByTime() {
        PackMarkup m = markup(chr("Шкипер", BLUE) + "," + chr("Рико", TEAL),
                line(1, 5.04, 7, "Второй") + "," + line(0, 1, 3.26, "Первый"));
        assertEquals(2, m.getCharacters().size());
        List<PackLine> l = m.getLines();
        assertEquals("Первый", l.get(0).getText());
        assertEquals(3.3, l.get(0).getEndTime(), 1e-9, "время округляется до десятых");
        assertEquals(5.0, l.get(1).getStartTime(), 1e-9);
        assertTrue(m.problemsForPublish().isEmpty());
    }

    @Test
    void wrongDataRejected() {
        rejected(chr("Шкипер", "\"#123456\""), "", "не из палитры");
        rejected(chr("Шкипер", BLUE) + "," + chr("шкипер", TEAL), "", "Два персонажа");
        rejected(chr("Шкипер", BLUE) + "," + chr("Рико", BLUE), "", "один цвет");
        rejected(chr("Шкипер", BLUE), line(1, 0, 2, "чей?"), "не выбран персонаж");
        rejected(chr("Шкипер", BLUE), line(0, 18, 25, "за концом"), "выходит за границы");
        rejected(chr("Шкипер", BLUE), line(0, 2, 2.1, "коротко"), "короче");
        assertThrows(IllegalArgumentException.class, () -> PackMarkup.fromJson(JsonUtil.parse("[]"), 20));
    }

    @Test
    void draftMayBeUnfinishedButNotPublished() {
        PackMarkup m = markup(chr("Шкипер", BLUE) + "," + chr("Рико", TEAL),
                line(0, 1, 4, "") + "," + line(0, 3, 6, "Перекрывает первую"));
        List<String> problems = m.problemsForPublish();
        assertTrue(problems.contains("У реплики 1 нет текста"), problems.toString());
        assertTrue(problems.contains("Реплики 1 и 2 одного персонажа пересекаются"), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("«Рико» нет реплик")), problems.toString());
    }

    @Test
    void emptyPackNotPublished() {
        List<String> problems = markup("", "").problemsForPublish();
        assertEquals(List.of("Добавьте хотя бы одного персонажа", "Разметьте хотя бы одну реплику"), problems);
    }
}
