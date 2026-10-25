package com.voicelab.controllers;

import com.voicelab.util.FileSignature;
import com.voicelab.util.UploadStorage;

import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Отдача загруженных файлов (день 11): GET /media/{video|poster|audio}/{uuid}.{расширение}.
 * Поддерживает Range-запросы (ответ 206 Partial Content): браузер запрашивает видео кусками
 * и без этого не может перематывать ролик и начинать воспроизведение с середины.
 * Отдаются только файлы из папки загрузок с именем-UUID (UploadStorage.resolve), поэтому «../» не сработает.
 * Готовые озвучки (папка export, день 19) здесь не отдаются: их видит не каждый вошедший — только через ExportController,
 * который сам проверяет права и вызывает send().
 */
@WebServlet("/media/*")
public class MediaServlet extends HttpServlet {

    private static final Pattern RANGE = Pattern.compile("^bytes=(\\d*)-(\\d*)$");
    private static final int BUFFER = 64 * 1024;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String url = req.getServletPath() + (req.getPathInfo() == null ? "" : req.getPathInfo());
        Optional<Path> found = url.startsWith("/media/export/") ? Optional.empty() : UploadStorage.resolve(url);
        if (!found.isPresent()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Файл не найден");
            return;
        }
        send(req, resp, found.get());
    }

    /** Отдать файл из хранилища с поддержкой Range — общий код с ExportController (день 19). */
    static void send(HttpServletRequest req, HttpServletResponse resp, Path file) throws IOException {
        long size = Files.size(file);
        resp.setContentType(FileSignature.contentType(FileSignature.extension(file.getFileName().toString())));
        resp.setHeader("Accept-Ranges", "bytes");
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("Cache-Control", "private, max-age=86400"); // имя-UUID не меняется, файл тоже

        // ===== Диапазон: «bytes=начало-конец», «bytes=начало-» или «bytes=-последние» =====
        long start = 0;
        long end = size - 1;
        String range = req.getHeader("Range");
        if (range != null) {
            Matcher m = RANGE.matcher(range.trim());
            if (m.matches() && !(m.group(1).isEmpty() && m.group(2).isEmpty())) {
                if (m.group(1).isEmpty()) {
                    start = Math.max(0, size - Long.parseLong(m.group(2)));    // последние N байт
                } else {
                    start = Long.parseLong(m.group(1));
                    if (!m.group(2).isEmpty()) end = Math.min(end, Long.parseLong(m.group(2)));
                }
                if (start > end || start >= size) {
                    resp.setHeader("Content-Range", "bytes */" + size);
                    resp.sendError(HttpServletResponse.SC_REQUESTED_RANGE_NOT_SATISFIABLE);
                    return;
                }
                resp.setStatus(HttpServletResponse.SC_PARTIAL_CONTENT);
                resp.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + size);
            }
            // несколько диапазонов через запятую не поддерживаем — отдаём файл целиком (так разрешает HTTP)
        }
        long length = end - start + 1;
        resp.setContentLengthLong(length);
        if ("HEAD".equals(req.getMethod())) {
            return;
        }

        try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
            in.seek(start);
            OutputStream out = resp.getOutputStream();
            byte[] buffer = new byte[BUFFER];
            long left = length;
            while (left > 0) {
                int n = in.read(buffer, 0, (int) Math.min(buffer.length, left));
                if (n < 0) break;
                out.write(buffer, 0, n);
                left -= n;
            }
        } catch (IOException e) {
            // зритель перемотал или закрыл страницу — браузер оборвал соединение, это не ошибка
        }
    }
}
