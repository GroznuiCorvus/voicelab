package com.voicelab.filters;

import java.io.IOException;
import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Защитные заголовки на каждый ответ (день 21).
 *   Content-Security-Policy — откуда странице можно брать скрипты, стили, картинки, видео и фреймы:
 *     только с самого сайта, шрифты Google и YouTube (плеер, превью); фреймы плееров VK Видео и Rutube, превью Rutube
 *     и постеры Кинопоиска (с 28.10.2026, скрипты этих сервисов не нужны). Встроенные скрипты запрещены — даже если
 *     в страницу попадёт чужой &lt;script&gt;, браузер его не выполнит (вторая линия защиты после c:out).
 *     Атрибуты style разрешены: цвета игроков задаются через style="--player:…" (значения из списка ProfileOptions).
 *     Проверочные страницы /test/* пишут проверки звука встроенным скриптом — для них разрешён 'unsafe-inline'.
 *   X-Content-Type-Options: nosniff — браузер не угадывает тип файла (загруженное «видео» не станет скриптом).
 *   X-Frame-Options: SAMEORIGIN и frame-ancestors 'self' — чужой сайт не встроит VoiceLab во фрейм (кликджекинг).
 *   Referrer-Policy — на другие сайты уходит только адрес сайта, без пути (ключ ссылки «Поделиться» не утечёт).
 *   Permissions-Policy — микрофон только для самого сайта, камера и геолокация не нужны.
 * Cookie сессии с SameSite=Lax задаётся в META-INF/context.xml (CookieProcessor Tomcat).
 */
@WebFilter("/*")
public class SecurityHeadersFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        resp.setHeader("Content-Security-Policy", policy(req));
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("X-Frame-Options", "SAMEORIGIN");
        resp.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        resp.setHeader("Permissions-Policy", "microphone=(self), camera=(), geolocation=()");
        chain.doFilter(request, response);
    }

    /** Политика для страницы; адрес WebSocket — тот же сервер (ws:// или wss://). */
    static String policy(HttpServletRequest req) {
        boolean test = req.getServletPath().startsWith("/test/");
        String host = req.getHeader("Host") == null ? "" : req.getHeader("Host").replaceAll("[^A-Za-z0-9.:\\-\\[\\]]", "");
        return "default-src 'self'; "
                + "script-src 'self' https://www.youtube.com" + (test ? " 'unsafe-inline'" : "") + "; "
                + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
                + "font-src 'self' https://fonts.gstatic.com; "
                + "img-src 'self' data: blob: https://i.ytimg.com https://pic.rtbcdn.ru https://pic.rutubelist.ru https://kinopoiskapiunofficial.tech; "
                + "media-src 'self' blob:; "
                + "connect-src 'self' blob: ws://" + host + " wss://" + host + "; "
                + "worker-src 'self'; "
                + "frame-src 'self' https://www.youtube.com https://www.youtube-nocookie.com https://vk.com https://vk.ru https://vkvideo.ru https://rutube.ru; "
                + "frame-ancestors 'self'; form-action 'self'; base-uri 'self'; object-src 'none'";
    }
}
