package com.voicelab.models;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Раунд игры (таблица rounds): лобби озвучивает выбранный пак в одном из режимов.
 * Фазы: запись → просмотр версий → голосование → итоги → завершён.
 * Игроки раунда — таблица round_players (RoundDAO.addPlayer).
 */
public class Round {

    /** Режим игры (как rooms.game_mode). */
    public enum GameMode {
        PARALLEL,   // все озвучивают одну и ту же сцену, затем голосуют за лучшую версию
        CHARACTER   // «По ролям»: каждый озвучивает своего персонажа, получается общая озвучка
    }

    /** Фаза раунда (столбец phase). */
    public enum Phase {
        RECORDING, REVIEW, VOTING, RESULTS, FINISHED
    }

    private int id;
    private int roomId;
    private int packId;
    private GameMode gameMode = GameMode.PARALLEL;
    private Phase phase = Phase.RECORDING;
    private LocalDateTime phaseEndsAt;
    private LocalDateTime createdAt;

    public Round() {
    }

    public Round(int roomId, int packId, GameMode gameMode) {
        this.roomId = roomId;
        this.packId = packId;
        this.gameMode = gameMode;
    }

    /**
     * Роли раунда (день 14): ID персонажа → ID игрока, который его озвучивает.
     * «По ролям» — персонажи раздаются по очереди игрокам, отсортированным по ID (если персонажей больше, у кого-то их несколько);
     * в параллельном режиме роли не распределяются — каждый озвучивает всех (пустая карта).
     * Одно и то же правило в лобби и в студии, поэтому распределение не нужно хранить отдельно.
     */
    public static Map<Integer, Integer> assignRoles(List<Integer> players, List<PackCharacter> characters, GameMode mode) {
        Map<Integer, Integer> roles = new LinkedHashMap<>();
        if (mode != GameMode.CHARACTER || players.isEmpty()) return roles;
        List<Integer> sorted = new ArrayList<>(players);
        sorted.sort(null);
        for (int i = 0; i < characters.size(); i++) {
            roles.put(characters.get(i).getId(), sorted.get(i % sorted.size()));
        }
        return roles;
    }

    /** Голосование есть только в параллельном режиме. */
    public boolean hasVoting() { return gameMode == GameMode.PARALLEL; }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getRoomId() { return roomId; }
    public void setRoomId(int roomId) { this.roomId = roomId; }

    public int getPackId() { return packId; }
    public void setPackId(int packId) { this.packId = packId; }

    public GameMode getGameMode() { return gameMode; }
    public void setGameMode(GameMode gameMode) { this.gameMode = gameMode; }

    public Phase getPhase() { return phase; }
    public void setPhase(Phase phase) { this.phase = phase; }

    public LocalDateTime getPhaseEndsAt() { return phaseEndsAt; }
    public void setPhaseEndsAt(LocalDateTime phaseEndsAt) { this.phaseEndsAt = phaseEndsAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    @Override
    public String toString() {
        return "Round{id=" + id + ", room=" + roomId + ", pack=" + packId + ", mode=" + gameMode + ", phase=" + phase + "}";
    }
}
