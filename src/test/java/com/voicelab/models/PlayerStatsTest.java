package com.voicelab.models;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Значки и доля побед по статистике игрока. */
class PlayerStatsTest {

    private static Achievement.Progress badge(PlayerStats s, Achievement a) {
        return s.getAchievements().stream().filter(p -> p.getAchievement() == a).findFirst().orElseThrow();
    }

    @Test
    void newPlayerHasNoBadges() {
        PlayerStats s = new PlayerStats(0, 0, 0, 0, 0, 0, 0, 0, 0);
        assertEquals(0, s.getEarnedCount());
        assertEquals(Achievement.values().length, s.getAchievements().size(), "показываются все значки, и неполученные");
        assertEquals(0, s.getWinRate());
        assertEquals("0 раундов", s.getRoundsText());
    }

    @Test
    void progressStopsAtGoal() {
        // раунды, победы, очки, дубли, голоса, лайки, паки, «По ролям», эффекты
        PlayerStats s = new PlayerStats(4, 1, 9, 30, 12, 3, 0, 1, 2);
        Achievement.Progress regular = badge(s, Achievement.REGULAR);
        assertFalse(regular.isEarned());
        assertEquals(4, regular.getCurrent());
        assertEquals(40, regular.getPercent());
        Achievement.Progress crowd = badge(s, Achievement.CROWD);
        assertTrue(crowd.isEarned());
        assertEquals(10, crowd.getCurrent(), "сверх цели не считается: «10 из 10», а не «12 из 10»");
        assertEquals(100, crowd.getPercent());
        assertTrue(badge(s, Achievement.FIRST_TAKE).isEarned());
        assertTrue(badge(s, Achievement.FIRST_WIN).isEarned());
        assertFalse(badge(s, Achievement.CHAMPION).isEarned());
        assertEquals(3, s.getEarnedCount());
    }

    @Test
    void winRateCountsOnlyVotedRounds() {
        // 10 раундов, из них 6 «По ролям» (без голосования): 2 победы из 4 параллельных — 50 %
        assertEquals(50, new PlayerStats(10, 2, 0, 0, 0, 0, 0, 6, 0).getWinRate());
        assertEquals(0, new PlayerStats(3, 0, 0, 0, 0, 0, 0, 3, 0).getWinRate(), "только «По ролям» — побед быть не может");
    }

    @Test
    void everyBadgeHasIconAndText() {
        for (Achievement a : Achievement.values()) {
            assertTrue(a.getGoal() > 0, a.name());
            assertFalse(a.getTitle().isBlank());
            assertFalse(a.getDescription().isBlank());
            assertTrue(a.getIcon().matches("(av|i|r)-[a-z]+"), "иконка из img/icons.svg: " + a.getIcon());
        }
        assertEquals(List.of(Achievement.values()).size(), new PlayerStats(99, 99, 99, 99, 99, 99, 99, 99, 99).getEarnedCount(),
                "все значки достижимы");
    }
}
