package com.voicelab.models;

import com.voicelab.util.ProfileOptions;
import com.voicelab.util.Ru;

/** Строка таблицы лидеров недели на главной (StatsDAO.weeklyLeaders). */
public class WeeklyLeader {

    private final int userId;
    private final String username;
    private final String avatar;
    private final String color;
    private final int points;
    private final int rounds;

    /**
     * @param userId   ID игрока
     * @param username логин
     * @param avatar   ключ аватара
     * @param color    цвет игрока
     * @param points   очков за неделю
     * @param rounds   раундов за неделю
     */
    public WeeklyLeader(int userId, String username, String avatar, String color, int points, int rounds) {
        this.userId = userId;
        this.username = username;
        this.avatar = ProfileOptions.safeAvatar(avatar);
        this.color = ProfileOptions.safeColor(color);
        this.points = points;
        this.rounds = rounds;
    }

    public int getUserId() { return userId; }
    public String getUsername() { return username; }
    public String getAvatar() { return avatar; }
    public String getColor() { return color; }
    public int getPoints() { return points; }
    public int getRounds() { return rounds; }
    public String getPointsText() { return Ru.plural(points, "очко", "очка", "очков"); }
    public String getRoundsText() { return Ru.plural(rounds, "раунд", "раунда", "раундов"); }
}
