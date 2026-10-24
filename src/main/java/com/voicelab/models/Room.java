package com.voicelab.models;

import java.time.LocalDateTime;

/**
 * Модель комнаты (виртуальной студии озвучки).
 * Соответствует таблице rooms (таблица 1.2 «Комнаты»).
 * С 10-го дня комната — игровое лобби: код входа, режим игры, таймер раунда, число игроков, пак.
 */
public class Room {

    /** Тип приватности комнаты (столбец privacy_type). */
    public enum Privacy {
        PUBLIC,   // открытая — видна всем на дашборде
        PRIVATE   // закрытая — вход только по ссылке-приглашению
    }

    /** Статус комнаты (столбец status). */
    public enum Status {
        ACTIVE,    // идёт работа над озвучкой
        FINISHED,  // озвучка завершена
        DELETED    // удалена (мягкое удаление, запись остаётся для бэкапа)
    }

    private int id;                    // ID комнаты (первичный ключ)
    private String title;              // Название
    private String description;        // Описание
    private Privacy privacyType;       // Тип приватности
    private int ownerId;               // ID-владельца (ссылка на users.id)
    private Status status;             // Статус
    private LocalDateTime createdAt;   // Дата создания

    // Настройки лобби (день 10)
    private String joinCode;                                   // Код входа, 6 символов (выдаёт RoomDAO)
    private Round.GameMode gameMode = Round.GameMode.PARALLEL; // Режим игры
    private int roundSeconds = DEFAULT_ROUND_SECONDS;          // Таймер раунда, сек
    private int maxPlayers = MAX_PLAYERS;                      // Игроков в лобби
    private Integer packId;                                    // Выбранный пак (null — ещё не выбран)
    private boolean streamerMode;                              // Режим стримера: код лобби скрыт
    private int roundCount = DEFAULT_ROUNDS;                   // Число раундов игры (день 13)

    public static final int DEFAULT_ROUND_SECONDS = 180;
    public static final int MIN_ROUND_SECONDS = 60;
    public static final int MAX_ROUND_SECONDS = 600;
    public static final int MIN_PLAYERS = 2;
    public static final int MAX_PLAYERS = 8;
    public static final int DEFAULT_ROUNDS = 3;
    public static final int MAX_ROUNDS = 10;

    // Не хранится в rooms — подставляется через JOIN с users (для карточек на дашборде)
    private String ownerUsername;

    public Room() {
        this.privacyType = Privacy.PUBLIC;
        this.status = Status.ACTIVE;
    }

    /** Новая комната: статус ACTIVE, ID и дату назначит база. */
    public Room(String title, String description, Privacy privacyType, int ownerId) {
        this.title = title;
        this.description = description;
        this.privacyType = privacyType;
        this.ownerId = ownerId;
        this.status = Status.ACTIVE;
    }

    public Room(int id, String title, String description, Privacy privacyType,
                int ownerId, Status status, LocalDateTime createdAt) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.privacyType = privacyType;
        this.ownerId = ownerId;
        this.status = status;
        this.createdAt = createdAt;
    }

    // ---------- Проверки (используются в контроллерах и JSP) ----------

    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    public boolean isPrivate() {
        return privacyType == Privacy.PRIVATE;
    }

    /** Владелец комнаты — тот, кто её создал. */
    public boolean isOwnedBy(User user) {
        return user != null && user.getId() == ownerId;
    }

    /**
     * Может ли пользователь редактировать или удалять комнату:
     * только её владелец (основной пользователь) или администратор.
     * Гость не может никогда.
     */
    public boolean canBeEditedBy(User user) {
        if (user == null || user.isGuest()) {
            return false;
        }
        return user.isAdmin() || isOwnedBy(user);
    }

    // ---------- Геттеры и сеттеры ----------

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Privacy getPrivacyType() { return privacyType; }
    public void setPrivacyType(Privacy privacyType) { this.privacyType = privacyType; }

    public int getOwnerId() { return ownerId; }
    public void setOwnerId(int ownerId) { this.ownerId = ownerId; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getJoinCode() { return joinCode; }
    public void setJoinCode(String joinCode) { this.joinCode = joinCode; }

    public Round.GameMode getGameMode() { return gameMode; }
    public void setGameMode(Round.GameMode gameMode) { this.gameMode = gameMode; }

    public int getRoundSeconds() { return roundSeconds; }
    public void setRoundSeconds(int roundSeconds) { this.roundSeconds = roundSeconds; }

    public int getMaxPlayers() { return maxPlayers; }
    public void setMaxPlayers(int maxPlayers) { this.maxPlayers = maxPlayers; }

    public Integer getPackId() { return packId; }
    public void setPackId(Integer packId) { this.packId = packId; }

    public boolean isStreamerMode() { return streamerMode; }
    public void setStreamerMode(boolean streamerMode) { this.streamerMode = streamerMode; }

    public int getRoundCount() { return roundCount; }
    public void setRoundCount(int roundCount) { this.roundCount = roundCount; }

    public String getOwnerUsername() { return ownerUsername; }
    public void setOwnerUsername(String ownerUsername) { this.ownerUsername = ownerUsername; }

    @Override
    public String toString() {
        return "Room{id=" + id + ", title='" + title + "', privacy=" + privacyType + ", ownerId=" + ownerId
                + ", owner='" + ownerUsername + "', status=" + status + ", code=" + joinCode + ", mode=" + gameMode + ", createdAt=" + createdAt + "}";
    }
}
