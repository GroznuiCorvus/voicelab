package com.voicelab.models;

import java.time.LocalDateTime;

/**
 * Дубль (таблица takes): запись одной реплики игроком в раунде.
 * На пару «раунд + игрок + реплика» хранится один дубль — перезапись заменяет старый (TakeDAO.save).
 */
public class Take {

    /**
     * Эффект голоса (день 16). Дубль хранится без обработки — эффект применяется при воспроизведении
     * (effects.js), поэтому его можно сменить без перезаписи. GIANT на странице называется «Монстр».
     */
    public enum Effect {
        NONE, CHIPMUNK, GIANT, ROBOT, ECHO, PHONE, RADIO
    }

    private int id;
    private int roundId;
    private int userId;
    private int lineId;
    private String fileUrl;
    private Effect effect = Effect.NONE;
    private int durationMs;
    private int offsetMs;      // запись начинается раньше реплики: столько мс до её начала (день 15)
    private LocalDateTime createdAt;

    public Take() {
    }

    public Take(int roundId, int userId, int lineId, String fileUrl, int durationMs) {
        this.roundId = roundId;
        this.userId = userId;
        this.lineId = lineId;
        this.fileUrl = fileUrl;
        this.durationMs = durationMs;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getRoundId() { return roundId; }
    public void setRoundId(int roundId) { this.roundId = roundId; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public int getLineId() { return lineId; }
    public void setLineId(int lineId) { this.lineId = lineId; }

    public String getFileUrl() { return fileUrl; }
    public void setFileUrl(String fileUrl) { this.fileUrl = fileUrl; }

    public Effect getEffect() { return effect; }
    public void setEffect(Effect effect) { this.effect = effect; }

    public int getDurationMs() { return durationMs; }
    public void setDurationMs(int durationMs) { this.durationMs = durationMs; }

    public int getOffsetMs() { return offsetMs; }
    public void setOffsetMs(int offsetMs) { this.offsetMs = offsetMs; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    @Override
    public String toString() {
        return "Take{id=" + id + ", round=" + roundId + ", user=" + userId + ", line=" + lineId
                + ", file='" + fileUrl + "', effect=" + effect + ", " + durationMs + " мс}";
    }
}
