package com.voicelab.testpages;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.servlet.http.HttpServletRequest;

/**
 * Общие HTTP-запросы «как из браузера» для проверочных страниц /test/auth и /test/roomcontroller.
 * Перенаправления не выполняются автоматически — проверяется сам ответ (код и адрес Location).
 */
final class TestHttp {

    /** Ответ сервера: код, тело страницы, адрес перенаправления и cookie сессии (если выдана). */
    static final class Reply {
        final int status;
        final String body;
        final String location;
        final String cookie;

        Reply(int status, String body, String location, String cookie) {
            this.status = status;
            this.body = body;
            this.location = location;
            this.cookie = cookie;
        }
    }

    private TestHttp() {
    }

    /** Адрес приложения, например http://localhost:8080/VoiceLab */
    static String base(HttpServletRequest req) {
        return "http://localhost:" + req.getLocalPort() + req.getContextPath();
    }

    // ======================== HTTP-запросы «как из браузера» ========================

    static Reply get(String url, String sessionCookie) throws IOException {
        HttpURLConnection con = open(url, sessionCookie);
        return read(con);
    }

    static Reply post(String url, String sessionCookie, String... nameValue) throws IOException {
        StringBuilder form = new StringBuilder();
        for (int i = 0; i < nameValue.length; i += 2) {
            if (form.length() > 0) form.append('&');
            form.append(URLEncoder.encode(nameValue[i], "UTF-8")).append('=')
                    .append(URLEncoder.encode(nameValue[i + 1], "UTF-8"));
        }
        HttpURLConnection con = open(url, sessionCookie);
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        try (OutputStream os = con.getOutputStream()) {
            os.write(form.toString().getBytes(StandardCharsets.UTF_8));
        }
        return read(con);
    }

    /** Ответ с телом в байтах и заголовками — для проверки файлов (день 19). */
    static final class Raw {
        final int status;
        final byte[] body;
        private final HttpURLConnection con;

        Raw(int status, byte[] body, HttpURLConnection con) {
            this.status = status;
            this.body = body;
            this.con = con;
        }

        String header(String name) {
            return con.getHeaderField(name);
        }
    }

    /** GET файла; range — заголовок Range («bytes=0-3») или null. */
    static Raw raw(String url, String sessionCookie, String range) throws IOException {
        HttpURLConnection con = open(url, sessionCookie);
        if (range != null) con.setRequestProperty("Range", range);
        int status = con.getResponseCode();
        InputStream in = status >= 400 ? con.getErrorStream() : con.getInputStream();
        byte[] body = in == null ? new byte[0] : in.readAllBytes();
        con.disconnect();
        return new Raw(status, body, con);
    }

    /** POST multipart/form-data, как FormData из браузера: поля {имя, значение} и один файл в поле «file». */
    static Reply multipart(String url, String sessionCookie, String[][] fields, String fileName, String mime, byte[] data) throws IOException {
        String boundary = "----VoiceLab" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (String[] f : fields) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + f[0] + "\"\r\n\r\n" + f[1] + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\nContent-Type: "
                + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(data);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpURLConnection con = open(url, sessionCookie);
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        try (OutputStream os = con.getOutputStream()) {
            body.writeTo(os);
        }
        return read(con);
    }

    /** Входит под пользователем и возвращает cookie его сессии. */
    static String login(String base, String login, String password) throws IOException {
        Reply r = post(base + "/login", null, "login", login, "password", password);
        if (r.status != 302 || r.cookie == null) {
            throw new IOException("Не удалось войти как " + login + " (код " + r.status + ")");
        }
        return r.cookie;
    }

    // ======================== Оформление проверочных страниц ========================

    static void begin(PrintWriter out, String title, String heading) {
        out.println("<!DOCTYPE html><html><head><meta charset='UTF-8'><title>" + esc(title) + "</title>"
                + "<style>body{font-family:Arial;background:#1e1e1e;color:#eee;padding:20px}"
                + "table{border-collapse:collapse}td,th{border:1px solid #555;padding:6px 10px}"
                + ".ok{color:#7c4}.fail{color:#e55}</style></head><body>");
        out.println("<h2>" + esc(heading) + "</h2>");
    }

    static void step(PrintWriter out, String text, boolean ok) {
        out.println("<li class='" + (ok ? "ok" : "fail") + "'>" + (ok ? "✔ " : "✘ ") + esc(text) + "</li>");
    }

    static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ======================== Вспомогательные методы ========================

    private static HttpURLConnection open(String url, String sessionCookie) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setInstanceFollowRedirects(false);
        con.setConnectTimeout(5000);
        con.setReadTimeout(120000);   // расшифровка речи точной моделью (/test/speech) идёт до минуты
        if (sessionCookie != null) {
            con.setRequestProperty("Cookie", sessionCookie);
        }
        return con;
    }

    private static Reply read(HttpURLConnection con) throws IOException {
        try {
            int status = con.getResponseCode();
            InputStream in = status >= 400 ? con.getErrorStream() : con.getInputStream();
            String body = "";
            if (in != null) {
                try (InputStream is = in) {
                    ByteArrayOutputStream buf = new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    int n;
                    while ((n = is.read(chunk)) != -1) {
                        buf.write(chunk, 0, n);
                    }
                    body = new String(buf.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            return new Reply(status, body, path(con.getHeaderField("Location")), sessionCookie(con));
        } finally {
            con.disconnect();
        }
    }

    /** Location может прийти полным адресом — оставляем путь: /VoiceLab/home */
    private static String path(String location) throws IOException {
        if (location == null || !location.startsWith("http")) {
            return location;
        }
        return new URL(location).getFile();
    }

    /** "JSESSIONID=..." из заголовков Set-Cookie или null. */
    private static String sessionCookie(HttpURLConnection con) {
        List<String> cookies = con.getHeaderFields().get("Set-Cookie");
        if (cookies == null) {
            return null;
        }
        for (String c : cookies) {
            if (c.startsWith("JSESSIONID=")) {
                int semicolon = c.indexOf(';');
                return semicolon > 0 ? c.substring(0, semicolon) : c;
            }
        }
        return null;
    }
}
