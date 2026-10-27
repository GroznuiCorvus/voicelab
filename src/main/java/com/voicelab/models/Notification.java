package com.voicelab.models;

import com.voicelab.util.JsonUtil;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Уведомление игроку (таблица notifications, день 20): приглашение в лобби, решение модератора по паку или жалобе,
 * лайк озвучки. Приходит сразу по WebSocket, хранится в базе и видно под колокольчиком в шапке.
 */
public class Notification {

    /** Вид уведомления (столбец type). */
    public enum Type {
        INVITE, PACK_HIDDEN, PACK_RESTORED, EXPORT_LIKED, REPORT_RESOLVED
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM HH:mm");

    private int id;
    private int userId;
    private Type type;
    private String text;
    private String link;
    private boolean read;
    private LocalDateTime createdAt;

    public Notification() {
    }

    public Notification(int userId, Type type, String text, String link) {
        this.userId = userId;
        this.type = type;
        this.text = text;
        this.link = link;
    }

    /** Для страницы: ссылка — адрес внутри приложения, к нему страница добавит контекст. */
    public String toJson() {
        return "{\"id\":" + id + ",\"type\":\"" + type + "\",\"text\":" + JsonUtil.quote(text)
                + ",\"link\":" + JsonUtil.quote(link) + ",\"read\":" + read
                + ",\"time\":" + JsonUtil.quote(createdAt == null ? "" : createdAt.format(TIME)) + "}";
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }

    public String getLink() { return link; }
    public void setLink(String link) { this.link = link; }

    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
