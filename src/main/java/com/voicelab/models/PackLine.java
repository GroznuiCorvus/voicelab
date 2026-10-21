package com.voicelab.models;

import java.util.Locale;

/**
 * Реплика пака (таблица pack_lines): персонаж, тайм-коды от начала фрагмента и текст для суфлёра.
 * По этой разметке работают суфлёр, запись дублей и оба игровых режима.
 */
public class PackLine {

    private int id;
    private int packId;
    private int characterId;
    private double startTime;   // сек от начала фрагмента
    private double endTime;
    private String text;
    private int lineOrder;

    // Не хранится в pack_lines — подставляется через JOIN с pack_characters
    private String character;
    private String color;

    public PackLine() {
    }

    public PackLine(int characterId, double startTime, double endTime, String text) {
        this.characterId = characterId;
        this.startTime = startTime;
        this.endTime = endTime;
        this.text = text;
    }

    /** Тайм-код «м:сс.д» для таблицы реплик. */
    public static String timecode(double sec) {
        int whole = (int) sec;
        return String.format(Locale.ROOT, "%d:%02d.%d", whole / 60, whole % 60, (int) Math.round((sec - whole) * 10) % 10);
    }

    public String getStartText() { return timecode(startTime); }
    public String getEndText() { return timecode(endTime); }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getPackId() { return packId; }
    public void setPackId(int packId) { this.packId = packId; }

    public int getCharacterId() { return characterId; }
    public void setCharacterId(int characterId) { this.characterId = characterId; }

    public double getStartTime() { return startTime; }
    public void setStartTime(double startTime) { this.startTime = startTime; }

    public double getEndTime() { return endTime; }
    public void setEndTime(double endTime) { this.endTime = endTime; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }

    public int getLineOrder() { return lineOrder; }
    public void setLineOrder(int lineOrder) { this.lineOrder = lineOrder; }

    public String getCharacter() { return character; }
    public void setCharacter(String character) { this.character = character; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    @Override
    public String toString() {
        return "PackLine{#" + lineOrder + " " + character + " " + getStartText() + "–" + getEndText() + " «" + text + "»}";
    }
}
