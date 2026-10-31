package com.voicelab.models;

import java.util.function.ToIntFunction;

/**
 * Значки игрока. Значок не хранится в базе: он считается по статистике (PlayerStats) при каждом показе профиля,
 * поэтому всегда совпадает с тем, что игрок на самом деле сделал, и не требует отдельной таблицы.
 */
public enum Achievement {

    FIRST_TAKE("Первый дубль", "Запишите первую реплику", "av-mic", 1, PlayerStats::getTakes),
    REGULAR("Завсегдатай", "Сыграйте 10 раундов", "i-play", 10, PlayerStats::getRounds),
    FIRST_WIN("Первая победа", "Наберите больше всех голосов в раунде", "av-star", 1, PlayerStats::getWins),
    CHAMPION("Чемпион", "Победите в 5 раундах", "av-bolt", 5, PlayerStats::getWins),
    CROWD("Любимец публики", "Получите 10 голосов за свои версии", "r-clap", 10, PlayerStats::getVotes),
    TRENDING("В тренде", "Соберите 10 лайков на паки и озвучки", "i-heart", 10, PlayerStats::getLikes),
    AUTHOR("Автор", "Опубликуйте свой пак", "av-clapper", 1, PlayerStats::getPacks),
    ACTOR("Актёр", "Сыграйте 5 раундов «По ролям»", "av-masks", 5, PlayerStats::getRoleRounds),
    MANY_VOICES("Сто голосов", "Попробуйте 4 разных эффекта голоса", "av-wave", 4, PlayerStats::getEffects);

    private final String title;
    private final String description;
    private final String icon;
    private final int goal;
    private final ToIntFunction<PlayerStats> value;

    Achievement(String title, String description, String icon, int goal, ToIntFunction<PlayerStats> value) {
        this.title = title;
        this.description = description;
        this.icon = icon;
        this.goal = goal;
        this.value = value;
    }

    public String getTitle() { return title; }
    public String getDescription() { return description; }
    /** Иконка из img/icons.svg. */
    public String getIcon() { return icon; }
    public int getGoal() { return goal; }
    public String getCode() { return name(); }

    /** Значок с прогрессом конкретного игрока. */
    public Progress of(PlayerStats stats) {
        return new Progress(this, Math.min(goal, value.applyAsInt(stats)));
    }

    /** Значок и сколько до него осталось. */
    public static final class Progress {
        private final Achievement achievement;
        private final int current;

        Progress(Achievement achievement, int current) {
            this.achievement = achievement;
            this.current = current;
        }

        public Achievement getAchievement() { return achievement; }
        /** Сделано, но не больше цели: «3 из 10». */
        public int getCurrent() { return current; }
        public boolean isEarned() { return current >= achievement.goal; }
        /** Заполнение полосы прогресса, 0–100. */
        public int getPercent() { return current * 100 / achievement.goal; }
    }
}
