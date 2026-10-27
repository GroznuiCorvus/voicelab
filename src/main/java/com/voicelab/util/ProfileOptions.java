package com.voicelab.util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Варианты оформления профиля игрока (день 8): 12 аватаров и 8 цветов.
 * Аватар — контурный значок из спрайта img/icons.svg (#av-ключ) в кружке цвета игрока.
 * В БД хранится ключ аватара и цвет в виде #rrggbb; принимаются только значения из этих списков,
 * поэтому их можно безопасно подставлять в страницу (в том числе в атрибут style).
 */
public final class ProfileOptions {

    public static final String DEFAULT_AVATAR = "mic";
    public static final String DEFAULT_COLOR = "#5b9dff";

    /** Ключ аватара → подпись. */
    public static final Map<String, String> AVATARS;
    /** Цвет игрока → название. Этим цветом отмечаются реплики игрока в студии. */
    public static final Map<String, String> COLORS;

    static {
        Map<String, String> avatars = new LinkedHashMap<>();
        avatars.put("mic", "Микрофон");
        avatars.put("headphones", "Наушники");
        avatars.put("clapper", "Хлопушка");
        avatars.put("masks", "Маски");
        avatars.put("film", "Плёнка");
        avatars.put("speaker", "Динамик");
        avatars.put("wave", "Звуковая волна");
        avatars.put("note", "Нота");
        avatars.put("star", "Звезда");
        avatars.put("bolt", "Молния");
        avatars.put("moon", "Луна");
        avatars.put("play", "Пуск");
        AVATARS = Collections.unmodifiableMap(avatars);

        // Цвета разнесены по кругу оттенков, чтобы соседние игроки в лобби не путались
        Map<String, String> colors = new LinkedHashMap<>();
        colors.put("#5b9dff", "Синий");
        colors.put("#4dd4e8", "Бирюзовый");
        colors.put("#5ee6a8", "Мятный");
        colors.put("#ffd23f", "Жёлтый");
        colors.put("#ff9f43", "Оранжевый");
        colors.put("#ff7a6b", "Коралловый");
        colors.put("#ff6fb1", "Розовый");
        colors.put("#d9b38c", "Песочный");
        COLORS = Collections.unmodifiableMap(colors);
    }

    private ProfileOptions() {
    }

    /** Есть ли такой аватар в списке. */
    public static boolean isAvatar(String key) {
        return key != null && AVATARS.containsKey(key);
    }

    /** Есть ли такой цвет игрока в списке. */
    public static boolean isColor(String color) {
        return color != null && COLORS.containsKey(color);
    }

    /** Ключ аватара для страницы; неизвестный ключ заменяется аватаром по умолчанию. */
    public static String safeAvatar(String key) {
        return isAvatar(key) ? key : DEFAULT_AVATAR;
    }

    /** Цвет для страницы; неизвестный цвет заменяется цветом по умолчанию. */
    public static String safeColor(String color) {
        return isColor(color) ? color : DEFAULT_COLOR;
    }
}
