package com.voicelab.lobby;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Места и очки параллельного раунда: 3 / 2 / 1 за места и +1 за все записанные реплики. */
class ScoreServiceTest {

    private static ScoreService.Entry of(List<ScoreService.Entry> list, int userId) {
        return list.stream().filter(e -> e.userId == userId).findFirst().orElseThrow();
    }

    @Test
    void placesByVotes() {
        List<ScoreService.Entry> r = ScoreService.rank(List.of(1, 2, 3), Map.of(1, 1, 2, 3, 3, 2), Set.of());
        assertEquals(List.of(2, 3, 1), r.stream().map(e -> e.userId).toList(), "от первого места");
        assertEquals(3, of(r, 2).points);
        assertEquals(2, of(r, 3).points);
        assertEquals(1, of(r, 1).points);
    }

    @Test
    void tieSharesPlace() {
        List<ScoreService.Entry> r = ScoreService.rank(List.of(1, 2, 3, 4), Map.of(1, 2, 2, 1, 3, 1, 4, 0), Set.of());
        assertEquals(1, of(r, 1).place);
        assertEquals(2, of(r, 2).place);
        assertEquals(2, of(r, 3).place);
        assertEquals(4, of(r, 4).place, "после двух вторых мест — четвёртое (1, 2, 2, 4)");
        assertEquals(2, of(r, 2).points);
        assertEquals(2, of(r, 3).points);
    }

    @Test
    void noVotesNoPlacePoints() {
        List<ScoreService.Entry> r = ScoreService.rank(List.of(1, 2), Map.of(), Set.of(2));
        assertEquals(1, of(r, 1).place);
        assertEquals(0, of(r, 1).points, "без голосов очков за место нет");
        assertEquals(ScoreService.COMPLETE_BONUS, of(r, 2).points, "бонус за все реплики даётся и без голосов");
    }

    @Test
    void completeBonusAdds() {
        List<ScoreService.Entry> r = ScoreService.rank(List.of(5), Map.of(5, 4), Set.of(5));
        assertEquals(3 + ScoreService.COMPLETE_BONUS, r.get(0).points);
    }

    @Test
    void fourthPlaceGetsNothingForPlace() {
        List<ScoreService.Entry> r = ScoreService.rank(List.of(1, 2, 3, 4), Map.of(1, 4, 2, 3, 3, 2, 4, 1), Set.of());
        assertEquals(4, of(r, 4).place);
        assertEquals(0, of(r, 4).points);
    }
}
