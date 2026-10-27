package com.voicelab.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Проверка данных, которые пользователь вводит в формы.
 * Проверка выполняется на сервере: проверкам в браузере доверять нельзя.
 */
public final class Validator {

    // Логин: 3–50 символов — латиница, кириллица, цифры и подчёркивание
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-zА-Яа-яЁё0-9_]{3,50}$");
    // Email: что-то@домен.зона, без пробелов
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");

    public static final int PASSWORD_MIN = 6;
    public static final int PASSWORD_MAX = 100;

    // Тексты ошибок — общие для форм, /api/check и validation.js (день 8)
    public static final String USERNAME_RULE = "Логин: от 3 до 50 символов — буквы, цифры и знак _";
    public static final String EMAIL_RULE = "Введите корректный email, например name@mail.com";
    public static final String PASSWORD_RULE =
            "Пароль: не меньше " + PASSWORD_MIN + " символов, хотя бы одна буква и одна цифра";
    public static final String USERNAME_TAKEN = "Такой логин уже занят";
    public static final String EMAIL_TAKEN = "Пользователь с таким email уже зарегистрирован";

    private Validator() {
    }

    /** Логин: 3–50 символов, буквы, цифры и знак _. */
    public static boolean isValidUsername(String username) {
        return username != null && USERNAME.matcher(username).matches();
    }

    /** Похоже ли значение на email. */
    public static boolean isValidEmail(String email) {
        return email != null && email.length() <= 100 && EMAIL.matcher(email).matches();
    }

    /** Пароль: не короче 6 символов, хотя бы одна буква и одна цифра. */
    public static boolean isValidPassword(String password) {
        if (password == null || password.length() < PASSWORD_MIN || password.length() > PASSWORD_MAX) {
            return false;
        }
        boolean letter = false;
        boolean digit = false;
        for (char ch : password.toCharArray()) {
            if (Character.isLetter(ch)) letter = true;
            if (Character.isDigit(ch)) digit = true;
        }
        return letter && digit;
    }

    /**
     * Проверяет форму регистрации целиком.
     * @return поле → текст ошибки; пустая карта — данные верны
     */
    public static Map<String, String> validateRegistration(String username, String email,
                                                           String password, String confirm) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (!isValidUsername(username)) {
            errors.put("username", USERNAME_RULE);
        }
        if (!isValidEmail(email)) {
            errors.put("email", EMAIL_RULE);
        }
        if (!isValidPassword(password)) {
            errors.put("password", PASSWORD_RULE);
        } else if (!password.equals(confirm)) {
            errors.put("confirm", "Пароли не совпадают");
        }
        return errors;
    }

    /** Убирает пробелы по краям; null превращает в пустую строку. */
    public static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}
