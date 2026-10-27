package com.voicelab.demo;

import com.voicelab.models.Pack;
import com.voicelab.models.PackLine;

import java.util.Arrays;
import java.util.List;

/**
 * Сцена-пример для страниц входа и регистрации (не хранится в базе и не входит в каталог):
 * «Пингвины Мадагаскара», © DreamWorks Animation. Клип — официальный «First Four and a Half Minutes»
 * с YouTube-канала Universal Kids, кадр грузится с YouTube. Реплики — свои, короткие,
 * написанные для примера разметки (не цитаты из фильма или дубляжа).
 * До 10-го дня здесь был весь демонстрационный каталог DemoPacks — теперь паки берутся из базы (PackDAO).
 */
public final class Showcase {

    private static final String BLUE = "#5b9dff", TEAL = "#4dd4e8";

    private static final Pack SCENE = build();

    private Showcase() {
    }

    /** Сцена-пример («Пингвины Мадагаскара») с придуманными никами для страниц входа и регистрации. */
    public static Pack scene() {
        return SCENE;
    }

    private static Pack build() {
        Pack pack = new Pack(0, "Детство в Антарктиде", "Пингвины Мадагаскара", "AWxy9C5svFU", 0, 60);
        pack.setPosterUrl("https://i.ytimg.com/vi/AWxy9C5svFU/maxres1.jpg"); // кадр без логотипов канала
        List<PackLine> lines = Arrays.asList(
                line("Шкипер", BLUE, 1.5, 4.4, "Все идут за всеми. А мы — за приключениями."),
                line("Ковальски", TEAL, 5.2, 8.6, "По моим расчётам, это очень плохая идея."),
                line("Шкипер", BLUE, 9.4, 11.2, "Отлично. Значит, сработает."),
                line("Ковальски", TEAL, 12.0, 15.4, "Шкипер, там яйцо! Оно катится к краю!"));
        pack.setLines(lines);
        pack.setLineCount(lines.size());
        pack.setCharacterCount(2);
        return pack;
    }

    private static PackLine line(String who, String color, double start, double end, String text) {
        PackLine line = new PackLine(0, start, end, text);
        line.setCharacter(who);
        line.setColor(color);
        return line;
    }
}
