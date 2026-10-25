package com.voicelab.lobby;

import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.util.JsonUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * Роли режима «По ролям» в одном лобби (день 18): какой персонаж пака у какого игрока.
 *  - Игрок берёт свободного персонажа сам (кто первый); взяв другого, освобождает прежнего — у игрока одна роль.
 *  - Ведущий переназначает роль любому игроку или снимает её; «Случайно» раздаёт роли заново.
 *  - При начале игры (fillFree) игроки без роли получают свободных персонажей; кому не хватило — смотрят раунд зрителями,
 *    а персонажи без игрока звучат оригинальным голосом.
 * Объект принадлежит LobbyState и вызывается только из его синхронизированных методов.
 */
final class RoleAssignmentService {

    /** Персонаж пака: только то, что нужно лобби. */
    private static final class Character {
        final int id;
        final String name;
        final String color;
        final int lines;

        Character(PackCharacter c) {
            this.id = c.getId();
            this.name = c.getName();
            this.color = c.getColor();
            this.lines = c.getLineCount();
        }
    }

    private final List<Character> characters = new ArrayList<>();
    private final Map<Integer, Integer> roles = new LinkedHashMap<>();   // ID персонажа → ID игрока

    /** Новый пак (или режим) — роли раздаются заново. */
    void reset(Pack pack) {
        characters.clear();
        roles.clear();
        if (pack != null && pack.getCharacters() != null) pack.getCharacters().forEach(c -> characters.add(new Character(c)));
    }

    // ======================== Действия ========================

    /** Игрок берёт свободного персонажа; прежняя роль игрока освобождается. */
    void claim(int userId, int characterId) {
        require(characterId);
        Integer owner = roles.get(characterId);
        if (owner != null && owner == userId) return;
        if (owner != null) throw new LobbyException("Эту роль уже взял другой игрок");
        release(userId);
        roles.put(characterId, userId);
    }

    /** Игрок отказывается от роли (или вышел из лобби). */
    void release(int userId) {
        roles.values().removeIf(u -> u == userId);
    }

    /** Ведущий отдаёт персонажа игроку (у того прежняя роль освобождается) или снимает роль (userId = null). */
    void assign(int characterId, Integer userId) {
        require(characterId);
        if (userId == null) {
            roles.remove(characterId);
            return;
        }
        release(userId);
        roles.put(characterId, userId);
    }

    /** «Случайно»: игроки и персонажи перемешиваются, каждому игроку — по роли, пока хватает персонажей. */
    void random(List<Integer> players, Random rnd) {
        roles.clear();
        List<Integer> who = new ArrayList<>(players);
        List<Character> what = new ArrayList<>(characters);
        Collections.shuffle(who, rnd);
        Collections.shuffle(what, rnd);
        for (int i = 0; i < Math.min(who.size(), what.size()); i++) roles.put(what.get(i).id, who.get(i));
    }

    /** При начале игры: игроки без роли по порядку входа получают свободных персонажей в порядке пака. */
    void fillFree(List<Integer> players) {
        List<Integer> free = players.stream().filter(p -> !roles.containsValue(p)).collect(Collectors.toList());
        for (Character c : characters) {
            if (free.isEmpty()) break;
            if (!roles.containsKey(c.id)) roles.put(c.id, free.remove(0));
        }
    }

    /** Оставить роли только игрокам из списка (остальные вышли или стали не нужны). */
    void keepOnly(List<Integer> players) {
        roles.values().removeIf(u -> !players.contains(u));
    }

    // ======================== Чтение ========================

    /** Копия ролей: ID персонажа → ID игрока. */
    Map<Integer, Integer> roles() {
        return new LinkedHashMap<>(roles);
    }

    Integer characterOf(int userId) {
        return roles.entrySet().stream().filter(e -> e.getValue() == userId).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    /** Персонажи для страницы лобби: [{"id","name","color","lines","player"}], player = null — роль свободна. */
    String toJson() {
        return characters.stream().map(c -> "{\"id\":" + c.id + ",\"name\":" + JsonUtil.quote(c.name)
                + ",\"color\":" + JsonUtil.quote(c.color) + ",\"lines\":" + c.lines
                + ",\"player\":" + (roles.containsKey(c.id) ? String.valueOf(roles.get(c.id)) : "null") + "}")
                .collect(Collectors.joining(",", "[", "]"));
    }

    private void require(int characterId) {
        if (characters.stream().noneMatch(c -> c.id == characterId)) throw new LobbyException("В этом паке нет такого персонажа");
    }
}
