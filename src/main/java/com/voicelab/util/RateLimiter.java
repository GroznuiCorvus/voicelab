package com.voicelab.util;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ограничение частоты попыток (день 21): не больше max событий за окно windowMs на один ключ
 * (логин, ID пользователя, подключение). Скользящее окно — хранятся моменты последних событий.
 * Используется против подбора пароля (5 неудачных входов за 10 минут), кода лобби (10 неверных кодов в минуту)
 * и потока сообщений по WebSocket.
 */
public final class RateLimiter {

    private static final int CLEANUP_EVERY = 1000;

    private final int max;
    private final long windowMs;
    private final Map<String, Deque<Long>> events = new ConcurrentHashMap<>();
    private int calls;

    public RateLimiter(int max, long windowMs) {
        this.max = max;
        this.windowMs = windowMs;
    }

    /** Исчерпан ли лимит для ключа сейчас (событие не записывается). */
    public boolean isLimited(String key) {
        return isLimited(key, System.currentTimeMillis());
    }

    /** То же, что isLimited(key), на заданный момент (для проверок). */
    public boolean isLimited(String key, long now) {
        Deque<Long> q = events.get(key);
        if (q == null) return false;
        synchronized (q) {
            trim(q, now);
            return q.size() >= max;
        }
    }

    /** Записать событие (например, неудачный вход). */
    public void record(String key) {
        record(key, System.currentTimeMillis());
    }

    /** То же, что record(key), на заданный момент (для проверок). */
    public void record(String key, long now) {
        Deque<Long> q = events.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            trim(q, now);
            q.addLast(now);
        }
        if (++calls % CLEANUP_EVERY == 0) cleanup(now);
    }

    /** Проверить и сразу записать: true — можно, false — лимит исчерпан (событие не записано). */
    public boolean tryAcquire(String key) {
        long now = System.currentTimeMillis();
        if (isLimited(key, now)) return false;
        record(key, now);
        return true;
    }

    /** Забыть ключ — например, после удачного входа. */
    public void reset(String key) {
        events.remove(key);
    }

    /** Через сколько миллисекунд освободится место (0 — уже можно). */
    public long retryAfterMs(String key) {
        Deque<Long> q = events.get(key);
        if (q == null) return 0;
        synchronized (q) {
            long now = System.currentTimeMillis();
            trim(q, now);
            return q.size() < max ? 0 : q.peekFirst() + windowMs - now;
        }
    }

    private void trim(Deque<Long> q, long now) {
        while (!q.isEmpty() && now - q.peekFirst() >= windowMs) q.pollFirst();
    }

    /** Пустые очереди удаляются, чтобы карта не росла бесконечно. */
    private void cleanup(long now) {
        events.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                trim(e.getValue(), now);
                return e.getValue().isEmpty();
            }
        });
    }
}
