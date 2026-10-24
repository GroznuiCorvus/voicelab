package com.voicelab.models;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Ход записи в раунде (день 15): какие реплики достались каждому игроку и какие он уже записал.
 * Таймера нет — запись заканчивается, когда все игроки записали все свои реплики (allDone).
 * Роли считаются тем же правилом, что при начале игры (Round.assignRoles).
 */
public class RoundProgress {

    /** Игрок раунда: его персонажи, реплики и записанные из них. */
    public static final class PlayerProgress {
        public final int userId;
        public final List<Integer> characters;
        public final Set<Integer> lines;
        public final Set<Integer> recorded;

        PlayerProgress(int userId, List<Integer> characters, Set<Integer> lines, Set<Integer> recorded) {
            this.userId = userId;
            this.characters = characters;
            this.lines = lines;
            this.recorded = recorded;
        }

        public boolean isDone() { return !lines.isEmpty() && recorded.containsAll(lines); }
        public int getTotal() { return lines.size(); }
        public int getRecordedCount() { return (int) lines.stream().filter(recorded::contains).count(); }
    }

    private final Map<Integer, PlayerProgress> players = new LinkedHashMap<>();

    public RoundProgress(Round round, Pack pack, Collection<Integer> userIds, List<Take> takes) {
        List<PackCharacter> chars = pack.getCharacters();
        Map<Integer, Integer> roles = Round.assignRoles(new ArrayList<>(userIds), chars, round.getGameMode());
        for (int userId : userIds) {
            List<Integer> mine = chars.stream().map(PackCharacter::getId)
                    .filter(id -> round.getGameMode() == Round.GameMode.PARALLEL || Integer.valueOf(userId).equals(roles.get(id)))
                    .collect(Collectors.toList());
            Set<Integer> lines = pack.getLines().stream().filter(l -> mine.contains(l.getCharacterId()))
                    .map(PackLine::getId).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
            Set<Integer> recorded = new HashSet<>();
            for (Take t : takes) if (t.getUserId() == userId && lines.contains(t.getLineId())) recorded.add(t.getLineId());
            players.put(userId, new PlayerProgress(userId, mine, lines, recorded));
        }
    }

    public PlayerProgress of(int userId) { return players.get(userId); }
    public Collection<PlayerProgress> all() { return players.values(); }

    /** Все игроки записали все свои реплики — запись закончена. */
    public boolean isAllDone() {
        return !players.isEmpty() && players.values().stream().allMatch(PlayerProgress::isDone);
    }

    /** Ход записи в JSON для студии: кто сколько записал. */
    public String playersJson() {
        return players.values().stream().map(p -> "{\"id\":" + p.userId + ",\"lines\":" + p.getTotal()
                + ",\"recorded\":" + p.getRecordedCount() + "}").collect(Collectors.joining(",", "[", "]"));
    }
}
