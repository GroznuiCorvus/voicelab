package com.voicelab.util;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Пароли, ограничение частоты запросов и коды лобби. */
class SecurityUtilTest {

    // ===== PasswordUtil =====

    @Test
    void passwordHashVerifies() {
        String stored = PasswordUtil.hash("user123");
        assertTrue(stored.startsWith("pbkdf2$65536$"));
        assertTrue(PasswordUtil.verify("user123", stored));
        assertFalse(PasswordUtil.verify("user124", stored));
    }

    @Test
    void samePasswordDifferentSalt() {
        assertNotEquals(PasswordUtil.hash("user123"), PasswordUtil.hash("user123"), "соль у каждого хэша своя");
    }

    @Test
    void notAHashIsRejected() {
        assertFalse(PasswordUtil.verify("user123", "user123"), "пароль открытым текстом в базе не принимается");
        assertFalse(PasswordUtil.verify(null, PasswordUtil.hash("x1x1x1")));
        assertFalse(PasswordUtil.verify("x", null));
    }

    // ===== RateLimiter =====

    @Test
    void limitWithinWindow() {
        RateLimiter r = new RateLimiter(3, 1000);
        for (int i = 0; i < 3; i++) {
            assertFalse(r.isLimited("ip", 100 + i));
            r.record("ip", 100 + i);
        }
        assertTrue(r.isLimited("ip", 500));
        assertFalse(r.isLimited("другой", 500), "у каждого ключа свой счёт");
    }

    @Test
    void windowSlides() {
        RateLimiter r = new RateLimiter(2, 1000);
        r.record("k", 0);
        r.record("k", 600);
        assertTrue(r.isLimited("k", 999));
        assertFalse(r.isLimited("k", 1001), "первое событие вышло из окна");
    }

    @Test
    void tryAcquireAndReset() {
        RateLimiter r = new RateLimiter(1, 60_000);
        assertTrue(r.tryAcquire("u"));
        assertFalse(r.tryAcquire("u"));
        assertTrue(r.retryAfterMs("u") > 0);
        r.reset("u");
        assertEquals(0, r.retryAfterMs("u"));
        assertTrue(r.tryAcquire("u"));
    }

    // ===== LobbyCodeUtil =====

    @Test
    void generatedCodesAreValid() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String code = LobbyCodeUtil.generate();
            assertTrue(LobbyCodeUtil.isValid(code), code);
            seen.add(code);
        }
        assertTrue(seen.size() > 990, "коды почти не повторяются");
    }

    @Test
    void codeNormalizeAndValidate() {
        assertEquals("K7PX4M", LobbyCodeUtil.normalize(" k7p x4m "));
        assertTrue(LobbyCodeUtil.isValid("K7PX4M"));
        assertFalse(LobbyCodeUtil.isValid("K7PX4O"), "буква O похожа на ноль — её нет в алфавите");
        assertFalse(LobbyCodeUtil.isValid("K7PX41"), "цифра 1 похожа на I");
        assertFalse(LobbyCodeUtil.isValid("K7PX4"));
        assertFalse(LobbyCodeUtil.isValid(null));
        assertEquals("", LobbyCodeUtil.normalize(null));
    }
}
