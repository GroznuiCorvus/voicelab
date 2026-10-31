package com.voicelab.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Правила формы регистрации: логин, почта, пароль. */
class ValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {"DubQueen", "Влад_2008", "abc", "Ёжик"})
    void goodUsernames(String name) {
        assertTrue(Validator.isValidUsername(name));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "с пробелом", "dub-queen", "<script>", ""})
    void badUsernames(String name) {
        assertFalse(Validator.isValidUsername(name));
    }

    @Test
    void usernameLength() {
        assertTrue(Validator.isValidUsername("a".repeat(50)));
        assertFalse(Validator.isValidUsername("a".repeat(51)));
        assertFalse(Validator.isValidUsername(null));
    }

    @Test
    void emails() {
        assertTrue(Validator.isValidEmail("name@mail.com"));
        assertFalse(Validator.isValidEmail("name@mail"));
        assertFalse(Validator.isValidEmail("name mail@mail.com"));
        assertFalse(Validator.isValidEmail("a@b." + "c".repeat(100)), "длиннее 100 символов");
    }

    @Test
    void passwordNeedsLetterAndDigit() {
        assertTrue(Validator.isValidPassword("user123"));
        assertTrue(Validator.isValidPassword("пароль1"));
        assertFalse(Validator.isValidPassword("abcdefg"), "нет цифры");
        assertFalse(Validator.isValidPassword("1234567"), "нет буквы");
        assertFalse(Validator.isValidPassword("ab1"), "короче 6");
        assertFalse(Validator.isValidPassword("a1".repeat(51)), "длиннее 100");
    }

    @Test
    void registrationForm() {
        assertTrue(Validator.validateRegistration("DubQueen", "q@mail.ru", "user123", "user123").isEmpty());
        Map<String, String> errors = Validator.validateRegistration("x", "плохая", "user123", "user124");
        assertEquals(Validator.USERNAME_RULE, errors.get("username"));
        assertEquals(Validator.EMAIL_RULE, errors.get("email"));
        assertEquals("Пароли не совпадают", errors.get("confirm"));
        assertFalse(errors.containsKey("password"));
    }

    @Test
    void clean() {
        assertEquals("", Validator.clean(null));
        assertEquals("a b", Validator.clean("  a b \t"));
    }
}
