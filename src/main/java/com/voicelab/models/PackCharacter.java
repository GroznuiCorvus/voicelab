package com.voicelab.models;

import com.voicelab.util.Ru;

/**
 * Персонаж пака (таблица pack_characters): имя и цвет, которым подсвечиваются его реплики
 * в суфлёре и на таймлайне. В режиме «По ролям» каждый игрок озвучивает своего персонажа.
 */
public class PackCharacter {

    private int id;
    private int packId;
    private String name;
    private String color;      // #rrggbb
    private int sortOrder;

    // Не хранится — считается PackDAO по таблице pack_lines
    private int lineCount;

    public PackCharacter() {
    }

    public PackCharacter(String name, String color) {
        this.name = name;
        this.color = color;
    }

    public String getLinesText() { return Ru.plural(lineCount, "реплика", "реплики", "реплик"); }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getPackId() { return packId; }
    public void setPackId(int packId) { this.packId = packId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }

    public int getLineCount() { return lineCount; }
    public void setLineCount(int lineCount) { this.lineCount = lineCount; }

    @Override
    public String toString() {
        return "PackCharacter{id=" + id + ", name='" + name + "', color=" + color + ", lines=" + lineCount + "}";
    }
}
