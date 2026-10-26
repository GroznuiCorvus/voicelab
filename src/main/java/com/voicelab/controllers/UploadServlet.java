package com.voicelab.controllers;

import com.voicelab.models.User;
import com.voicelab.util.FileSignature;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.UploadStorage;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

/**
 * Загрузка файлов для создателя паков (день 11).
 *   POST /upload?kind=video  — видео MP4 или WebM, до 100 МБ
 *   POST /upload?kind=poster — превью-кадр PNG или JPEG, до 5 МБ (кадр видео, нарисованный на canvas)
 *   POST /upload?kind=audio  — фоновая дорожка без голосов MP3 или WAV, до 20 МБ
 * Файл в поле «file» (multipart/form-data). Проверяются расширение, MIME-тип и первые байты файла —
 * переименованная программа не пройдёт. Ответ — JSON с адресом /media/... для плеера и формы пака.
 * Загружать может игрок (не гость); адреса своих загрузок запоминаются в сессии,
 * и PackController принимает в паке только их — чужой файл к своему паку не прикрепить.
 */
@WebServlet("/upload")
@MultipartConfig(fileSizeThreshold = 1024 * 1024, maxFileSize = 100L * 1024 * 1024, maxRequestSize = 101L * 1024 * 1024)
public class UploadServlet extends HttpServlet {

    static final String SESSION_UPLOADS = "uploads";

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        User user = AuthController.currentUser(req);
        if (!user.canManageRooms()) {
            error(resp, HttpServletResponse.SC_FORBIDDEN, "Гостевой пользователь не может загружать файлы");
            return;
        }
        UploadStorage.Kind kind;
        try {
            kind = UploadStorage.Kind.valueOf(String.valueOf(req.getParameter("kind")).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            kind = null;
        }
        // Здесь — только файлы создателя паков. Дубли (TAKE) и готовые озвучки (EXPORT) принимают свои контроллеры
        // с проверкой раунда; без этого условия их папки можно было заполнять в обход проверок (найдено на 21-й день).
        if (kind != UploadStorage.Kind.VIDEO && kind != UploadStorage.Kind.POSTER && kind != UploadStorage.Kind.AUDIO) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Неизвестный вид файла");
            return;
        }

        // ===== Размер: больше 100 МБ сервер отклоняет ещё до чтения файла (по Content-Length) =====
        Part part;
        try {
            part = req.getPart("file");
        } catch (IllegalStateException e) {
            error(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE,
                    "Файл больше " + UploadStorage.Kind.VIDEO.maxMegabytes() + " МБ");
            return;
        } catch (ServletException e) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Файл не передан");
            return;
        }
        if (part == null || part.getSize() == 0) {
            error(resp, HttpServletResponse.SC_BAD_REQUEST, "Выберите файл");
            return;
        }
        if (part.getSize() > kind.maxBytes) {
            error(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "Файл больше " + kind.maxMegabytes() + " МБ");
            return;
        }

        // ===== Тип: расширение, MIME-тип от браузера и сигнатура должны совпасть =====
        String ext = FileSignature.extension(part.getSubmittedFileName());
        String mime = part.getContentType() == null ? "" : part.getContentType().toLowerCase(Locale.ROOT);
        String expectedMime = kind == UploadStorage.Kind.VIDEO ? "video/" : kind == UploadStorage.Kind.POSTER ? "image/" : "audio/";
        String typeError = "Нужен файл " + kind.extensionsText();
        if (!kind.allows(ext) || !mime.startsWith(expectedMime)) {
            error(resp, HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, typeError);
            return;
        }
        byte[] head = new byte[FileSignature.HEAD_BYTES];
        int read;
        try (InputStream in = part.getInputStream()) {
            read = in.readNBytes(head, 0, head.length);
        }
        Optional<String> real = FileSignature.detect(head, read);
        if (!real.isPresent() || !real.get().equals(ext)) {
            error(resp, HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE,
                    "Содержимое файла не похоже на " + ext.toUpperCase(Locale.ROOT) + ". " + typeError);
            return;
        }

        String url;
        long size = part.getSize();
        try (InputStream in = part.getInputStream()) {
            url = UploadStorage.save(kind, ext, in);
        } finally {
            part.delete(); // временный файл Tomcat
        }
        uploads(req.getSession()).add(url);
        resp.setStatus(HttpServletResponse.SC_CREATED);
        json(resp, "{\"url\":" + JsonUtil.quote(url) + ",\"kind\":" + JsonUtil.quote(kind.folder)
                + ",\"size\":" + size + "}");
    }

    /** Адреса файлов, загруженных в этой сессии (только их можно прикрепить к паку). */
    @SuppressWarnings("unchecked")
    static Set<String> uploads(HttpSession session) {
        synchronized (session) {
            Set<String> set = (Set<String>) session.getAttribute(SESSION_UPLOADS);
            if (set == null) {
                set = Collections.synchronizedSet(new HashSet<>());
                session.setAttribute(SESSION_UPLOADS, set);
            }
            return set;
        }
    }

    private static void error(HttpServletResponse resp, int status, String message) throws IOException {
        resp.setStatus(status);
        json(resp, "{\"error\":" + JsonUtil.quote(message) + "}");
    }

    private static void json(HttpServletResponse resp, String body) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(body);
    }
}
