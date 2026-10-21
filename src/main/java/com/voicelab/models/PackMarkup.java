package com.voicelab.models;

import com.voicelab.util.ProfileOptions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Разметка пака — персонажи и реплики (день 12), как её присылает редактор:
 * {"characters":[{"name":"Синтел","color":"#ff6fb1"}], "lines":[{"character":0,"start":1.2,"end":3.5,"text":"..."}]}.
 * У реплики character — номер персонажа в списке (с 0), тайм-коды — секунды от начала фрагмента.
 * fromJson проверяет то, без чего разметку нельзя даже сохранить; problemsForPublish — что мешает публикации.
 */
public class PackMarkup {

    public static final int MAX_CHARACTERS = 8;   // столько цветов в палитре — у каждого персонажа свой
    public static final int MAX_LINES = 200;
    public static final int NAME_MAX = 50;
    public static final int TEXT_MAX = 500;
    /** Самая короткая реплика, сек — короче уже не успеть произнести. */
    public static final double MIN_LINE_SEC = 0.3;

    private final List<PackCharacter> characters;
    private final List<PackLine> lines;

    public PackMarkup(List<PackCharacter> characters, List<PackLine> lines) {
        this.characters = characters;
        this.lines = lines;
    }

    public List<PackCharacter> getCharacters() { return characters; }
    public List<PackLine> getLines() { return lines; }

    // ======================== Разбор и проверка для сохранения ========================

    /**
     * Разметка из разобранного JSON (JsonUtil.parse). Черновик может быть недоделанным — пустой текст допустим,
     * но неверные данные (чужой цвет, тайм-код за концом фрагмента, неизвестный персонаж) не сохраняются.
     * @param clipLength длина фрагмента пака, сек
     * @throws IllegalArgumentException что именно не так — текст для игрока
     */
    @SuppressWarnings("unchecked")
    public static PackMarkup fromJson(Object json, double clipLength) {
        if (!(json instanceof Map)) throw new IllegalArgumentException("Нет разметки");
        Map<String, Object> root = (Map<String, Object>) json;
        List<Object> chars = list(root.get("characters"), "персонажей");
        List<Object> items = list(root.get("lines"), "реплик");
        if (chars.size() > MAX_CHARACTERS) throw new IllegalArgumentException("Персонажей — не больше " + MAX_CHARACTERS);
        if (items.size() > MAX_LINES) throw new IllegalArgumentException("Реплик — не больше " + MAX_LINES);

        List<PackCharacter> characters = new ArrayList<>();
        Set<String> names = new HashSet<>();
        Set<String> colors = new HashSet<>();
        for (Object o : chars) {
            Map<String, Object> c = map(o);
            String name = text(c.get("name")).trim();
            String color = text(c.get("color")).toLowerCase(Locale.ROOT);
            if (name.isEmpty() || name.length() > NAME_MAX) {
                throw new IllegalArgumentException("Имя персонажа — от 1 до " + NAME_MAX + " символов");
            }
            if (!names.add(name.toLowerCase(Locale.ROOT))) throw new IllegalArgumentException("Два персонажа с именем «" + name + "»");
            if (!ProfileOptions.isColor(color)) throw new IllegalArgumentException("Цвет персонажа «" + name + "» не из палитры");
            if (!colors.add(color)) throw new IllegalArgumentException("У двух персонажей один цвет — реплики будет не различить");
            characters.add(new PackCharacter(name, color));
        }

        List<PackLine> lines = new ArrayList<>();
        int n = 0;
        for (Object o : items) {
            n++;
            Map<String, Object> l = map(o);
            int who = (int) number(l.get("character"), "персонаж реплики " + n);
            double start = tenth(number(l.get("start"), "начало реплики " + n));
            double end = tenth(number(l.get("end"), "конец реплики " + n));
            String text = text(l.get("text")).trim();
            if (who < 0 || who >= characters.size()) throw new IllegalArgumentException("У реплики " + n + " не выбран персонаж");
            if (start < 0 || end > clipLength + 0.05) {
                throw new IllegalArgumentException("Реплика " + n + " выходит за границы фрагмента (0–" + clipLength + " с)");
            }
            if (end - start < MIN_LINE_SEC - 1e-9) {
                throw new IllegalArgumentException("Реплика " + n + " короче " + MIN_LINE_SEC + " с");
            }
            if (text.length() > TEXT_MAX) throw new IllegalArgumentException("Текст реплики " + n + " — не больше " + TEXT_MAX + " символов");
            lines.add(new PackLine(who, start, Math.min(end, tenth(clipLength)), text));
        }
        lines.sort(Comparator.comparingDouble(PackLine::getStartTime).thenComparingDouble(PackLine::getEndTime));
        return new PackMarkup(characters, lines);
    }

    /** Разметка, сохранённая в базе: characterId реплик заменяются номерами персонажей в списке. */
    public static PackMarkup fromPack(Pack pack) {
        Map<Integer, Integer> index = new HashMap<>();
        for (int i = 0; i < pack.getCharacters().size(); i++) index.put(pack.getCharacters().get(i).getId(), i);
        List<PackLine> lines = new ArrayList<>();
        for (PackLine l : pack.getLines()) {
            lines.add(new PackLine(index.getOrDefault(l.getCharacterId(), -1), l.getStartTime(), l.getEndTime(), l.getText()));
        }
        return new PackMarkup(pack.getCharacters(), lines);
    }

    // ======================== Проверка перед публикацией ========================

    /** Что нужно исправить, чтобы пак можно было опубликовать; пустой список — всё в порядке. */
    public List<String> problemsForPublish() {
        List<String> problems = new ArrayList<>();
        if (characters.isEmpty()) problems.add("Добавьте хотя бы одного персонажа");
        if (lines.isEmpty()) problems.add("Разметьте хотя бы одну реплику");
        for (int i = 0; i < lines.size(); i++) {
            PackLine l = lines.get(i);
            if (l.getText() == null || l.getText().trim().isEmpty()) problems.add("У реплики " + (i + 1) + " нет текста");
            if (l.getCharacterId() < 0 || l.getCharacterId() >= characters.size()) problems.add("У реплики " + (i + 1) + " нет персонажа");
        }
        // Реплики одного персонажа не пересекаются: один игрок не может говорить две реплики сразу
        for (int i = 0; i < lines.size(); i++) {
            for (int j = i + 1; j < lines.size(); j++) {
                PackLine a = lines.get(i), b = lines.get(j);
                if (a.getCharacterId() == b.getCharacterId() && b.getStartTime() < a.getEndTime() - 1e-9) {
                    problems.add("Реплики " + (i + 1) + " и " + (j + 1) + " одного персонажа пересекаются");
                }
            }
        }
        for (int c = 0; c < characters.size(); c++) {
            final int who = c;
            if (lines.stream().noneMatch(l -> l.getCharacterId() == who)) {
                problems.add("У персонажа «" + characters.get(c).getName() + "» нет реплик — удалите его или назначьте ему реплику");
            }
        }
        return problems;
    }

    // ======================== Вспомогательные методы ========================

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object o, String what) {
        if (o == null) return new ArrayList<>();
        if (!(o instanceof List)) throw new IllegalArgumentException("Неверный список " + what);
        return (List<Object>) o;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        if (!(o instanceof Map)) throw new IllegalArgumentException("Неверная запись в разметке");
        return (Map<String, Object>) o;
    }

    private static String text(Object o) {
        return o instanceof String ? (String) o : "";
    }

    private static double number(Object o, String what) {
        if (!(o instanceof Double)) throw new IllegalArgumentException("Не указано: " + what);
        return (Double) o;
    }

    /** Тайм-коды хранятся с точностью до 0,1 с. */
    private static double tenth(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
