package com.voicelab.util;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Код входа в лобби (день 10): 6 символов из 32 — латинские буквы и цифры без похожих
 * 0 и O, 1 и I, чтобы код было легко продиктовать голосом или переписать со стрима.
 * Вариантов 32^6 ≈ 1 млрд, поэтому повтор почти невозможен, а угадать чужой код перебором трудно.
 * Уникальность всё равно проверяет база (UNIQUE на rooms.join_code), RoomDAO при совпадении берёт новый код.
 */
public final class LobbyCodeUtil {

    /** Алфавит кода: без 0, O, 1, I. Такое же правило проверяет dashboard.js. */
    public static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    public static final int LENGTH = 6;

    private static final Pattern CODE = Pattern.compile("^[A-HJ-NP-Z2-9]{6}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private LobbyCodeUtil() {
    }

    /** Новый случайный код, например «K7PX4M». */
    public static String generate() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    /** Код, как его ввёл игрок: пробелы убираются, буквы приводятся к заглавным. */
    public static String normalize(String input) {
        return input == null ? "" : input.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
    }

    /** Верный ли формат кода (после normalize). */
    public static boolean isValid(String code) {
        return code != null && CODE.matcher(code).matches();
    }
}
