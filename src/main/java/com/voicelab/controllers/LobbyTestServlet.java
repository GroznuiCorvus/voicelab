package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.LobbyState;
import com.voicelab.models.Room;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.websocket.ClientEndpointConfig;
import javax.websocket.CloseReason;
import javax.websocket.ContainerProvider;
import javax.websocket.Endpoint;
import javax.websocket.EndpointConfig;
import javax.websocket.MessageHandler;
import javax.websocket.Session;
import javax.websocket.WebSocketContainer;

/**
 * Проверочная страница дня 13: http://localhost:8080/VoiceLab/test/lobby
 * Создание лобби и вход по коду (LobbyController); WebSocket /ws/lobby/{код}: несколько игроков подключаются
 * как разные браузеры (WebSocket-клиент Tomcat) и видят изменения друг друга; права ведущего, «Лобби заполнено»,
 * исключение, зритель, чат, переподключение на своё место, передача роли ведущего, начало игры.
 * Временные пользователи и лобби в конце удаляются.
 */
@WebServlet("/test/lobby")
public class LobbyTestServlet extends HttpServlet {

    private static final String PASSWORD = "secret123";
    private static final long WAIT_MS = 4000;

    private final UserDAO userDAO = new UserDAO();
    private final RoomDAO roomDAO = new RoomDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест лобби", "День 13 — проверка лобби по коду и WebSocket-соединения");

        String base = TestHttp.base(req);
        String ws = base.replaceFirst("^http", "ws");
        String ctx = req.getContextPath();
        String stamp = String.valueOf(System.currentTimeMillis() % 1_000_000);
        List<User> temp = new ArrayList<>();
        List<Client> clients = new ArrayList<>();
        String code = null;

        try {
            // ---------- Создание и вход по коду ----------
            out.println("<h3>Создание лобби и вход по коду (/lobby)</h3><ol>");
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String guestS = TestHttp.login(base, "Viewer_01", "guest123");
            User vm = userDAO.findByUsername("VoiceMaster").get();
            User admin = userDAO.findByUsername("Admin_Yuhnik").get();

            Reply r = TestHttp.post(base + "/lobby/new", guestS);
            step(out, "Гость не может создать лобби → код " + r.status, r.status == 403);
            r = TestHttp.post(base + "/lobby/new", vmS, "packId", "6");
            code = r.location == null ? null : r.location.replace(ctx + "/lobby/", "");
            Room room = code == null ? null : roomDAO.findByJoinCode(code).orElse(null);
            step(out, "VoiceMaster создал лобби → " + r.location + "; в rooms: владелец VoiceMaster, пак 6",
                    r.status == 302 && room != null && room.getOwnerId() == vm.getId() && Integer.valueOf(6).equals(room.getPackId()));
            if (room == null) throw new IllegalStateException("лобби не создано");

            r = TestHttp.get(base + "/lobby?code=" + code.toLowerCase(), adS);
            step(out, "Вход по коду строчными буквами → " + r.location, r.status == 302 && (ctx + "/lobby/" + code).equals(r.location));
            r = TestHttp.get(base + "/lobby/" + code, adS);
            Reply missing = TestHttp.get(base + "/lobby/ZZZZZZ", adS);
            Reply bad = TestHttp.get(base + "/lobby?code=ab0", adS);
            step(out, "Страница лобби открывается (код " + r.status + "); несуществующее лобби → " + missing.status
                            + "; код неверного вида → " + bad.location,
                    r.status == 200 && r.body.contains("data-lobby") && r.body.contains(code)
                            && missing.status == 404 && (ctx + "/home?lobby=bad").equals(bad.location));

            // ---------- WebSocket ----------
            out.println("</ol><h3>Два браузера в одном лобби (WebSocket)</h3><ol>");
            Client anon = Client.open(ws + "/ws/lobby/" + code, null, clients);
            step(out, "Без входа подключиться нельзя — соединение закрыто с кодом " + anon.closeCode(), anon.closeCode() == 4401);

            Client a = Client.open(ws + "/ws/lobby/" + code, vmS, clients);
            Map<String, Object> s = a.state(x -> players(x).size() == 1);
            step(out, "VoiceMaster подключился и стал ведущим; пак — «" + settings(s).get("packTitle") + "»",
                    s != null && id(s.get("hostId")) == vm.getId() && "Ты разбил мне сердце".equals(settings(s).get("packTitle")));

            Client b = Client.open(ws + "/ws/lobby/" + code, adS, clients);
            s = a.state(x -> players(x).size() == 2);
            step(out, "Подключился Admin_Yuhnik — у VoiceMaster он появился сразу, без перезагрузки", s != null
                    && "Admin_Yuhnik".equals(players(s).get(1).get("name")));

            b.send("{\"type\":\"settings\",\"mode\":\"CHARACTER\",\"packId\":1,\"streamerMode\":true}");
            String err = b.error();
            step(out, "Не ведущий меняет настройки → «" + err + "», в базе ничего не изменилось",
                    "Менять настройки может только ведущий".equals(err) && Integer.valueOf(6).equals(roomDAO.findById(room.getId()).get().getPackId()));

            a.send("{\"type\":\"settings\",\"mode\":\"CHARACTER\",\"packId\":3,\"streamerMode\":true}");
            s = b.state(x -> "CHARACTER".equals(settings(x).get("mode")));
            Room saved = roomDAO.findById(room.getId()).get();
            step(out, "Ведущий сменил режим «По ролям», пак и режим стримера — второй игрок увидел сразу, настройки сохранены в rooms",
                    s != null && "Операция «Цирюльня»".equals(settings(s).get("packTitle"))
                            && Boolean.TRUE.equals(settings(s).get("streamerMode"))
                            && Integer.valueOf(3).equals(saved.getPackId()) && saved.isStreamerMode()
                            && saved.getGameMode() == com.voicelab.models.Round.GameMode.CHARACTER);

            a.send("{\"type\":\"settings\",\"mode\":\"SOLO\",\"packId\":6,\"streamerMode\":false}");
            String e1 = a.error();
            a.send("{\"type\":\"settings\",\"mode\":\"PARALLEL\",\"packId\":999999,\"streamerMode\":false}");
            String e2 = a.error();
            step(out, "Сервер проверяет значения: неизвестный режим → «" + e1 + "», несуществующий пак → «" + e2 + "»",
                    "Неизвестный режим игры".equals(e1) && e2 != null && e2.contains("нет в каталоге"));
            a.send("{\"type\":\"settings\",\"mode\":\"CHARACTER\",\"packId\":6,\"streamerMode\":true}");
            a.state(x -> Integer.valueOf(6).equals(id(settings(x).get("packId"))));

            // ---------- Готовность, зритель, чат ----------
            out.println("</ol><h3>Готовность, зритель, чат</h3><ol>");
            b.send("{\"type\":\"ready\",\"ready\":true}");
            s = a.state(x -> Boolean.TRUE.equals(players(x).get(1).get("ready")));
            step(out, "Admin_Yuhnik нажал «Готов» — у ведущего отметка появилась", s != null);
            a.send("{\"type\":\"start\"}");
            String e3 = a.error();
            step(out, "Начать, пока не все готовы, нельзя → «" + e3 + "»", "Ждём, когда все будут готовы".equals(e3));

            Client g = Client.open(ws + "/ws/lobby/" + code, guestS, clients);
            s = a.state(x -> players(x).size() == 3);
            step(out, "Гость Viewer_01 вошёл зрителем", s != null && "SPECTATOR".equals(players(s).get(2).get("role")));
            g.send("{\"type\":\"ready\",\"ready\":true}");
            String e4 = g.error();
            step(out, "Зрителю отметка «Готов» недоступна → «" + e4 + "»", e4 != null && e4.startsWith("Зритель не участвует"));

            b.send("{\"type\":\"chat\",\"text\":\"<img src=x onerror=alert(1)> Привет!\"}");
            String raw = a.rawState(x -> x.contains("Привет!"));
            step(out, "Сообщение чата пришло всем; знаки < и > переданы как \\u003c и \\u003e — страница выводит их текстом",
                    raw != null && raw.contains("\\u003cimg") && !raw.contains("<img"));
            b.send("{\"type\":\"chat\",\"text\":\"" + "а".repeat(301) + "\"}");
            String e5 = b.error();
            step(out, "Слишком длинное сообщение → «" + e5 + "»", e5 != null && e5.contains("не больше 300"));

            // ---------- Заполненное лобби, исключение ----------
            out.println("</ol><h3>Заполненное лобби и исключение</h3><ol>");
            List<Client> extra = new ArrayList<>();
            for (int i = 1; i <= 7; i++) {
                User u = new User("lobby" + stamp + "_" + i, "lobby" + stamp + "_" + i + "@voicelab.test", User.Role.MAIN_USER, null);
                userDAO.create(u, PASSWORD);
                temp.add(u);
            }
            for (int i = 0; i < 6; i++) {
                extra.add(Client.open(ws + "/ws/lobby/" + code, TestHttp.login(base, temp.get(i).getUsername(), PASSWORD), clients));
            }
            s = a.state(x -> playerCount(x) == 8);
            step(out, "Подключились ещё 6 игроков — в лобби 8 игроков и 1 зритель", s != null && players(s).size() == 9);
            Client ninth = Client.open(ws + "/ws/lobby/" + code, TestHttp.login(base, temp.get(6).getUsername(), PASSWORD), clients);
            String e6 = ninth.error();
            step(out, "Девятый игрок получил «" + e6 + "», соединение закрыто (код " + ninth.closeCode() + ")",
                    "Лобби заполнено".equals(e6) && ninth.closeCode() == 4409);

            a.send("{\"type\":\"kick\",\"id\":" + temp.get(0).getId() + "}");
            boolean kicked = extra.get(0).waitClose() == 4403 && extra.get(0).has("\"type\":\"kicked\"");
            s = a.state(x -> playerCount(x) == 7);
            step(out, "Ведущий исключил " + temp.get(0).getUsername() + ": тот получил «kicked», соединение закрыто с кодом 4403", kicked && s != null);
            Client back = Client.open(ws + "/ws/lobby/" + code, TestHttp.login(base, temp.get(0).getUsername(), PASSWORD), clients);
            String e7 = back.error();
            step(out, "Исключённый не может вернуться → «" + e7 + "»", "Ведущий исключил вас из этого лобби".equals(e7));
            b.send("{\"type\":\"kick\",\"id\":" + temp.get(1).getId() + "}");
            step(out, "Не ведущий исключать не может → «" + b.error() + "»", playerCount(a.last()) == 7);

            // ---------- Переподключение ----------
            out.println("</ol><h3>Переподключение и передача роли ведущего</h3><ol>");
            b.close();
            s = a.state(x -> Boolean.FALSE.equals(players(x).get(1).get("connected")));
            step(out, "Admin_Yuhnik закрыл страницу — место осталось за ним (второе в списке), отмечено «переподключается»",
                    s != null && "Admin_Yuhnik".equals(players(s).get(1).get("name")));
            Client b2 = Client.open(ws + "/ws/lobby/" + code, adS, clients);
            s = a.state(x -> Boolean.TRUE.equals(players(x).get(1).get("connected")));
            step(out, "После перезагрузки страницы Admin_Yuhnik вернулся на своё место, отметка «Готов» сохранилась",
                    s != null && "Admin_Yuhnik".equals(players(s).get(1).get("name")) && Boolean.TRUE.equals(players(s).get(1).get("ready")));

            extra.get(1).close();
            a.state(x -> playerCount(x) == 7 && players(x).stream().anyMatch(p -> Boolean.FALSE.equals(p.get("connected"))));
            LobbyManager.get().sweep(System.currentTimeMillis() + LobbyState.KEEP_PLACE_MS + 1000);
            s = a.state(x -> playerCount(x) == 6);
            step(out, "Кто не вернулся за 60 секунд, теряет место (" + temp.get(1).getUsername() + ")", s != null);

            a.send("{\"type\":\"leave\"}");
            s = b2.state(x -> id(x.get("hostId")) == admin.getId());
            step(out, "Ведущий VoiceMaster вышел — ведущим стал следующий игрок, Admin_Yuhnik", s != null && playerCount(s) == 5);

            // ---------- Начало игры ----------
            out.println("</ol><h3>Начало игры</h3><ol>");
            // 5 игроков, а в паке 6 три персонажа: «По ролям» не начать — ведущий выбирает параллельный режим
            b2.send("{\"type\":\"settings\",\"mode\":\"PARALLEL\",\"packId\":6,\"streamerMode\":true}");
            b2.state(x -> "PARALLEL".equals(settings(x).get("mode")));
            b2.send("{\"type\":\"ready\",\"ready\":true}");
            for (int i = 2; i < 6; i++) extra.get(i).send("{\"type\":\"ready\",\"ready\":true}");
            s = b2.state(x -> Boolean.TRUE.equals(x.get("canStart")));
            step(out, "Все 5 игроков готовы — кнопка «Начать» доступна ведущему", s != null);
            b2.send("{\"type\":\"start\"}");
            s = extra.get(2).state(x -> Boolean.TRUE.equals(x.get("started")));
            step(out, "Ведущий начал игру — все получили «started» и номер раунда " + (s == null ? "-" : id(s.get("roundId"))),
                    s != null && id(s.get("roundId")) > 0);
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>"
                    + "<p>Проверь: выполнены ли setup.sql или миграции дней 10–13.</p>");
        } finally {
            clients.forEach(Client::close);
            if (code != null) {
                LobbyManager.get().forget(code);
                try { roomDAO.findByJoinCode(code).ifPresent(rm -> { try { roomDAO.delete(rm.getId()); } catch (Exception ignored) { } }); }
                catch (Exception ignored) { /* удалить вручную */ }
            }
            for (User u : temp) {
                try { userDAO.delete(u.getId()); } catch (Exception ignored) { /* удалить вручную */ }
            }
        }
        out.println("</body></html>");
    }

    // ======================== Разбор состояния ========================

    @SuppressWarnings("unchecked")
    private static Map<String, Object> settings(Map<String, Object> s) {
        return s == null ? Collections.emptyMap() : (Map<String, Object>) s.get("settings");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> players(Map<String, Object> s) {
        return s == null ? Collections.emptyList() : (List<Map<String, Object>>) s.get("players");
    }

    private static long playerCount(Map<String, Object> s) {
        return players(s).stream().filter(p -> "PLAYER".equals(p.get("role"))).count();
    }

    private static int id(Object o) {
        return o instanceof Double ? (int) Math.round((Double) o) : -1;
    }

    // ======================== WebSocket-клиент «как браузер» ========================

    /** Подключение к лобби с cookie сессии; входящие сообщения складываются в очередь. */
    private static final class Client extends Endpoint {
        private final BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        private final List<String> seen = Collections.synchronizedList(new ArrayList<>());
        private final CountDownLatch closed = new CountDownLatch(1);
        private volatile int closeCode = -1;
        private volatile Map<String, Object> last;
        private Session session;

        static Client open(String url, String cookie, List<Client> all) throws Exception {
            Client c = new Client();
            ClientEndpointConfig config = ClientEndpointConfig.Builder.create().configurator(new ClientEndpointConfig.Configurator() {
                @Override
                public void beforeRequest(Map<String, List<String>> headers) {
                    if (cookie != null) headers.put("Cookie", Collections.singletonList(cookie));
                }
            }).build();
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            c.session = container.connectToServer(c, config, new URI(url));
            all.add(c);
            return c;
        }

        @Override
        public void onOpen(Session s, EndpointConfig config) {
            s.addMessageHandler(new MessageHandler.Whole<String>() {
                @Override
                public void onMessage(String text) {
                    seen.add(text);
                    inbox.add(text);
                }
            });
        }

        @Override
        public void onClose(Session s, CloseReason reason) {
            closeCode = reason.getCloseCode().getCode();
            closed.countDown();
        }

        void send(String json) throws IOException {
            session.getBasicRemote().sendText(json);
        }

        /** Ждёт состояние лобби, подходящее под условие (промежуточные пропускаются). */
        @SuppressWarnings("unchecked")
        Map<String, Object> state(Predicate<Map<String, Object>> condition) throws InterruptedException {
            long until = System.currentTimeMillis() + WAIT_MS;
            if (last != null && condition.test(last)) return last;
            while (System.currentTimeMillis() < until) {
                String msg = inbox.poll(until - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
                if (msg == null) break;
                Object o = JsonUtil.parse(msg);
                if (o instanceof Map && "state".equals(((Map<String, Object>) o).get("type"))) {
                    last = (Map<String, Object>) o;
                    if (condition.test(last)) return last;
                }
            }
            return null;
        }

        /** Ждёт сырой JSON состояния, содержащий нужный текст. */
        String rawState(Predicate<String> condition) throws InterruptedException {
            long until = System.currentTimeMillis() + WAIT_MS;
            while (System.currentTimeMillis() < until) {
                String msg = inbox.poll(until - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
                if (msg == null) break;
                if (msg.startsWith("{\"type\":\"state\"") && condition.test(msg)) return msg;
            }
            return null;
        }

        /** Ждёт сообщение об ошибке; @return его текст или null. */
        @SuppressWarnings("unchecked")
        String error() throws InterruptedException {
            long until = System.currentTimeMillis() + WAIT_MS;
            while (System.currentTimeMillis() < until) {
                String msg = inbox.poll(until - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
                if (msg == null) break;
                Map<String, Object> o = (Map<String, Object>) JsonUtil.parse(msg);
                if ("error".equals(o.get("type"))) return (String) o.get("message");
                if ("state".equals(o.get("type"))) last = o;
            }
            return null;
        }

        Map<String, Object> last() { return last; }

        boolean has(String part) {
            synchronized (seen) {
                return seen.stream().anyMatch(m -> m.contains(part));
            }
        }

        int waitClose() throws InterruptedException {
            closed.await(WAIT_MS, TimeUnit.MILLISECONDS);
            return closeCode;
        }

        int closeCode() throws InterruptedException {
            return waitClose();
        }

        void close() {
            try {
                if (session != null && session.isOpen()) session.close();
            } catch (IOException ignored) {
                // уже закрыто
            }
        }
    }
}
