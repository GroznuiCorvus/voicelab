package com.voicelab.demo;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.voicelab.util.Ru;

/**
 * Демонстрационный каталог паков (день 9). Таблиц для паков ещё нет — они появятся на 10-й день
 * (packs, pack_characters, pack_lines), и тогда этот класс заменит PackDAO.
 * Клипы — открытые фильмы Blender Studio (лицензия CC BY); реплики — пример разметки для проверки интерфейса.
 */
public final class DemoPacks {

    /** Сегодняшняя дата каталога: «новыми» считаются паки моложе 7 дней. */
    public static LocalDate today() {
        return LocalDate.now();
    }

    // ======================== Модель ========================

    /** Персонаж пака: имя и цвет, которым подсвечиваются его реплики. */
    public static final class Character {
        private final String name;
        private final String color;
        private final int lines;

        Character(String name, String color, int lines) {
            this.name = name;
            this.color = color;
            this.lines = lines;
        }

        public String getName() { return name; }
        public String getColor() { return color; }
        public int getLines() { return lines; }
        public String getLinesText() { return Ru.plural(lines, "реплика", "реплики", "реплик"); }
    }

    /** Реплика: персонаж, начало и конец в секундах от начала клипа, текст. */
    public static final class Line {
        private final String character;
        private final String color;
        private final double start;
        private final double end;
        private final String text;

        Line(String character, String color, double start, double end, String text) {
            this.character = character;
            this.color = color;
            this.start = start;
            this.end = end;
            this.text = text;
        }

        public String getCharacter() { return character; }
        public String getColor() { return color; }
        public double getStart() { return start; }
        public double getEnd() { return end; }
        public String getText() { return text; }
        /** Тайм-код «м:сс.д» для таблицы реплик. */
        public String getStartText() { return timecode(start); }
        public String getEndText() { return timecode(end); }
    }

    /** Пак: сцена из видео с размеченными репликами. */
    public static final class Pack {
        private final int id;
        private final String title;
        private final String film;
        private final String youtubeId;
        private final int startSec;
        private final int endSec;
        private final String author;
        private final int likes;
        private final LocalDate created;
        private final List<Character> characters;
        private final List<Line> lines;
        private String poster;

        Pack(int id, String title, String film, String youtubeId, int startSec, int endSec,
             String author, int likes, LocalDate created, List<Line> lines) {
            this.id = id;
            this.title = title;
            this.film = film;
            this.youtubeId = youtubeId;
            this.startSec = startSec;
            this.endSec = endSec;
            this.author = author;
            this.likes = likes;
            this.created = created;
            this.lines = Collections.unmodifiableList(lines);
            // Персонажи — в порядке первого появления, с числом их реплик
            List<Character> list = new ArrayList<>();
            for (Line l : lines) {
                if (list.stream().noneMatch(c -> c.name.equals(l.character))) {
                    long count = lines.stream().filter(x -> x.character.equals(l.character)).count();
                    list.add(new Character(l.character, l.color, (int) count));
                }
            }
            this.characters = Collections.unmodifiableList(list);
        }

        public int getId() { return id; }
        public String getTitle() { return title; }
        public String getFilm() { return film; }
        public String getYoutubeId() { return youtubeId; }
        public int getStartSec() { return startSec; }
        public int getEndSec() { return endSec; }
        public String getAuthor() { return author; }
        public int getLikes() { return likes; }
        public LocalDate getCreated() { return created; }
        public List<Character> getCharacters() { return characters; }
        public List<Line> getLines() { return lines; }

        public int getDurationSec() { return endSec - startSec; }
        public String getDurationText() { return String.format("%d:%02d", getDurationSec() / 60, getDurationSec() % 60); }
        public int getCharacterCount() { return characters.size(); }
        public int getLineCount() { return lines.size(); }
        public String getLinesText() { return Ru.plural(lines.size(), "реплика", "реплики", "реплик"); }
        public String getCharactersText() { return Ru.plural(characters.size(), "персонаж", "персонажа", "персонажей"); }
        /** Начало сцены на YouTube для ссылки без JavaScript. */
        public String getWatchUrl() { return "https://www.youtube.com/watch?v=" + youtubeId + "&t=" + startSec + "s"; }
        /** Крупное превью для плеера на странице пака; у сцены-примера — отдельно выбранный кадр. */
        public String getPosterUrl() { return poster != null ? poster : "https://i.ytimg.com/vi/" + youtubeId + "/hqdefault.jpg"; }

        /** Задать кадр-превью (например, автоматический кадр YouTube maxres1.jpg без логотипов канала). */
        Pack withPoster(String url) { this.poster = url; return this; }
        public String getThumbnailUrl() { return "https://i.ytimg.com/vi/" + youtubeId + "/mqdefault.jpg"; }
        /** Плеер YouTube без cookie, только фрагмент сцены. */
        public String getEmbedUrl() {
            return "https://www.youtube-nocookie.com/embed/" + youtubeId + "?start=" + startSec + "&end=" + endSec + "&rel=0&autoplay=1";
        }
        /** «Новый» — добавлен за последние 7 дней. */
        public boolean isFresh() { return !created.isBefore(today().minusDays(7)); }
    }

    // ======================== Данные ========================

    private static final String BLUE = "#5b9dff", TEAL = "#4dd4e8", MINT = "#5ee6a8", YELLOW = "#ffd23f",
            ORANGE = "#ff9f43", CORAL = "#ff7a6b", PINK = "#ff6fb1", SAND = "#d9b38c";

    private static Line l(String who, String color, double s, double e, String text) {
        return new Line(who, color, s, e, text);
    }

    private static final List<Pack> PACKS = Collections.unmodifiableList(Arrays.asList(
            new Pack(1, "Грибы в лесу", "Sprite Fright", "_cMxraX_5RE", 95, 165, "VoiceMaster", 41, today().minusDays(2), Arrays.asList(
                    l("Руби", PINK, 2.0, 5.4, "Ну и где этот твой волшебный лес?"),
                    l("Филипп", BLUE, 6.0, 9.1, "Терпение. Самое интересное — за тем холмом."),
                    l("Венди", MINT, 10.2, 13.0, "Здесь кто-то есть. Я слышала шорох."),
                    l("Руби", PINK, 14.0, 16.8, "Это просто белка. Расслабься."),
                    l("Филипп", BLUE, 18.5, 22.0, "Смотрите, какие грибы! Таких я ещё не видел."),
                    l("Венди", MINT, 23.4, 26.0, "Не трогай. Они на нас смотрят."))),
            new Pack(2, "Пробуждение весны", "Spring", "WhWc3b3KhnY", 40, 110, "Admin_Yuhnik", 27, today().minusDays(12), Arrays.asList(
                    l("Пастушка", YELLOW, 3.0, 6.5, "Вставай, лежебока, солнце уже над горой."),
                    l("Пёс", ORANGE, 7.2, 9.0, "Ещё пять минуточек…"),
                    l("Пастушка", YELLOW, 10.0, 14.2, "Если духи проснутся раньше нас, весны не будет."),
                    l("Пёс", ORANGE, 15.0, 17.6, "Ладно-ладно, иду. Только не толкайся."))),
            new Pack(3, "Операция «Цирюльня»", "Agent 327", "mN0zPOpADL4", 60, 150, "VoiceMaster", 56, today().minusDays(4), Arrays.asList(
                    l("Агент 327", BLUE, 2.5, 5.0, "Стрижка покороче. И без вопросов."),
                    l("Парикмахер", CORAL, 5.8, 8.6, "Без вопросов у нас дороже, сеньор."),
                    l("Агент 327", BLUE, 9.5, 12.0, "Тогда считайте, что я спросил про погоду."),
                    l("Парикмахер", CORAL, 12.8, 16.0, "Погода сегодня опасная. Особенно для агентов."),
                    l("Агент 327", BLUE, 17.0, 19.4, "Я так и думал."))),
            new Pack(4, "Кролик и три хулигана", "Big Buck Bunny", "aqz-KE-bpKQ", 120, 190, "Viewer_01", 12, today().minusDays(30), Arrays.asList(
                    l("Рассказчик", SAND, 1.0, 6.0, "В лесу жил большой и очень добрый кролик."),
                    l("Белка", ORANGE, 8.0, 10.0, "Эй, ушастый! Лови!"),
                    l("Кролик", MINT, 11.5, 13.0, "Ай! Это ещё за что?"))),
            new Pack(5, "Поиски дракона", "Sintel", "eRsGyueVLvQ", 180, 250, "Admin_Yuhnik", 33, today().minusDays(20), Arrays.asList(
                    l("Синтел", PINK, 2.0, 6.0, "Я ищу дракона. Маленького, с крылом в шрамах."),
                    l("Старик", SAND, 7.5, 11.0, "Драконы не возвращаются туда, где их потеряли."),
                    l("Синтел", PINK, 12.0, 15.5, "Этот вернётся. Я обещала ему."),
                    l("Старик", SAND, 16.5, 20.0, "Тогда иди на север, к ледяным горам."))),
            new Pack(6, "Ты разбил мне сердце", "Tears of Steel", "R6MlUcmOul8", 25, 95, "VoiceMaster", 64, today().minusDays(1), Arrays.asList(
                    l("Селия", CORAL, 1.5, 4.0, "Ты ушёл. Просто ушёл."),
                    l("Том", BLUE, 5.0, 8.2, "Я был молод и глуп. Я всё исправлю."),
                    l("Селия", CORAL, 9.0, 12.5, "Поздно, Том. Теперь у меня есть армия."),
                    l("Капитан", TEAL, 13.5, 16.0, "Огонь по роботу! Сейчас!"),
                    l("Том", BLUE, 17.0, 20.0, "Подождите! Дайте мне поговорить с ней!"),
                    l("Селия", CORAL, 21.0, 24.0, "Говори. У тебя одна минута."))),
            new Pack(7, "Овца на краю света", "Cosmos Laundromat", "Y-rmzh0PI3c", 30, 100, "Admin_Yuhnik", 19, today().minusDays(45), Arrays.asList(
                    l("Франк", SAND, 2.0, 5.5, "Всё. С меня хватит этого острова."),
                    l("Виктор", TEAL, 7.0, 10.5, "Не торопись. Может, я предложу тебе другую жизнь?"),
                    l("Франк", SAND, 11.5, 13.5, "Ты кто вообще такой?"),
                    l("Виктор", TEAL, 14.5, 18.0, "Продавец. Галстуков. И вселенных."))),
            new Pack(8, "Утро перед парами", "Coffee Run", "PVGeM40dABA", 0, 60, "VoiceMaster", 8, today().minusDays(6), Arrays.asList(
                    l("Студентка", YELLOW, 2.0, 5.0, "Только не это. Кофе закончился."),
                    l("Внутренний голос", TEAL, 6.0, 9.5, "Беги в кофейню. У тебя ровно три минуты.")))
    ));


    /**
     * Сцена-пример для страниц входа и регистрации (не входит в каталог): «Пингвины Мадагаскара», © DreamWorks Animation.
     * Клип — официальный «First Four and a Half Minutes» с YouTube-канала Universal Kids, кадр и плеер грузятся с YouTube. Реплики — свои, короткие,
     * написанные для примера разметки (не цитаты из фильма или дубляжа).
     */
    private static final Pack SHOWCASE = new Pack(0, "Детство в Антарктиде", "Пингвины Мадагаскара", "AWxy9C5svFU", 0, 60, "VoiceMaster", 0, today(), Arrays.asList(
            l("Шкипер", BLUE, 1.5, 4.4, "Все идут за всеми. А мы — за приключениями."),
            l("Ковальски", TEAL, 5.2, 8.6, "По моим расчётам, это очень плохая идея."),
            l("Шкипер", BLUE, 9.4, 11.2, "Отлично. Значит, сработает."),
            l("Ковальски", TEAL, 12.0, 15.4, "Шкипер, там яйцо! Оно катится к краю!")))
            .withPoster("https://i.ytimg.com/vi/AWxy9C5svFU/maxres1.jpg");

    /** Сцена-пример для входа и регистрации. */
    public static Pack showcase() {
        return SHOWCASE;
    }

    private DemoPacks() {
    }

    // ======================== Выборки (как будущий PackDAO.search) ========================

    public static List<Pack> all() {
        return PACKS;
    }

    public static Optional<Pack> byId(int id) {
        return PACKS.stream().filter(p -> p.id == id).findFirst();
    }

    /**
     * Каталог с фильтрами: вкладка (all / mine / subs), поиск по названию и фильму,
     * число персонажей (1, 2, 3 — «3 и больше»), сортировка (popular / new).
     */
    public static List<Pack> search(String tab, String q, Integer characters, String sort,
                                    String username, Set<Integer> subscriptions) {
        String text = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        Comparator<Pack> order = "new".equals(sort)
                ? Comparator.comparing(Pack::getCreated).reversed().thenComparing(Pack::getId)
                : Comparator.comparingInt(Pack::getLikes).reversed().thenComparing(Pack::getId);
        return PACKS.stream()
                .filter(p -> !"mine".equals(tab) || p.author.equalsIgnoreCase(username))
                .filter(p -> !"subs".equals(tab) || subscriptions.contains(p.id))
                .filter(p -> text.isEmpty() || p.title.toLowerCase(Locale.ROOT).contains(text)
                        || p.film.toLowerCase(Locale.ROOT).contains(text))
                .filter(p -> characters == null
                        || (characters >= 3 ? p.getCharacterCount() >= 3 : p.getCharacterCount() == characters))
                .sorted(order)
                .collect(Collectors.toList());
    }

    static String timecode(double sec) {
        int whole = (int) sec;
        return String.format(Locale.ROOT, "%d:%02d.%d", whole / 60, whole % 60, (int) Math.round((sec - whole) * 10) % 10);
    }
}
