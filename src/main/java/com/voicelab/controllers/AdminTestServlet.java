package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.PackLine;
import com.voicelab.models.Room;
import com.voicelab.models.User;
import com.voicelab.util.DBConnection;
import com.voicelab.util.JsonUtil;

import java.io.IOException;
import java.io.PrintWriter;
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
 * Проверочная страница дня 20: http://localhost:8080/VoiceLab/test/admin
 * Доступ к /admin, смена роли без повторного входа, блокировка (выход из сессий, лобби и уведомлений, вход запрещён,
 * срок и причина), модерация паков по жалобам (скрытие с уведомлением автора, восстановление, отклонение),
 * закрытие лобби, журнал действий, уведомления по WebSocket и «Пригласить» в лобби.
 * Временные пользователи, пак, лобби, записи журнала и уведомления в конце удаляются.
 */
@WebServlet("/test/admin")
public class AdminTestServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final PackDAO packDAO = new PackDAO();

    @Override
    @SuppressWarnings("unchecked")
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест администрирования", "День 20 — проверка панели администратора, модерации и уведомлений");

        String base = TestHttp.base(req);
        String ws = base.replaceFirst("^http", "ws");
        List<User> temps = new ArrayList<>();
        List<Room> rooms = new ArrayList<>();
        List<TestWsClient> clients = new ArrayList<>();
        int packId = 0;
        int logFrom = 0, notesFrom = 0;
        try {
            logFrom = maxId("admin_log");
            notesFrom = maxId("notifications");
            long stamp = System.currentTimeMillis() % 1_000_000;
            User t1 = temp("victim" + stamp, temps), t2 = temp("reporter" + stamp, temps);
            User vm = userDAO.findByUsername("VoiceMaster").get();
            User admin = userDAO.findByUsername("Admin_Yuhnik").get();
            String adS = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String guestS = TestHttp.login(base, "Viewer_01", "guest123");
            String t1S = TestHttp.login(base, t1.getUsername(), "secret123");
            String t2S = TestHttp.login(base, t2.getUsername(), "secret123");

            // ================= Схема и доступ =================
            out.println("<h3>База и доступ к /admin</h3><ol>");
            step(out, "Таблицы admin_log и notifications есть, у users — blocked_until и block_reason, у packs — hidden_reason",
                    count("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name IN ('admin_log', 'notifications')") == 2
                            && count("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND column_name IN ('blocked_until', 'block_reason', 'hidden_reason')") == 3);
            Reply anon = TestHttp.get(base + "/admin", null), guest = TestHttp.get(base + "/admin", guestS), user = TestHttp.get(base + "/admin", vmS);
            Reply page = TestHttp.get(base + "/admin", adS);
            step(out, "Без входа → " + anon.status + " на вход; гость → " + guest.status + "; организатор → " + user.status + "; администратор → " + page.status,
                    anon.status == 302 && guest.status == 403 && user.status == 403 && page.status == 200
                            && page.body.contains("Паки и жалобы") && page.body.contains("Журнал"));
            Reply found = TestHttp.get(base + "/admin?tab=users&q=" + t1.getUsername(), adS);
            Reply guests = TestHttp.get(base + "/admin?tab=users&role=GUEST", adS);
            step(out, "Поиск пользователей: по логину находится " + t1.getUsername() + ", фильтр «Гости» — только Viewer_01",
                    found.body.contains(t1.getUsername()) && !found.body.contains(">VoiceMaster<")
                            && guests.body.contains(">Viewer_01<") && !guests.body.contains(">VoiceMaster<"));

            // ================= Роль =================
            out.println("</ol><h3>Смена роли — сразу, без повторного входа</h3><ol>");
            Reply role = TestHttp.post(base + "/admin/users/role", adS, "userId", String.valueOf(t1.getId()), "role", "GUEST");
            Reply asGuest = TestHttp.post(base + "/lobby/new", t1S);
            TestHttp.post(base + "/admin/users/role", adS, "userId", String.valueOf(t1.getId()), "role", "MAIN_USER");
            Reply home = TestHttp.get(base + "/home", t1S);
            step(out, "Роль сменена на «Гость» (" + role.status + "): в той же сессии создать лобби уже нельзя (" + asGuest.status
                    + "); вернули «Организатора» — кнопка «Создать лобби» снова есть",
                    role.status == 303 && asGuest.status == 403 && home.body.contains("action=\"" + req.getContextPath() + "/lobby/new\""));
            Reply self = TestHttp.post(base + "/admin/users/role", adS, "userId", String.valueOf(admin.getId()), "role", "GUEST");
            String selfMsg = flash(base, adS);
            step(out, "Себе роль не сменить → " + self.location + " «" + selfMsg + "»",
                    self.location != null && self.location.contains("failed") && selfMsg.contains("самому себе") && userDAO.findById(admin.getId()).get().isAdmin());

            // ================= Блокировка =================
            out.println("</ol><h3>Блокировка: выход из всех сессий и лобби, вход запрещён</h3><ol>");
            Room room = new Room("Тест блокировки", null, Room.Privacy.PUBLIC, vm.getId());
            roomDAO.create(room);
            rooms.add(room);
            TestWsClient hostWs = TestWsClient.open(ws + "/ws/lobby/" + room.getJoinCode(), vmS);
            TestWsClient victimWs = TestWsClient.open(ws + "/ws/lobby/" + room.getJoinCode(), t1S);
            TestWsClient victimBell = TestWsClient.open(ws + "/ws/notifications", t1S);
            clients.addAll(Arrays.asList(hostWs, victimWs, victimBell));
            Map<String, Object> s = hostWs.await("state", m -> ((List<Object>) m.get("players")).size() == 2);
            step(out, t1.getUsername() + " в лобби " + room.getJoinCode() + " вместе с VoiceMaster и на связи с колокольчиком", s != null && victimBell.await("unread", m -> true) != null);
            Reply noReason = TestHttp.post(base + "/admin/users/block", adS, "userId", String.valueOf(t1.getId()), "days", "7", "reason", " ");
            String noReasonMsg = flash(base, adS);
            step(out, "Без причины не заблокировать → «" + noReasonMsg + "»", noReason.location.contains("failed") && noReasonMsg.contains("причину"));
            Reply block = TestHttp.post(base + "/admin/users/block", adS, "userId", String.valueOf(t1.getId()), "days", "7", "reason", "Оскорбления в чате");
            String blockMsg = flash(base, adS);
            step(out, "Блокировка на 7 дней → " + block.status + " «" + blockMsg + "»", block.status == 303 && blockMsg.contains("убран из лобби (1)"));
            Map<String, Object> kicked = victimWs.await("blocked", m -> true);
            int lobbyCode = victimWs.closedWith();
            Map<String, Object> after = hostWs.await("state", m -> ((List<Object>) m.get("players")).size() == 1);
            step(out, "Лобби: заблокированному пришло {\"type\":\"blocked\"} с причиной, соединение закрыто (" + lobbyCode + "), у ведущего он пропал из списка",
                    kicked != null && "Оскорбления в чате".equals(kicked.get("reason")) && lobbyCode == 4403 && after != null);
            step(out, "Колокольчик заблокированного тоже закрыт (" + victimBell.closedWith() + ")", victimBell.closedWith() == 4403);
            Reply session = TestHttp.get(base + "/home", t1S);
            Reply api = TestHttp.get(base + "/api/notifications", t1S);
            step(out, "Прежняя сессия больше не действует: /home → " + session.status + " на вход, API → " + api.status,
                    session.status == 302 && session.location.contains("/login") && api.status == 401);
            Reply relogin = TestHttp.post(base + "/login", null, "login", t1.getUsername(), "password", "secret123");
            User row = userDAO.findById(t1.getId()).get();
            step(out, "Войти снова нельзя: «" + between(relogin.body, "role=\"alert\">", "</div>") + "»; в базе — " + row.getBlockedText(),
                    relogin.status == 200 && relogin.body.contains("Аккаунт заблокирован до") && relogin.body.contains("Оскорбления в чате")
                            && row.getBlockedUntil().isAfter(java.time.LocalDateTime.now().plusDays(6)));
            Reply wsAgain = null;
            TestWsClient again = TestWsClient.open(ws + "/ws/lobby/" + room.getJoinCode(), t1S);
            clients.add(again);
            step(out, "Подключиться к лобби по старой cookie нельзя (" + again.closedWith() + ")", again.closedWith() == 4401 && wsAgain == null);
            Reply blocked = TestHttp.get(base + "/admin?tab=users&blocked=1", adS);
            step(out, "Фильтр «Только заблокированные»: " + t1.getUsername() + " с причиной и сроком", blocked.body.contains(t1.getUsername())
                    && blocked.body.contains("Заблокирован до") && !blocked.body.contains(t2.getUsername()));
            TestHttp.post(base + "/admin/users/unblock", adS, "userId", String.valueOf(t1.getId()));
            Reply unblocked = TestHttp.post(base + "/login", null, "login", t1.getUsername(), "password", "secret123");
            step(out, "Разблокирован — вход снова работает (" + unblocked.status + ")", unblocked.status == 302);
            t1S = unblocked.cookie;

            // ================= Модерация паков =================
            out.println("</ol><h3>Паки и жалобы</h3><ol>");
            Pack pack = new Pack(vm.getId(), "Тест_модерации_" + stamp, "Spring", "WhWc3b3KhnY", 40, 70);
            pack.setStatus(Pack.Status.PUBLISHED);
            packId = packDAO.createWithContent(pack, Arrays.asList(new PackCharacter("Пастушка", "#ffd23f")),
                    Arrays.asList(new PackLine(0, 1.0, 3.0, "Вставай.")));
            TestWsClient authorBell = TestWsClient.open(ws + "/ws/notifications", vmS);
            clients.add(authorBell);
            authorBell.await("unread", m -> true);
            Reply rep = TestHttp.post(base + "/api/packs/" + packId + "/report", t2S, "reason", "COPYRIGHT", "comment", "Чужой ролик без разрешения");
            Reply queue = TestHttp.get(base + "/admin?tab=packs", adS);
            step(out, "Жалоба (" + rep.status + ") попала в очередь: пак, причина «Авторские права», комментарий и кто пожаловался",
                    rep.status == 200 && queue.body.contains(pack.getTitle()) && queue.body.contains("Авторские права")
                            && queue.body.contains("Чужой ролик без разрешения") && queue.body.contains(t2.getUsername()));
            String q = java.net.URLEncoder.encode(pack.getTitle(), "UTF-8");
            boolean listed = TestHttp.get(base + "/api/packs?q=" + q, t2S).body.contains(pack.getTitle());
            Reply hide = TestHttp.post(base + "/admin/packs/hide", adS, "packId", String.valueOf(packId), "reason", "Нарушение авторских прав");
            Map<String, Object> live = authorBell.await("notification", m -> "PACK_HIDDEN".equals(((Map<String, Object>) m.get("item")).get("type")));
            step(out, "Пак скрыт (" + hide.status + "): автор сразу получил уведомление по WebSocket — «"
                    + (live == null ? "" : ((Map<String, Object>) live.get("item")).get("text")) + "»",
                    hide.status == 303 && live != null && String.valueOf(((Map<String, Object>) live.get("item")).get("text")).contains("Нарушение авторских прав"));
            Reply catalog = TestHttp.get(base + "/api/packs?q=" + q, t2S);
            Reply direct = TestHttp.get(base + "/packs/" + packId, t2S);
            Reply authorView = TestHttp.get(base + "/packs/" + packId, vmS);
            step(out, "Скрытый пак пропал из каталога (до скрытия был: " + listed + ") и не открывается другим (" + direct.status + "); автор его видит (" + authorView.status + ")",
                    listed && !catalog.body.contains(pack.getTitle()) && direct.status == 404 && authorView.status == 200 && packDAO.findById(packId, 0).get().isHidden());
            Map<String, Object> notes = (Map<String, Object>) JsonUtil.parse(TestHttp.get(base + "/api/notifications", t2S).body);
            String reporterNote = notes == null || ((List<Object>) notes.get("items")).isEmpty() ? ""
                    : String.valueOf(((Map<String, Object>) ((List<Object>) notes.get("items")).get(0)).get("text"));
            step(out, "Пожаловавшийся получил решение по жалобе: «" + reporterNote + "»; жалоба закрыта",
                    reporterNote.contains("рассмотрена: пак скрыт") && count("SELECT COUNT(*) FROM pack_reports WHERE pack_id = " + packId + " AND status = 'RESOLVED' AND resolved_at IS NOT NULL") == 1);
            Reply again2 = TestHttp.post(base + "/admin/packs/hide", adS, "packId", String.valueOf(packId), "reason", "ещё раз");
            step(out, "Скрытый пак второй раз не скрыть → «" + flash(base, adS) + "»", again2.location.contains("failed"));
            TestHttp.post(base + "/admin/packs/restore", adS, "packId", String.valueOf(packId));
            Map<String, Object> restored = authorBell.await("notification", m -> "PACK_RESTORED".equals(((Map<String, Object>) m.get("item")).get("type")));
            step(out, "Восстановлен — снова в каталоге, автору уведомление «" + (restored == null ? "" : ((Map<String, Object>) restored.get("item")).get("text")) + "»",
                    restored != null && TestHttp.get(base + "/api/packs?q=" + q, t2S).body.contains(pack.getTitle()));
            TestHttp.post(base + "/api/packs/" + packId + "/report", guestS, "reason", "OTHER", "comment", "Скучно");
            Reply reject = TestHttp.post(base + "/admin/packs/reject", adS, "packId", String.valueOf(packId));
            String rejectMsg = flash(base, adS);
            step(out, "Жалоба отклонена (" + reject.status + ", «" + rejectMsg + "»): пак остался в каталоге, жалоба — REJECTED",
                    reject.status == 303 && !reject.location.contains("failed") && packDAO.findById(packId, 0).get().isPublished()
                            && count("SELECT COUNT(*) FROM pack_reports WHERE pack_id = " + packId + " AND status = 'REJECTED'") == 1);

            // ================= Лобби =================
            out.println("</ol><h3>Открытые лобби</h3><ol>");
            Reply lobbies = TestHttp.get(base + "/admin?tab=lobbies", adS);
            step(out, "Вкладка «Лобби»: " + room.getJoinCode() + " с ведущим VoiceMaster и числом игроков на связи",
                    lobbies.body.contains(room.getJoinCode()) && lobbies.body.contains("ведущий VoiceMaster") && lobbies.body.contains("на связи 1 из 1"));
            Reply close = TestHttp.post(base + "/admin/lobbies/close", adS, "code", room.getJoinCode());
            Map<String, Object> closedMsg = hostWs.await("closedByAdmin", m -> true);
            int hostCode = hostWs.closedWith();
            step(out, "Лобби закрыто (" + close.status + "): у ведущего {\"type\":\"closedByAdmin\"} и закрытие " + hostCode + ", комната — FINISHED",
                    close.status == 303 && closedMsg != null && hostCode == 4410 && roomDAO.findById(room.getId()).get().getStatus() == Room.Status.FINISHED);
            TestWsClient late = TestWsClient.open(ws + "/ws/lobby/" + room.getJoinCode(), vmS);
            clients.add(late);
            step(out, "В закрытое лобби не войти (" + late.closedWith() + ")", late.closedWith() == 4404);

            // ================= Приглашение и уведомления =================
            out.println("</ol><h3>«Пригласить» и уведомления</h3><ol>");
            Room room2 = new Room("Тест приглашения", null, Room.Privacy.PUBLIC, vm.getId());
            roomDAO.create(room2);
            rooms.add(room2);
            TestWsClient host2 = TestWsClient.open(ws + "/ws/lobby/" + room2.getJoinCode(), vmS);
            TestWsClient t2Bell = TestWsClient.open(ws + "/ws/notifications", t2S);
            clients.addAll(Arrays.asList(host2, t2Bell));
            t2Bell.await("unread", m -> true);
            Reply search = TestHttp.get(base + "/api/users/search?q=" + t2.getUsername().substring(0, 6), vmS);
            Reply searchAnon = TestHttp.get(base + "/api/users/search?q=re", null);
            step(out, "Поиск игрока по началу логина находит " + t2.getUsername() + "; без входа → " + searchAnon.status,
                    search.body.contains(t2.getUsername()) && !search.body.contains("\"VoiceMaster\"") && searchAnon.status == 401);
            host2.send("{\"type\":\"invite\",\"id\":" + t2.getId() + "}");
            Map<String, Object> invited = host2.await("invited", m -> true);
            Map<String, Object> inv = t2Bell.await("notification", m -> "INVITE".equals(((Map<String, Object>) m.get("item")).get("type")));
            Map<String, Object> invItem = inv == null ? null : (Map<String, Object>) inv.get("item");
            step(out, "VoiceMaster пригласил — у " + t2.getUsername() + " сразу: «" + (invItem == null ? "" : invItem.get("text")) + "», ссылка "
                    + (invItem == null ? "" : invItem.get("link")), invited != null && invItem != null
                    && ("/lobby/" + room2.getJoinCode()).equals(invItem.get("link")) && num(inv.get("unread")) >= 1);
            host2.send("{\"type\":\"invite\",\"id\":" + t2.getId() + "}");
            String twice = host2.error();
            host2.send("{\"type\":\"invite\",\"id\":" + vm.getId() + "}");
            String selfInvite = host2.error();
            step(out, "Повторно сразу нельзя → «" + twice + "»; себя → «" + selfInvite + "»",
                    twice != null && twice.contains("30 с") && "Себя приглашать не нужно".equals(selfInvite));
            Map<String, Object> list = (Map<String, Object>) JsonUtil.parse(TestHttp.get(base + "/api/notifications", t2S).body);
            int unread = num(list.get("unread"));
            int firstId = num(((Map<String, Object>) ((List<Object>) list.get("items")).get(0)).get("id"));
            Reply foreign = TestHttp.post(base + "/api/notifications/read", vmS, "id", String.valueOf(firstId));
            Reply one = TestHttp.post(base + "/api/notifications/read", t2S, "id", String.valueOf(firstId));
            Reply all = TestHttp.post(base + "/api/notifications/read", t2S);
            step(out, "Непрочитанных было " + unread + "; чужое уведомление не отметить (изменено " + num(json(foreign).get("changed"))
                    + "), своё — " + num(json(one).get("changed")) + ", «Прочитать все» → непрочитанных " + num(json(all).get("unread")),
                    unread == 2 && num(json(foreign).get("changed")) == 0 && num(json(one).get("changed")) == 1 && num(json(all).get("unread")) == 0);
            Reply bell = TestHttp.get(base + "/home", t2S);
            step(out, "В шапке каждой страницы — колокольчик и скрипт уведомлений", bell.body.contains("data-bell-toggle") && bell.body.contains("/js/notifications.js"));

            // ================= Журнал =================
            out.println("</ol><h3>Журнал действий администратора</h3><ol>");
            List<String> actions = actionsSince(logFrom);
            step(out, "Каждое действие записано: " + String.join(", ", actions),
                    actions.equals(Arrays.asList("ROLE", "ROLE", "BLOCK", "UNBLOCK", "HIDE_PACK", "RESTORE_PACK", "REJECT_REPORTS", "CLOSE_LOBBY")));
            Reply log = TestHttp.get(base + "/admin?tab=log&action=BLOCK&q=" + t1.getUsername(), adS);
            step(out, "Вкладка «Журнал» с фильтром «Блокировка»: кто (Admin_Yuhnik), над кем, срок и причина",
                    log.body.contains("Admin_Yuhnik") && log.body.contains(t1.getUsername()) && log.body.contains("на 7 дн.: Оскорбления в чате")
                            && !log.body.contains("<td>Пак восстановлен</td>") && log.body.contains("<td>Блокировка</td>"));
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
                for (User u : temps) {
                    userDAO.updateBlock(u.getId(), null, null);
                    com.voicelab.util.AccountGuard.unblocked(u.getId());
                    userDAO.delete(u.getId());
                }
                update("DELETE FROM admin_log WHERE id > " + logFrom);
                update("DELETE FROM notifications WHERE id > " + notesFrom);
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

    /** Сообщение над вкладкой после действия (показывается один раз). */
    private static String flash(String base, String cookie) throws IOException {
        return between(TestHttp.get(base + "/admin", cookie).body, "role=\"status\">", "</div>");
    }

    private static String between(String text, String from, String to) {
        int a = text.indexOf(from);
        if (a < 0) return "";
        int b = text.indexOf(to, a + from.length());
        return b < 0 ? "" : text.substring(a + from.length(), b).trim();
    }

    private static Map<String, Object> json(Reply r) {
        Object o = r.body.startsWith("{") ? JsonUtil.parse(r.body) : null;
        @SuppressWarnings("unchecked")
        Map<String, Object> m = o instanceof Map ? (Map<String, Object>) o : java.util.Collections.emptyMap();
        return m;
    }

    private static int num(Object o) {
        return o instanceof Number ? ((Number) o).intValue() : -1;
    }

    private static List<String> actionsSince(int fromId) throws SQLException {
        List<String> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT action FROM admin_log WHERE id > ? ORDER BY id")) {
            ps.setInt(1, fromId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(rs.getString(1));
            }
        }
        return result;
    }

    private static int maxId(String table) throws SQLException {
        return count("SELECT COALESCE(MAX(id), 0) FROM " + table);
    }

    private static int count(String sql) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void update(String sql) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.executeUpdate();
        }
    }
}
