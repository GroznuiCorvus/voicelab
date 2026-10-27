package com.voicelab.models;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Регистрация, которая ждёт подтверждения email.
 * Хранится в HttpSession: пользователь появится в БД только после ввода верного кода из письма.
 * Пароль здесь уже в виде хэша PBKDF2 — открытый пароль в сессии не хранится.
 */
public class PendingRegistration implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Сколько минут действует код. */
    public static final int CODE_VALID_MINUTES = 10;
    /** Сколько раз можно ошибиться при вводе кода. */
    public static final int MAX_ATTEMPTS = 5;
    /** Повторно отправить код можно не чаще раза в минуту. */
    public static final int RESEND_INTERVAL_SEC = 60;

    private final String username;
    private final String email;
    private final String passwordHash;
    private final User.Role role;
    private final String bio;

    private String code;
    private LocalDateTime sentAt;
    private LocalDateTime expiresAt;
    private int attempts;

    public PendingRegistration(String username, String email, String passwordHash,
                               User.Role role, String bio) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.bio = bio;
    }

    /** Новый код: срок действия и счётчик попыток начинаются заново. */
    public void newCode(String code) {
        this.code = code;
        this.sentAt = LocalDateTime.now();
        this.expiresAt = sentAt.plusMinutes(CODE_VALID_MINUTES);
        this.attempts = 0;
    }

    /** Истёк ли срок кода из письма. */
    public boolean isExpired() {
        return expiresAt == null || LocalDateTime.now().isAfter(expiresAt);
    }

    /** Сравнение без утечки по времени (как в PasswordUtil.verify). */
    public boolean matches(String entered) {
        if (entered == null || code == null) return false;
        return MessageDigest.isEqual(code.getBytes(StandardCharsets.UTF_8), entered.trim().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Засчитать неверный ввод кода.
     * @return сколько попыток осталось
     */
    public int registerFailedAttempt() {
        return ++attempts;
    }

    /** Сколько попыток ввода кода осталось. */
    public int getAttemptsLeft() {
        return Math.max(0, MAX_ATTEMPTS - attempts);
    }

    /** Через сколько секунд можно запросить новый код (0 — уже можно). */
    public long getSecondsUntilResend() {
        if (sentAt == null) {
            return 0;
        }
        long passed = Duration.between(sentAt, LocalDateTime.now()).getSeconds();
        return Math.max(0, RESEND_INTERVAL_SEC - passed);
    }

    /** Код для письма. Геттера getCode нет специально — чтобы код не попал на страницу через EL. */
    public String getCodeForMail() {
        return code;
    }

    /** Адрес почты не целиком: te***@voicelab.by */
    public String getMaskedEmail() {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String name = email.substring(0, at);
        String visible = name.length() <= 2 ? name.substring(0, 1) : name.substring(0, 2);
        return visible + "***" + email.substring(at);
    }

    /** Пользователь для сохранения в БД (пароль уже захеширован). */
    public User toUser() {
        User user = new User(username, email, role, bio);
        user.setPasswordHash(passwordHash);
        return user;
    }

    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public User.Role getRole() { return role; }
    public String getBio() { return bio; }
}
