package com.voicelab.filters;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.CRC32;
import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletContext;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Кэширование стилей, скриптов и картинок в браузере.
 * <p>
 * При запуске считается версия статики — контрольная сумма всех файлов css, js, img и lib; она лежит в атрибуте
 * приложения {@value #VERSION_ATTR}, и шапка с подвалом добавляют её к адресам: style.css?v=1a2b3c4d. Файл с текущей
 * версией в адресе браузер хранит год и не спрашивает сервер; после изменения файлов версия другая, адрес новый —
 * браузер скачает свежий файл. Без версии (например, иконки, которые подгружает JavaScript) — no-cache: браузер
 * каждый раз сверяет ETag и получает короткий ответ 304, если файл не менялся.
 */
@WebFilter({"/css/*", "/js/*", "/img/*", "/lib/*"})
public class StaticCacheFilter implements Filter {

    /** Атрибут приложения с версией статики — для ${applicationScope.assetVersion} в JSP. */
    public static final String VERSION_ATTR = "assetVersion";

    private static final String[] FOLDERS = {"/css/", "/js/", "/img/", "/lib/"};

    private String version;

    @Override
    public void init(FilterConfig config) {
        ServletContext ctx = config.getServletContext();
        version = checksum(ctx);
        ctx.setAttribute(VERSION_ATTR, version);
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        boolean versioned = version.equals(request.getParameter("v"));
        ((HttpServletResponse) resp).setHeader("Cache-Control", versioned ? "public, max-age=31536000, immutable" : "no-cache");
        chain.doFilter(req, resp);
    }

    // ======================== Версия статики ========================

    /** CRC32 по путям и содержимому всех файлов статики — 8 шестнадцатеричных цифр. */
    private static String checksum(ServletContext ctx) {
        Set<String> files = new TreeSet<>();
        for (String folder : FOLDERS) collect(ctx, folder, files);
        CRC32 crc = new CRC32();
        byte[] buf = new byte[8192];
        for (String path : files) {
            crc.update(path.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            try (InputStream in = ctx.getResourceAsStream(path)) {
                if (in == null) continue;
                for (int n; (n = in.read(buf)) > 0; ) crc.update(buf, 0, n);
            } catch (IOException e) {
                // файл не прочитался — версия всё равно получится, просто без него
            }
        }
        return String.format("%08x", crc.getValue());
    }

    private static void collect(ServletContext ctx, String folder, Set<String> out) {
        Set<String> paths = ctx.getResourcePaths(folder);
        if (paths == null) return;
        for (String p : paths) {
            if (p.endsWith("/")) collect(ctx, p, out);
            else out.add(p);
        }
    }
}
