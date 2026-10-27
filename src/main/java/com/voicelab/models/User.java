package com.voicelab.models;

import com.voicelab.util.ProfileOptions;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Модель пользователя платформы VoiceLab.
 * Соответствует таблице users (таблица 1.1 «Пользователи»).
 * Serializable — объект хранится в HttpSession.
 */
public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Системная роль пользователя (столбец role_type). */
    public enum Role {
        ADMIN,      // администратор / модератор платформы
        MAIN_USER,  // основной пользователь (организатор комнат)
        GUEST       // гостевой пользователь (только просмотр и прослушивание)
    }

    private int id;                    // ID-пользователя (первичный ключ)
    private String username;           // Логин
    private String email;              // Эл. почта
    private String passwordHash;       // Пароль (хэш)
    private Role roleType;             // Роль
    private String bio;                // Описание «о себе» (необязательно)
    private LocalDateTime createdAt;   // Дата создания учётной записи
    private String avatar = ProfileOptions.DEFAULT_AVATAR;      // Ключ аватара (день 8)
    private String playerColor = ProfileOptions.DEFAULT_COLOR;  // Цвет игрока #rrggbb (день 8)
    private Integer latencyMs;                                  // Задержка микрофона, мс; null — не калибровали (день 15)
    private LocalDateTime blockedUntil;                         // Заблокирован до; null — не заблокирован (день 20)
    private String blockReason;                                 // Причина блокировки (день 20)

    /** Срок «навсегда» хранится как самая поздняя дата. */
    public static final LocalDateTime FOREVER = LocalDateTime.of(9999, 12, 31, 23, 59, 59);
    private static final DateTimeFormatter UNTIL = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    public User() {
        this.roleType = Role.GUEST;
    }

    public User(String username, String email, Role roleType, String bio) {
        this.username = username;
        this.email = email;
        this.roleType = roleType;
        this.bio = bio;
    }

    public User(int id, String username, String email, String passwordHash,
                Role roleType, String bio, LocalDateTime createdAt) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.roleType = roleType;
        this.bio = bio;
        this.createdAt = createdAt;
    }

    // ---------- Проверки прав (используются в контроллерах и JSP) ----------

    /** Администратор: открыт раздел /admin. */
    public boolean isAdmin() {
        return roleType == Role.ADMIN;
    }

    /** Может ли пользователь создавать, редактировать и удалять комнаты. */
    public boolean canManageRooms() {
        return roleType == Role.ADMIN || roleType == Role.MAIN_USER;
    }

    /** Гость: в лобби только зритель, паков не создаёт. */
    public boolean isGuest() {
        return roleType == Role.GUEST;
    }

    /** Заблокирован ли сейчас (день 20): срок блокировки ещё не прошёл. */
    public boolean isBlocked() {
        return blockedUntil != null && blockedUntil.isAfter(LocalDateTime.now());
    }

    /** «навсегда» или «до 01.11.2026 18:00» — для панели администратора и страницы входа. */
    public String getBlockedText() {
        if (!isBlocked()) return "";
        return blockedUntil.getYear() == FOREVER.getYear() ? "навсегда" : "до " + blockedUntil.format(UNTIL);
    }

    /** Название роли для интерфейса (шапка, профиль). */
    public String getRoleTitle() {
        if (roleType == null) {
            return "";
        }
        switch (roleType) {
            case ADMIN:
                return "Администратор";
            case MAIN_USER:
                return "Организатор";
            default:
                return "Гость";
        }
    }

    /** Первая буква логина — для аватара в шапке. */
    public String getInitial() {
        return username == null || username.isEmpty() ? "?" : username.substring(0, 1).toUpperCase();
    }

    /** Ключ аватара для страницы (значок #av-ключ в img/icons.svg); всегда из списка ProfileOptions. */
    public String getAvatarKey() {
        return ProfileOptions.safeAvatar(avatar);
    }

    /** Цвет игрока для страницы; всегда из списка ProfileOptions, поэтому безопасен в style="...". */
    public String getColor() {
        return ProfileOptions.safeColor(playerColor);
    }

    // ---------- Геттеры и сеттеры ----------

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public Role getRoleType() { return roleType; }
    public void setRoleType(Role roleType) { this.roleType = roleType; }

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    public String getPlayerColor() { return playerColor; }
    public Integer getLatencyMs() { return latencyMs; }
    public void setLatencyMs(Integer latencyMs) { this.latencyMs = latencyMs; }
    public void setPlayerColor(String playerColor) { this.playerColor = playerColor; }

    public LocalDateTime getBlockedUntil() { return blockedUntil; }
    public void setBlockedUntil(LocalDateTime blockedUntil) { this.blockedUntil = blockedUntil; }

    public String getBlockReason() { return blockReason; }
    public void setBlockReason(String blockReason) { this.blockReason = blockReason; }

    @Override
    public String toString() {
        // passwordHash специально не выводим
        return "User{id=" + id + ", username='" + username + "', email='" + email
                + "', role=" + roleType + ", bio='" + bio + "', createdAt=" + createdAt + "}";
    }
}
