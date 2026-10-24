package com.voicelab.lobby;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Очки за раунд параллельного режима (день 17).
 * Места — по числу голосов; у равных по голосам место общее (1, 2, 2, 4). Очки: 3 / 2 / 1 за первые три места
 * (если за версию голосовали) и ещё 1 очко каждому, кто записал все свои реплики.
 */
public final class ScoreService {

    public static final int[] PLACE_POINTS = {3, 2, 1};
    public static final int COMPLETE_BONUS = 1;

    /** Итог одного автора версии. */
    public static final class Entry {
        public final int userId;
        public final int votes;
        public final boolean complete;
        public int place;
        public int points;

        Entry(int userId, int votes, boolean complete) {
            this.userId = userId;
            this.votes = votes;
            this.complete = complete;
        }
    }

    private ScoreService() {
    }

    /**
     * @param authors   авторы версий (игроки хотя бы с одним дублем)
     * @param votes     ID автора → голосов за его версию
     * @param complete  авторы, записавшие все свои реплики
     * @return места и очки, от первого места
     */
    public static List<Entry> rank(List<Integer> authors, Map<Integer, Integer> votes, Set<Integer> complete) {
        List<Entry> list = new ArrayList<>();
        for (int a : authors) list.add(new Entry(a, votes.getOrDefault(a, 0), complete.contains(a)));
        list.sort(Comparator.comparingInt((Entry e) -> -e.votes).thenComparingInt(e -> e.userId));
        for (Entry e : list) {
            e.place = 1 + (int) list.stream().filter(o -> o.votes > e.votes).count();
            int placePoints = e.votes > 0 && e.place <= PLACE_POINTS.length ? PLACE_POINTS[e.place - 1] : 0;
            e.points = placePoints + (e.complete ? COMPLETE_BONUS : 0);
        }
        return list;
    }
}
