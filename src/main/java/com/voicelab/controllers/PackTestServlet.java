package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.dao.VoteDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.PackLine;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.models.Vote;
import com.voicelab.util.DBConnection;
import com.voicelab.util.LobbyCodeUtil;

import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 10: http://localhost:8080/VoiceLab/test/packs
 * База из 16 таблиц, код лобби, PackDAO (создание пака с персонажами и репликами, поиск, подписка, лайк, жалоба),
 * RoundDAO, TakeDAO (перезапись дубля), VoteDAO (запрет голоса за себя) и каскадное удаление.
 * Работает на временных комнате и паке, в конце удаляет их.
 */
@WebServlet("/test/packs")
public class PackTestServlet extends HttpServlet {

    private final PackDAO packDAO = new PackDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final RoundDAO roundDAO = new RoundDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final VoteDAO voteDAO = new VoteDAO();
    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест паков и раундов", "День 10 — проверка базы данных и DAO для паков и игровых раундов");

        String base = TestHttp.base(req);
        String title = "Тест_" + System.currentTimeMillis();
        int packId = 0;
        int roomId = 0;

        try {
            User vm = user("VoiceMaster");
            User viewer = user("Viewer_01");
            User admin = user("Admin_Yuhnik");

            // ---------- Схема ----------
            out.println("<h3>База данных</h3><ol>");
            int tables = count("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()");
            step(out, "В базе voicelab_db " + tables + " таблиц (6 дней 1–8, 10 для паков и игры, saved_dubs с 18-го, export_likes с 19-го, admin_log и notifications с 20-го дня)", tables == 20);

            // ---------- Код лобби ----------
            out.println("</ol><h3>Код лобби (LobbyCodeUtil)</h3><ol>");
            Set<String> codes = new HashSet<>();
            boolean allValid = true;
            for (int i = 0; i < 1000; i++) {
                String code = LobbyCodeUtil.generate();
                allValid &= LobbyCodeUtil.isValid(code) && !code.matches(".*[0O1I].*");
                codes.add(code);
            }
            step(out, "1000 кодов: все из 6 символов без 0, O, 1, I; разных — " + codes.size(), allValid && codes.size() >= 999);
            step(out, "Ввод « k7px4m » приводится к «" + LobbyCodeUtil.normalize(" k7px4m ") + "», «AB0CD1» отклоняется",
                    "K7PX4M".equals(LobbyCodeUtil.normalize(" k7px4m ")) && !LobbyCodeUtil.isValid("AB0CD1"));

            Room room = new Room(title, "Временное лобби для проверки", Room.Privacy.PUBLIC, vm.getId());
            roomId = roomDAO.create(room);
            Optional<Room> byCode = roomDAO.findByJoinCode(room.getJoinCode().toLowerCase());
            step(out, "Новая комната получила код " + room.getJoinCode() + " и находится по нему даже строчными буквами",
                    roomId > 0 && LobbyCodeUtil.isValid(room.getJoinCode()) && byCode.isPresent() && byCode.get().getId() == roomId);
            Room saved = byCode.orElse(room);
            step(out, "Настройки лобби по умолчанию: режим " + saved.getGameMode() + ", до " + saved.getMaxPlayers()
                            + " игроков, пак не выбран, режим стримера выключен",
                    saved.getGameMode() == Round.GameMode.PARALLEL && saved.getMaxPlayers() == 8
                            && saved.getPackId() == null && !saved.isStreamerMode());

            // ---------- Пак с персонажами и репликами ----------
            out.println("</ol><h3>Пак с персонажами и репликами (PackDAO)</h3><ol>");
            Pack pack = new Pack(vm.getId(), title, "Spring", "WhWc3b3KhnY", 40, 70);
            pack.setCredit("Blender Studio, лицензия CC BY");
            List<PackCharacter> characters = Arrays.asList(new PackCharacter("Пастушка", "#ffd23f"),
                    new PackCharacter("Пёс", "#ff9f43"));
            List<PackLine> lines = Arrays.asList(
                    new PackLine(0, 1.0, 3.5, "Просыпайся, весна пришла!"),
                    new PackLine(1, 4.0, 5.5, "Ещё минуточку…"),
                    new PackLine(0, 6.0, 9.0, "Духи леса ждать не будут."));
            packId = packDAO.createWithContent(pack, characters, lines);
            Pack loaded = packDAO.findById(packId, vm.getId()).orElse(null);
            step(out, "Пак «" + title + "» создан в одной транзакции: персонажей " + (loaded == null ? 0 : loaded.getCharacters().size())
                            + ", реплик " + (loaded == null ? 0 : loaded.getLines().size()) + ", статус " + (loaded == null ? "-" : loaded.getStatus()),
                    loaded != null && loaded.getCharacters().size() == 2 && loaded.getLines().size() == 3 && loaded.isDraft());
            step(out, "Реплики по порядку, у каждой — имя и цвет персонажа: " + (loaded == null ? "-" : loaded.getLines().get(1)),
                    loaded != null && "Пёс".equals(loaded.getLines().get(1).getCharacter())
                            && "#ff9f43".equals(loaded.getLines().get(1).getColor()) && loaded.getLines().get(2).getLineOrder() == 3);
            step(out, "У персонажа считается число реплик: Пастушка — " + (loaded == null ? "-" : loaded.getCharacters().get(0).getLinesText()),
                    loaded != null && loaded.getCharacters().get(0).getLineCount() == 2);

            boolean tooLong;
            try {
                packDAO.create(new Pack(vm.getId(), title + "_long", "Spring", "WhWc3b3KhnY", 0, 150));
                tooLong = false;
            } catch (SQLException e) {
                tooLong = true;
            }
            step(out, "Фрагмент длиннее 2 минут (0–150 с) база не принимает (CHECK)", tooLong
                    && count("SELECT COUNT(*) FROM packs WHERE title = ?", title + "_long") == 0);

            // ---------- Каталог ----------
            out.println("</ol><h3>Каталог и черновики</h3><ol>");
            step(out, "Черновик не попадает в каталог, но виден автору во вкладке «Мои паки»",
                    packDAO.search(PackDAO.Tab.ALL, title, null, null, vm.getId()).isEmpty()
                            && packDAO.search(PackDAO.Tab.MINE, title, null, null, vm.getId()).size() == 1);

            String vmSession = TestHttp.login(base, "VoiceMaster", "user123");
            String viewerSession = TestHttp.login(base, "Viewer_01", "guest123");
            Reply r = TestHttp.get(base + "/packs/" + packId, viewerSession);
            Reply own = TestHttp.get(base + "/packs/" + packId, vmSession);
            step(out, "Чужой черновик по прямой ссылке → код " + r.status + ", автору страница открывается (код " + own.status + ")",
                    r.status == 404 && own.status == 200 && own.body.contains("Черновик"));

            packDAO.updateStatus(packId, Pack.Status.PUBLISHED);
            List<Pack> found = packDAO.search(PackDAO.Tab.ALL, title.toLowerCase(), 2, PackDAO.Sort.NEW, vm.getId());
            step(out, "После публикации пак находится в каталоге поиском без учёта регистра и фильтром «2 персонажа»",
                    found.size() == 1 && found.get(0).getId() == packId);
            step(out, "Знак % в поиске ищется как обычный символ (паков с «%» в названии нет)",
                    packDAO.search(PackDAO.Tab.ALL, "%", null, null, 0).isEmpty());

            r = TestHttp.get(base + "/api/packs", vmSession);
            int published = packDAO.countPublished();
            step(out, "Каталог на главной берёт паки из базы: /api/packs вернул " + total(r) + ", опубликовано в базе " + published,
                    r.status == 200 && total(r) == published && r.body.contains(title));

            // ---------- Подписки, лайки, жалобы ----------
            out.println("</ol><h3>Подписка, лайк, жалоба</h3><ol>");
            boolean subscribed = packDAO.toggleSubscription(viewer.getId(), packId);
            boolean inSubs = packDAO.search(PackDAO.Tab.SUBS, null, null, null, viewer.getId()).stream()
                    .map(Pack::getId).anyMatch(Integer.valueOf(packId)::equals);
            boolean unsubscribed = !packDAO.toggleSubscription(viewer.getId(), packId);
            step(out, "Подписка: пак появляется во вкладке «Подписки», повторное нажатие отписывает", subscribed && inSubs && unsubscribed);

            packDAO.toggleLike(viewer.getId(), packId);
            packDAO.toggleLike(admin.getId(), packId);
            Pack liked = packDAO.findById(packId, viewer.getId()).orElse(null);
            step(out, "Лайки двух игроков: " + (liked == null ? "-" : liked.getLikes()) + ", у Viewer_01 отмечено «нравится»",
                    liked != null && liked.getLikes() == 2 && liked.isLiked());
            packDAO.toggleLike(admin.getId(), packId);
            step(out, "Повторный лайк снимает его: осталось " + packDAO.findById(packId, 0).map(Pack::getLikes).orElse(-1),
                    packDAO.findById(packId, 0).map(Pack::getLikes).orElse(-1) == 1);

            r = TestHttp.post(base + "/api/packs/" + packId + "/like", vmSession);
            step(out, "Лайк через /api/packs/{id}/like → " + r.body, r.status == 200 && r.body.contains("\"liked\":true") && r.body.contains("\"likes\":2"));

            boolean first = packDAO.report(packId, viewer.getId(), PackDAO.ReportReason.COPYRIGHT, "Похоже на чужое видео");
            boolean second = packDAO.report(packId, viewer.getId(), PackDAO.ReportReason.OTHER, null);
            r = TestHttp.post(base + "/api/packs/" + packId + "/report", viewerSession, "reason", "OFFENSIVE");
            step(out, "Жалоба принимается один раз от игрока: повторная отклонена, через API — код " + r.status,
                    first && !second && r.status == 409 && packDAO.countReports(packId) == 1);

            // ---------- Раунд, дубли, голоса ----------
            out.println("</ol><h3>Раунд, дубли и голосование</h3><ol>");
            Round round = new Round(roomId, packId, Round.GameMode.PARALLEL);
            int roundId = roundDAO.create(round);
            roundDAO.addPlayer(roundId, vm.getId(), null);
            roundDAO.addPlayer(roundId, viewer.getId(), null);
            Map<Integer, Integer> players = roundDAO.findPlayers(roundId);
            step(out, "Раунд " + roundId + " в параллельном режиме, фаза " + round.getPhase() + ", игроков " + players.size(),
                    roundId > 0 && players.size() == 2 && players.containsKey(vm.getId()));

            int lineId = loaded == null ? 0 : loaded.getLines().get(0).getId();
            Take take = new Take(roundId, vm.getId(), lineId, "/uploads/takes/test_1.webm", 2400);
            int takeId = takeDAO.save(take);
            step(out, "Дубль первой реплики сохранён, id=" + takeId, takeId > 0);

            Take again = new Take(roundId, vm.getId(), lineId, "/uploads/takes/test_2.webm", 2100);
            again.setEffect(Take.Effect.CHIPMUNK);
            int againId = takeDAO.save(again);
            Take stored = takeDAO.find(roundId, vm.getId(), lineId).orElse(null);
            step(out, "Перезапись реплики заменила дубль: тот же id=" + againId + ", файл " + (stored == null ? "-" : stored.getFileUrl())
                            + ", эффект " + (stored == null ? "-" : stored.getEffect()),
                    againId == takeId && stored != null && stored.getFileUrl().endsWith("test_2.webm")
                            && stored.getEffect() == Take.Effect.CHIPMUNK && takeDAO.findByPlayer(roundId, vm.getId()).size() == 1);

            boolean selfRejected;
            try {
                voteDAO.vote(new Vote(roundId, vm.getId(), vm.getId()));
                selfRejected = false;
            } catch (IllegalArgumentException e) {
                selfRejected = true;
            }
            step(out, "Голос за себя отклоняет сервер (VoteDAO)", selfRejected);

            boolean checkRejected;
            try (Connection con = DBConnection.getConnection();
                 PreparedStatement ps = con.prepareStatement("INSERT INTO votes (round_id, voter_id, target_id) VALUES (?, ?, ?)")) {
                ps.setInt(1, roundId);
                ps.setInt(2, vm.getId());
                ps.setInt(3, vm.getId());
                ps.executeUpdate();
                checkRejected = false;
            } catch (SQLException e) {
                checkRejected = true;
            }
            step(out, "Такой же голос напрямую в базу тоже не проходит (CHECK voter_id <> target_id)", checkRejected);

            boolean outsiderRejected;
            try {
                voteDAO.vote(new Vote(roundId, vm.getId(), admin.getId()));
                outsiderRejected = false;
            } catch (IllegalArgumentException e) {
                outsiderRejected = true;
            }
            step(out, "Голос за того, кто не играл в раунде, отклоняется", outsiderRejected);

            voteDAO.vote(new Vote(roundId, vm.getId(), viewer.getId()));
            voteDAO.vote(new Vote(roundId, vm.getId(), viewer.getId()));
            Map<Integer, Integer> result = voteDAO.countByTarget(roundId);
            step(out, "Голос VoiceMaster за Viewer_01 учтён один раз: голосов у Viewer_01 — " + result.getOrDefault(viewer.getId(), 0),
                    result.getOrDefault(viewer.getId(), 0) == 1 && voteDAO.countVoters(roundId) == 1);

            // ---------- Каскадное удаление ----------
            out.println("</ol><h3>Каскадное удаление</h3><ol>");
            packDAO.toggleSubscription(viewer.getId(), packId);
            update("UPDATE rooms SET pack_id = ? WHERE id = ?", packId, roomId);
            boolean deleted = packDAO.delete(packId);
            int left = count("SELECT (SELECT COUNT(*) FROM pack_characters WHERE pack_id = ?) + (SELECT COUNT(*) FROM pack_lines WHERE pack_id = ?)"
                            + " + (SELECT COUNT(*) FROM rounds WHERE pack_id = ?) + (SELECT COUNT(*) FROM takes WHERE round_id = ?)"
                            + " + (SELECT COUNT(*) FROM votes WHERE round_id = ?) + (SELECT COUNT(*) FROM pack_likes WHERE pack_id = ?)"
                            + " + (SELECT COUNT(*) FROM pack_subscriptions WHERE pack_id = ?) + (SELECT COUNT(*) FROM pack_reports WHERE pack_id = ?)",
                    packId, packId, packId, roundId, roundId, packId, packId, packId);
            step(out, "Удаление пака удалило персонажей, реплики, раунд, дубли, голоса, лайки, подписки и жалобы (осталось строк: " + left + ")",
                    deleted && left == 0);
            Optional<Room> lobby = roomDAO.findById(roomId);
            step(out, "Лобби осталось, выбранный в нём пак сброшен (pack_id = NULL)",
                    lobby.isPresent() && lobby.get().getPackId() == null);
            packId = 0;

            step(out, "Временное лобби удалено", roomDAO.delete(roomId));
            roomId = 0;
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>"
                    + "<p>Проверь: выполнен ли database/setup.sql дня 10 (16 таблиц).</p>");
        } finally {
            cleanup(packId, roomId);
        }
        out.println("</body></html>");
    }

    // ======================== Вспомогательные методы ========================

    private User user(String username) throws SQLException {
        return userDAO.findByUsername(username).orElseThrow(() -> new IllegalStateException("нет пользователя " + username));
    }

    private static int total(Reply r) {
        Matcher m = Pattern.compile("\"total\":(\\d+)").matcher(r.body);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static int count(String sql, Object... params) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private static void update(String sql, Object... params) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            ps.executeUpdate();
        }
    }

    /** Удаляет временные пак и лобби, если проверка прервалась на середине. */
    private void cleanup(int packId, int roomId) {
        try {
            if (packId > 0) packDAO.delete(packId);
            if (roomId > 0) roomDAO.delete(roomId);
        } catch (SQLException ignored) {
            // временные записи останутся в БД, их можно удалить вручную
        }
    }
}
