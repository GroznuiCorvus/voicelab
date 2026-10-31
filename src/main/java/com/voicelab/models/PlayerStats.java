package com.voicelab.models;

import com.voicelab.util.Ru;

import java.util.ArrayList;
import java.util.List;

/**
 * Статистика игрока для профиля: считается запросом StatsDAO по раундам, голосам, дублям и лайкам.
 * Учитываются только раунды с итогами (фаза RESULTS или FINISHED).
 */
public class PlayerStats {

    private final int rounds;
    private final int wins;
    private final int points;
    private final int takes;
    private final int votes;
    private final int likes;
    private final int packs;
    private final int roleRounds;
    private final int effects;

    /**
     * @param rounds     сыграно раундов
     * @param wins       побед (больше всех голосов в параллельном раунде; при равенстве — победа у всех лидеров)
     * @param points     очков за все раунды
     * @param takes      записано дублей
     * @param votes      голосов за версии игрока
     * @param likes      лайков от других игроков на паки и озвучки игрока
     * @param packs      опубликовано паков
     * @param roleRounds раундов «По ролям»
     * @param effects    разных эффектов голоса в дублях (кроме «без эффекта»)
     */
    public PlayerStats(int rounds, int wins, int points, int takes, int votes, int likes, int packs, int roleRounds, int effects) {
        this.rounds = rounds;
        this.wins = wins;
        this.points = points;
        this.takes = takes;
        this.votes = votes;
        this.likes = likes;
        this.packs = packs;
        this.roleRounds = roleRounds;
        this.effects = effects;
    }

    public int getRounds() { return rounds; }
    public int getWins() { return wins; }
    public int getPoints() { return points; }
    public int getTakes() { return takes; }
    public int getVotes() { return votes; }
    public int getLikes() { return likes; }
    public int getPacks() { return packs; }
    public int getRoleRounds() { return roleRounds; }
    public int getEffects() { return effects; }

    /** Доля побед среди параллельных раундов (в «По ролям» голосования нет), %; 0 — побед ещё не было. */
    public int getWinRate() {
        int voted = rounds - roleRounds;
        return voted <= 0 ? 0 : Math.round(wins * 100f / voted);
    }

    public String getRoundsText() { return Ru.plural(rounds, "раунд", "раунда", "раундов"); }
    public String getWinsText() { return Ru.plural(wins, "победа", "победы", "побед"); }

    /** Все значки по порядку: полученные и с прогрессом до получения. */
    public List<Achievement.Progress> getAchievements() {
        List<Achievement.Progress> list = new ArrayList<>();
        for (Achievement a : Achievement.values()) list.add(a.of(this));
        return list;
    }

    /** Сколько значков уже получено. */
    public int getEarnedCount() {
        return (int) getAchievements().stream().filter(Achievement.Progress::isEarned).count();
    }
}
