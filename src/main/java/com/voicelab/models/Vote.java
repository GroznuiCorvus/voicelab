package com.voicelab.models;

import java.time.LocalDateTime;

/**
 * Голос (таблица votes): в параллельном режиме игрок выбирает лучшую версию сцены.
 * Один голос за раунд; за себя голосовать нельзя (CHECK в базе и проверка в VoteDAO).
 */
public class Vote {

    private int id;
    private int roundId;
    private int voterId;
    private int targetId;
    private LocalDateTime createdAt;

    public Vote() {
    }

    public Vote(int roundId, int voterId, int targetId) {
        this.roundId = roundId;
        this.voterId = voterId;
        this.targetId = targetId;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getRoundId() { return roundId; }
    public void setRoundId(int roundId) { this.roundId = roundId; }

    public int getVoterId() { return voterId; }
    public void setVoterId(int voterId) { this.voterId = voterId; }

    public int getTargetId() { return targetId; }
    public void setTargetId(int targetId) { this.targetId = targetId; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    @Override
    public String toString() {
        return "Vote{round=" + roundId + ", voter=" + voterId + " → " + targetId + "}";
    }
}
