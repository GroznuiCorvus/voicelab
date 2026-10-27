package com.voicelab.models;

/**
 * Модель видео комнаты.
 * Соответствует таблице media_content (таблица 1.3 «Медиаконтент»).
 */
public class Media {

    /** Откуда взято видео (столбец source_type). */
    public enum SourceType {
        LOCAL,    // файл, загруженный на сервер
        YOUTUBE   // ссылка на YouTube
    }

    private int id;                 // ID-медиа (первичный ключ)
    private int roomId;             // ID-комнаты (ссылка на rooms.id)
    private SourceType sourceType;  // Тип источника
    private String mediaUrl;        // Ссылка на медиа (YouTube-адрес или путь к файлу)
    private Integer duration;       // Длительность, сек (может быть неизвестна → null)

    public Media() {
    }

    public Media(SourceType sourceType, String mediaUrl, Integer duration) {
        this.sourceType = sourceType;
        this.mediaUrl = mediaUrl;
        this.duration = duration;
    }

    public Media(int id, int roomId, SourceType sourceType, String mediaUrl, Integer duration) {
        this.id = id;
        this.roomId = roomId;
        this.sourceType = sourceType;
        this.mediaUrl = mediaUrl;
        this.duration = duration;
    }

    /** Видео — ролик YouTube, а не свой файл. */
    public boolean isYoutube() {
        return sourceType == SourceType.YOUTUBE;
    }

    /** Превью-кадр для списка комнат; null — у видео нет превью (загруженный файл или неверная ссылка). */
    public String getThumbnailUrl() {
        return isYoutube() ? com.voicelab.util.YouTubeUtil.thumbnailUrl(mediaUrl).orElse(null) : null;
    }

    /** Длительность в виде «мм:сс» для отображения в интерфейсе. */
    public String getDurationText() {
        if (duration == null) {
            return "—";
        }
        return String.format("%d:%02d", duration / 60, duration % 60);
    }

    // ---------- Геттеры и сеттеры ----------

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getRoomId() { return roomId; }
    public void setRoomId(int roomId) { this.roomId = roomId; }

    public SourceType getSourceType() { return sourceType; }
    public void setSourceType(SourceType sourceType) { this.sourceType = sourceType; }

    public String getMediaUrl() { return mediaUrl; }
    public void setMediaUrl(String mediaUrl) { this.mediaUrl = mediaUrl; }

    public Integer getDuration() { return duration; }
    public void setDuration(Integer duration) { this.duration = duration; }

    @Override
    public String toString() {
        return "Media{id=" + id + ", roomId=" + roomId + ", source=" + sourceType
                + ", url='" + mediaUrl + "', duration=" + getDurationText() + "}";
    }
}
