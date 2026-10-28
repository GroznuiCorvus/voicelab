package com.voicelab.service;

import com.voicelab.util.JsonUtil;

import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Запросы к чужим API (Rutube, Кинопоиск): короткий тайм-аут, ответ JSON и кэш на час —
 * одинаковые поиски не тратят дневной лимит ключа и не ждут чужой сервер.
 */
final class ExternalApi {

    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final long CACHE_MS = 60 * 60 * 1000L;
    private static final int CACHE_MAX = 500;
    private static final int BODY_MAX = 512 * 1024;

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();

    private ExternalApi() {
    }

    /** Ответ чужого API: код и разобранный JSON (null, если тело не JSON). */
    static final class Reply {
        final int status;
        final Object json;

        Reply(int status, Object json) {
            this.status = status;
            this.json = json;
        }
    }

    private static final class Cached {
        final Reply reply;
        final long at;

        Cached(Reply reply, long at) {
            this.reply = reply;
            this.at = at;
        }
    }

    /**
     * GET-запрос за JSON. Удачные ответы (200) кэшируются на час по адресу.
     * @param url адрес
     * @param header имя заголовка с ключом API или null
     * @param value значение заголовка
     * @return код ответа и JSON
     * @throws IOException сервер не ответил или ответ слишком большой
     */
    static Reply getJson(String url, String header, String value) throws IOException {
        Cached hit = CACHE.get(url);
        if (hit != null && System.currentTimeMillis() - hit.at < CACHE_MS) {
            return hit.reply;
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT)
                .header("Accept", "application/json").header("User-Agent", "VoiceLab/1.0");
        if (header != null) {
            b.header(header, value);
        }
        HttpResponse<String> resp;
        try {
            resp = CLIENT.send(b.GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("запрос прерван", e);
        }
        if (resp.body().length() > BODY_MAX) {
            throw new IOException("слишком большой ответ");
        }
        Object json;
        try {
            json = JsonUtil.parse(resp.body());
        } catch (IllegalArgumentException e) {
            json = null;
        }
        Reply reply = new Reply(resp.statusCode(), json);
        if (resp.statusCode() == 200) {
            if (CACHE.size() >= CACHE_MAX) {
                Iterator<String> it = CACHE.keySet().iterator();
                if (it.hasNext()) {
                    CACHE.remove(it.next());
                }
            }
            CACHE.put(url, new Cached(reply, System.currentTimeMillis()));
        }
        return reply;
    }

    /**
     * Параметр из conf/voicelab.properties сервера Tomcat (там же, где uploads.dir).
     * @param name имя параметра
     * @return значение без пробелов по краям или null
     */
    static String config(String name) {
        String base = System.getProperty("catalina.base", System.getProperty("java.io.tmpdir"));
        Path file = Paths.get(base, "conf", "voicelab.properties");
        if (!Files.exists(file)) {
            return null;
        }
        Properties p = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(reader);
        } catch (IOException e) {
            return null;
        }
        String value = p.getProperty(name);
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    /** Строка из разобранного JSON или null. */
    static String str(Object map, String key) {
        Object v = map instanceof Map ? ((Map<?, ?>) map).get(key) : null;
        if (v instanceof Double && (Double) v == Math.rint((Double) v)) {
            return String.valueOf(((Double) v).longValue());     // числа JsonUtil отдаёт как Double: 364.0 → «364»
        }
        return v == null ? null : String.valueOf(v);
    }
}
