package com.voicelab.testpages;

import static com.voicelab.testpages.TestHttp.step;

import com.voicelab.testpages.TestHttp.Raw;
import com.voicelab.testpages.TestHttp.Reply;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.dao.VoteDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.PackLine;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.User;
import com.voicelab.models.Vote;
import com.voicelab.util.DBConnection;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.UploadStorage;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 21: http://localhost:8080/VoiceLab/test/security
 * Типичные атаки на приложение «как из браузера злоумышленника»: SQL-инъекции в полях поиска и входа, XSS в названиях,
 * репликах, описании и логинах, права ролей, загрузка файлов (подмена типа, размер, «../», чужая папка, Range за
 * пределами файла), подбор пароля и кода лобби, защитные заголовки и cookie, WebSocket (без входа, мусор, поток).
 * Всё временное в конце удаляется, счётчики попыток сбрасываются.
 */
@WebServlet("/test/security")
public class SecurityTestServlet extends HttpServlet {

    private static final int YT_PACK = 8;
    private static final String XSS = "<script>alert('xss')</script>";

    private final UserDAO userDAO = new UserDAO();
    private final PackDAO packDAO = new PackDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final RoundDAO roundDAO = new RoundDAO();

    @Override
    @SuppressWarnings("unchecked")
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест безопасности", "День 21 — проверка безопасности");

        String base = TestHttp.base(req);
        String ws = base.replaceFirst("^http", "ws");
        List<User> temps = new ArrayList<>();
        List<Room> rooms = new ArrayList<>();
        List<String> files = new ArrayList<>();
        List<TestWsClient> clients = new ArrayList<>();
        int packId = 0;
        try {
            long stamp = System.currentTimeMillis() % 1_000_000;
            User bad = temp("intruder" + stamp, temps), brute = temp("brute" + stamp, temps);
            User vm = userDAO.findByUsername("VoiceMaster").get();
            int usersBefore = userDAO.count();
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String guestS = TestHttp.login(base, "Viewer_01", "guest123");
            String badS = TestHttp.login(base, bad.getUsername(), "secret123");

            // ================= SQL-инъекции =================
            out.println("<h3>SQL-инъекции: все запросы через PreparedStatement</h3><ol>");
            String[] payloads = {"' OR 1=1 -- ", "%' UNION SELECT id, username, password_hash FROM users -- ", "\"; DROP TABLE users; --"};
            boolean catalogSafe = true;
            for (String p : payloads) {
                Reply r = TestHttp.get(base + "/api/packs?q=" + enc(p), vmS);
                catalogSafe &= r.status == 200 && num(json(r).get("total")) == 0 && !r.body.contains("pbkdf2");
            }
            step(out, "Поиск в каталоге: «' OR 1=1 --», UNION SELECT и «; DROP TABLE» → 200 и 0 паков, хэшей паролей в ответе нет", catalogSafe);
            Reply rooms1 = TestHttp.get(base + "/rooms?q=" + enc("' OR '1'='1"), vmS);
            Reply admin1 = TestHttp.get(base + "/admin?tab=users&q=" + enc("' OR 1=1 -- "), adS);
            Reply users1 = TestHttp.get(base + "/api/users/search?q=" + enc("a' OR 'a'='a"), vmS);
            Reply log1 = TestHttp.get(base + "/admin?tab=log&q=" + enc("%' OR 1=1 -- "), adS);
            step(out, "Поиск комнат, пользователей в /admin и журнала, подсказка логинов: инъекция ищется как обычный текст — ничего не найдено, ошибок нет",
                    rooms1.status == 200 && admin1.status == 200 && admin1.body.contains("Найдено: <span class=\"num\">0</span>")
                            && users1.status == 200 && ((List<Object>) json(users1).get("items")).isEmpty() && log1.status == 200);
            Reply login1 = TestHttp.post(base + "/login", null, "login", "Admin_Yuhnik' -- ", "password", "x");
            Reply login2 = TestHttp.post(base + "/login", null, "login", "' OR '1'='1", "password", "' OR '1'='1");
            // страница входа (JSP) заводит пустую сессию — проверяем, что она не даёт доступа
            boolean noAccess1 = login1.cookie == null || TestHttp.get(base + "/home", login1.cookie).status == 302;
            boolean noAccess2 = login2.cookie == null || TestHttp.get(base + "/home", login2.cookie).status == 302;
            step(out, "Вход с «Admin_Yuhnik' --» и «' OR '1'='1» → «Неверный логин или пароль», в приложение не пускает",
                    login1.status == 200 && login1.body.contains("Неверный логин или пароль") && noAccess1
                            && login2.status == 200 && login2.body.contains("Неверный логин или пароль") && noAccess2);
            step(out, "Таблицы на месте: пользователей " + userDAO.count() + " (было " + usersBefore + ")", userDAO.count() == usersBefore);

            // ================= XSS =================
            out.println("</ol><h3>XSS: пользовательский текст выводится через c:out и textContent</h3><ol>");
            Pack pack = new Pack(vm.getId(), XSS, "<img src=x onerror=alert(1)>", "WhWc3b3KhnY", 40, 70);
            pack.setStatus(Pack.Status.PUBLISHED);
            packId = packDAO.createWithContent(pack, Arrays.asList(new PackCharacter("<b>Злодей</b>", "#ff6fb1")),
                    Arrays.asList(new PackLine(0, 1.0, 3.0, "<svg onload=alert(1)>")));
            Reply packPage = TestHttp.get(base + "/packs/" + packId, vmS);
            step(out, "Страница пака: название, фильм, персонаж и реплика с HTML показаны текстом (&lt;script&gt;), тегов в разметке нет",
                    packPage.status == 200 && packPage.body.contains("&lt;script&gt;alert(&#039;xss&#039;)&lt;/script&gt;")
                            && !packPage.body.contains(XSS) && !packPage.body.contains("<img src=x") && !packPage.body.contains("<svg onload"));
            Reply home = TestHttp.get(base + "/home?q=" + enc("alert"), vmS);
            Reply api = TestHttp.get(base + "/api/packs?q=" + enc("alert"), vmS);
            step(out, "Каталог: в HTML — &lt;script&gt;, в JSON — \\u003cscript\\u003e (ответ нельзя открыть как HTML со скриптом)",
                    home.body.contains("&lt;script&gt;") && !home.body.contains(XSS) && api.body.contains("\\u003cscript\\u003e") && !api.body.contains("<script>"));
            TestHttp.post(base + "/profile", badS, "action", "profile", "avatar", "mic", "playerColor", "#5b9dff", "bio", "</textarea><script>alert(1)</script>");
            Reply profile = TestHttp.get(base + "/profile", badS);
            Reply color = TestHttp.post(base + "/profile", badS, "action", "profile", "avatar", "mic", "playerColor", "red;}</style><script>alert(1)</script>", "bio", "");
            step(out, "Описание «о себе» со скриптом показано текстом; цвет игрока не из списка не принимается (он попадает в style=\"--player\")",
                    !profile.body.contains("</textarea><script>") && profile.body.contains("&lt;/textarea&gt;&lt;script&gt;")
                            && color.status == 200 && !userDAO.findById(bad.getId()).get().getPlayerColor().contains("script"));
            Reply reg = TestHttp.post(base + "/register", null, "username", "<script>x", "email", "x" + stamp + "@voicelab.test", "password", "secret123", "confirm", "secret123");
            step(out, "Логин с HTML при регистрации не принимается (только буквы, цифры и _)", reg.status == 200 && !userDAO.existsByUsername("<script>x"));
            Room chatRoom = room(vm, rooms);
            TestWsClient chat = TestWsClient.open(ws + "/ws/lobby/" + chatRoom.getJoinCode(), vmS);
            clients.add(chat);
            chat.await("state", m -> true);
            chat.send("{\"type\":\"chat\",\"text\":\"<img src=x onerror=alert(1)>\"}");
            Map<String, Object> st = chat.await("state", m -> ((List<Object>) m.get("chat")).stream().anyMatch(x -> String.valueOf(((Map<String, Object>) x).get("text")).contains("onerror")));
            String lobbyJs = new String(TestHttp.raw(base + "/js/lobby.js", null, null).body, StandardCharsets.UTF_8);
            step(out, "Чат лобби: текст хранится как есть и уходит в JSON, а lobby.js выводит его через textContent — тег не выполнится",
                    st != null && lobbyJs.contains("text.textContent = m.text;") && !lobbyJs.contains("innerHTML = m.text"));

            // ================= Права ролей =================
            out.println("</ol><h3>Права ролей проверяются на сервере</h3><ol>");
            Reply gLobby = TestHttp.post(base + "/lobby/new", guestS);
            Reply gPack = TestHttp.get(base + "/packs/new", guestS);
            Reply gUpload = TestHttp.multipart(base + "/upload", guestS, new String[][]{{"kind", "video"}}, "a.mp4", "video/mp4", mp4());
            step(out, "Гость не создаёт лобби (" + gLobby.status + "), не открывает создание пака (" + gPack.status + ") и не загружает файлы (" + gUpload.status + ")",
                    gLobby.status == 403 && gPack.status == 403 && gUpload.status == 403);
            Reply foreignMarkup = TestHttp.post(base + "/packs/markup?id=" + packId, badS);
            Reply foreignDelete = TestHttp.post(base + "/packs/delete", badS, "id", String.valueOf(packId));
            step(out, "Игрок не меняет чужой пак: разметка → " + foreignMarkup.status + ", удаление → " + foreignDelete.status,
                    foreignMarkup.status == 403 && foreignDelete.status == 403 && packDAO.findById(packId, 0).isPresent());
            int roundId = roundDAO.create(new Round(chatRoom.getId(), YT_PACK, Round.GameMode.PARALLEL));
            roundDAO.addPlayer(roundId, vm.getId(), null);
            int lineId = packDAO.findLines(YT_PACK).get(0).getId();
            Reply foreignTake = TestHttp.multipart(base + "/api/takes", badS, new String[][]{{"roundId", String.valueOf(roundId)},
                    {"lineId", String.valueOf(lineId)}, {"durationMs", "2000"}, {"effect", "NONE"}}, "take.webm", "audio/webm", webm(20_000));
            boolean modelStops, dbStops;
            try {
                new VoteDAO().vote(new Vote(roundId, vm.getId(), vm.getId()));
                modelStops = false;
            } catch (IllegalArgumentException | SQLException e) {
                modelStops = true;
            }
            try (Connection con = DBConnection.getConnection();
                 PreparedStatement ps = con.prepareStatement("INSERT INTO votes (round_id, voter_id, target_id) VALUES (?, ?, ?)")) {
                ps.setInt(1, roundId);
                ps.setInt(2, vm.getId());
                ps.setInt(3, vm.getId());
                ps.executeUpdate();
                dbStops = false;
            } catch (SQLException e) {
                dbStops = true;
            }
            boolean selfVote = !(modelStops && dbStops);
            step(out, "Дубль в чужой раунд → " + foreignTake.status + " «" + error(foreignTake) + "»; голос за себя не пропускают ни модель Vote, ни база (CHECK voter_id <> target_id)",
                    foreignTake.status == 403 && !selfVote);
            Reply notAdmin = TestHttp.get(base + "/admin", vmS);
            Reply notAdminPost = TestHttp.post(base + "/admin/users/block", vmS, "userId", String.valueOf(bad.getId()), "days", "0", "reason", "x");
            step(out, "Не администратор не открывает /admin (" + notAdmin.status + ") и не может отправить действие напрямую (" + notAdminPost.status + ")",
                    notAdmin.status == 403 && notAdminPost.status == 403 && !userDAO.findById(bad.getId()).get().isBlocked());

            // ================= Загрузка файлов =================
            out.println("</ol><h3>Загрузка и отдача файлов</h3><ol>");
            byte[] exe = new byte[4096];
            exe[0] = 'M';
            exe[1] = 'Z';
            Reply spoof = TestHttp.multipart(base + "/upload", vmS, new String[][]{{"kind", "video"}}, "movie.mp4", "video/mp4", exe);
            step(out, "Программа «MZ», переименованная в movie.mp4 и отправленная как video/mp4 → " + spoof.status + " (тип определяется по содержимому)", spoof.status == 415);
            Reply big = TestHttp.multipart(base + "/api/takes", vmS, new String[][]{{"roundId", String.valueOf(roundId)},
                    {"lineId", String.valueOf(lineId)}, {"durationMs", "2000"}, {"effect", "NONE"}}, "take.webm", "audio/webm", webm(5 * 1024 * 1024 + 512 * 1024));
            step(out, "Дубль 5,5 МБ при пределе 5 МБ → " + big.status, big.status == 413);
            Reply dots = TestHttp.multipart(base + "/upload", vmS, new String[][]{{"kind", "video"}}, "../../../conf/evil.mp4", "video/mp4", mp4());
            String savedUrl = dots.status == 201 ? (String) json(dots).get("url") : "";
            files.add(savedUrl);
            step(out, "Имя «../../../conf/evil.mp4» → файл сохранён под случайным именем " + savedUrl.replaceAll("[0-9a-f-]{36}", "…"),
                    dots.status == 201 && savedUrl.matches("/media/video/[0-9a-f-]{36}\\.mp4"));
            Reply otherKind = TestHttp.multipart(base + "/upload", vmS, new String[][]{{"kind", "export"}}, "dub.webm", "video/webm", webm(20_000));
            step(out, "Через /upload нельзя положить файл в папку дублей или озвучек (kind=export → " + otherKind.status + ") — найдено и исправлено сегодня",
                    otherKind.status == 400);
            Raw trav1 = TestHttp.raw(base + "/media/video/..%2F..%2Fconf%2Fserver.xml", vmS, null);
            Raw trav2 = TestHttp.raw(base + "/media/video/x/../../web.xml", vmS, null);
            step(out, "Выход из папки загрузок через /media: «..%2F» → " + trav1.status + ", «x/../../» → " + trav2.status, trav1.status != 200 && trav2.status != 200);
            Raw range = TestHttp.raw(base + savedUrl, vmS, "bytes=999999-1000000");
            step(out, "Range за пределами файла → " + range.status + ", " + range.header("Content-Range"), range.status == 416 && ("bytes */" + mp4().length).equals(range.header("Content-Range")));

            // ================= Подбор =================
            out.println("</ol><h3>Подбор пароля и кода лобби</h3><ol>");
            for (int i = 0; i < 5; i++) TestHttp.post(base + "/login", null, "login", brute.getUsername(), "password", "guess" + i);
            Reply locked = TestHttp.post(base + "/login", null, "login", brute.getUsername(), "password", "secret123");
            step(out, "5 неверных паролей за 10 минут → шестая попытка даже с верным паролем: " + locked.status + " «" + between(locked.body, "role=\"alert\">", "</div>") + "»",
                    locked.status == 429 && locked.body.contains("Слишком много неудачных попыток")
                            && (locked.cookie == null || TestHttp.get(base + "/home", locked.cookie).status == 302));
            Reply other = TestHttp.post(base + "/login", null, "login", bad.getUsername(), "password", "secret123");
            step(out, "Блокируется только подбираемый логин — другой игрок входит (" + other.status + ")", other.status == 302);
            int lastMiss = 0;
            for (int i = 0; i < 10; i++) lastMiss = TestHttp.get(base + "/lobby/" + "ZZZZZ" + (char) ('A' + i), badS).status;
            Reply real = TestHttp.get(base + "/lobby/" + chatRoom.getJoinCode(), badS);
            step(out, "10 неверных кодов лобби за минуту (последний — " + lastMiss + ") → дальше даже верный код: " + real.status,
                    lastMiss == 404 && real.status == 429 && real.body.contains("Слишком много"));

            // ================= Заголовки и cookie =================
            out.println("</ol><h3>Защитные заголовки и cookie</h3><ol>");
            Raw page = TestHttp.raw(base + "/home", vmS, null);
            String csp = page.header("Content-Security-Policy");
            step(out, "Content-Security-Policy: " + csp, csp != null && csp.contains("script-src 'self' https://www.youtube.com;")
                    && csp.contains("frame-ancestors 'self'") && csp.contains("object-src 'none'"));
            step(out, "X-Content-Type-Options: " + page.header("X-Content-Type-Options") + ", X-Frame-Options: " + page.header("X-Frame-Options")
                    + ", Referrer-Policy: " + page.header("Referrer-Policy"), "nosniff".equals(page.header("X-Content-Type-Options"))
                    && "SAMEORIGIN".equals(page.header("X-Frame-Options")) && "strict-origin-when-cross-origin".equals(page.header("Referrer-Policy")));
            String cookie = setCookie(base + "/login", "login=" + enc(bad.getUsername()) + "&password=secret123");
            step(out, "Cookie сессии: " + cookie.replaceAll("JSESSIONID=[^;]+", "JSESSIONID=…"), cookie.contains("HttpOnly") && cookie.contains("SameSite=Lax"));
            Raw js = TestHttp.raw(base + "/js/main.js", null, null);
            step(out, "Статические файлы тоже с заголовками: /js/main.js — " + js.header("X-Content-Type-Options"), "nosniff".equals(js.header("X-Content-Type-Options")));

            // ================= WebSocket =================
            out.println("</ol><h3>WebSocket</h3><ol>");
            TestWsClient anon = TestWsClient.open(ws + "/ws/lobby/" + chatRoom.getJoinCode(), null);
            TestWsClient anonBell = TestWsClient.open(ws + "/ws/notifications", null);
            clients.addAll(Arrays.asList(anon, anonBell));
            step(out, "Без входа подключение отклоняется: лобби — " + anon.closedWith() + ", уведомления — " + anonBell.closedWith(),
                    anon.closedWith() == 4401 && anonBell.closedWith() == 4401);
            chat.drain();
            chat.send("это не JSON {{{");
            String garbage = chat.error();
            chat.send("{\"type\":\"ready\",\"ready\":\"<script>\"}");
            Thread.sleep(800);   // чат: не чаще раза в 0,7 с
            chat.send("{\"type\":\"chat\",\"text\":\"после мусора\"}");
            Map<String, Object> alive = chat.await("state", m -> ((List<Object>) m.get("chat")).stream().anyMatch(x -> "после мусора".equals(((Map<String, Object>) x).get("text"))));
            step(out, "Сообщение неверного формата → «" + garbage + "», соединение живо и дальше работает (чат после мусора дошёл: " + (alive != null) + ")",
                    "Неверное сообщение".equals(garbage) && alive != null);
            chat.drain();
            for (int i = 0; i < 40; i++) chat.send("{\"type\":\"ready\",\"ready\":" + (i % 2 == 0) + "}");
            Map<String, Object> flood = chat.await("error", m -> String.valueOf(m.get("message")).startsWith("Слишком много сообщений"));
            step(out, "40 сообщений подряд → после 30 за 5 с сервер отвечает «" + (flood == null ? "" : flood.get("message")) + "»", flood != null);
            TestWsClient huge = TestWsClient.open(ws + "/ws/lobby/" + chatRoom.getJoinCode(), vmS);
            clients.add(huge);
            huge.await("state", m -> true);
            huge.send("{\"type\":\"chat\",\"text\":\"" + "x".repeat(10_000) + "\"}");
            step(out, "Сообщение больше 4 КБ → соединение закрыто сервером (" + huge.closedWith() + " — слишком большое)", huge.closedWith() == 1009);
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'>Ошибка: " + TestHttp.esc(e.toString()) + "</p>");
        } finally {
            clients.forEach(TestWsClient::close);
            try {
                for (Room r : rooms) {
                    LobbyManager.get().forget(r.getJoinCode());
                    roomDAO.delete(r.getId());
                }
                if (packId > 0) packDAO.delete(packId);
                for (String f : files) UploadStorage.delete(f);
                for (User u : temps) {
                    com.voicelab.controllers.AuthController.LOGIN_FAILS.reset(u.getUsername().toLowerCase());
                    com.voicelab.controllers.LobbyController.CODE_TRIES.reset(String.valueOf(u.getId()));
                    userDAO.delete(u.getId());
                }
            } catch (Exception ignored) {
                // временные записи можно удалить вручную
            }
        }
        out.println("</body></html>");
    }

    // ======================== Вспомогательное ========================

    private User temp(String name, List<User> temps) throws SQLException {
        User u = new User(name, name + "@voicelab.test", User.Role.MAIN_USER, null);
        userDAO.create(u, "secret123");
        temps.add(u);
        return u;
    }

    private Room room(User owner, List<Room> rooms) throws SQLException {
        Room r = new Room("Тест безопасности", null, Room.Privacy.PUBLIC, owner.getId());
        roomDAO.create(r);
        rooms.add(r);
        return r;
    }

    /** Set-Cookie ответа на вход — сам заголовок, с атрибутами. */
    private static String setCookie(String url, String form) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setInstanceFollowRedirects(false);
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        try (OutputStream os = con.getOutputStream()) {
            os.write(form.getBytes(StandardCharsets.UTF_8));
        }
        con.getResponseCode();
        String c = "";
        List<String> all = con.getHeaderFields().get("Set-Cookie");
        if (all != null) for (String s : all) if (s.startsWith("JSESSIONID=")) c = s;
        con.disconnect();
        return c;
    }

    private static byte[] mp4() {
        byte[] d = new byte[4096];
        System.arraycopy(new byte[]{0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'}, 0, d, 0, 12);
        return d;
    }

    private static byte[] webm(int size) {
        byte[] d = new byte[size];
        byte[] head = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, (byte) 0x9F, 0x42, (byte) 0x86, (byte) 0x81, 0x01, 0x42, (byte) 0x82, (byte) 0x84, 'w', 'e', 'b', 'm'};
        System.arraycopy(head, 0, d, 0, head.length);
        return d;
    }

    private static String enc(String s) throws IOException {
        return URLEncoder.encode(s, "UTF-8");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> json(Reply r) {
        Object o = r.body.startsWith("{") ? JsonUtil.parse(r.body) : null;
        return o instanceof Map ? (Map<String, Object>) o : java.util.Collections.emptyMap();
    }

    private static String error(Reply r) {
        Object e = json(r).get("error");
        return e == null ? "" : e.toString();
    }

    private static String between(String text, String from, String to) {
        int a = text.indexOf(from);
        if (a < 0) return "";
        int b = text.indexOf(to, a + from.length());
        return b < 0 ? "" : text.substring(a + from.length(), b).trim();
    }

    private static int num(Object o) {
        return o instanceof Number ? ((Number) o).intValue() : -1;
    }

    static int count(String sql) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
