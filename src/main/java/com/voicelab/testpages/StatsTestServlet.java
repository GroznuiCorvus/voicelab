package com.voicelab.testpages;

import static com.voicelab.testpages.TestHttp.step;

import com.voicelab.dao.PackDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.RoundDAO;
import com.voicelab.dao.StatsDAO;
import com.voicelab.dao.TakeDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.dao.VoteDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.models.Achievement;
import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.PackLine;
import com.voicelab.models.PlayerStats;
import com.voicelab.models.Room;
import com.voicelab.models.Round;
import com.voicelab.models.Take;
import com.voicelab.models.User;
import com.voicelab.models.Vote;
import com.voicelab.models.WeeklyLeader;
import com.voicelab.testpages.TestHttp.Raw;
import com.voicelab.testpages.TestHttp.Reply;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница статистики, значков, игрока недели и субтитров (после плана, 31.10.2026):
 * http://localhost:8080/VoiceLab/test/stats
 * Создаёт временный пак, лобби и раунд с итогами (VoiceMaster против Admin_Yuhnik, голосуют Admin_Yuhnik и Viewer_01),
 * сверяет статистику до и после, профиль, главную и файл .srt; субтитры поверх кадра проверяет браузер.
 * Временные записи в конце удаляются (раунды, голоса и дубли — вместе с паком).
 */
@WebServlet("/test/stats")
public class StatsTestServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private final UserDAO userDAO = new UserDAO();
    private final PackDAO packDAO = new PackDAO();
    private final RoomDAO roomDAO = new RoomDAO();
    private final RoundDAO roundDAO = new RoundDAO();
    private final TakeDAO takeDAO = new TakeDAO();
    private final VoteDAO voteDAO = new VoteDAO();
    private final StatsDAO statsDAO = new StatsDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест статистики и субтитров", "Статистика игрока, значки, игрок недели и субтитры");
        String base = TestHttp.base(req);
        int pack = 0, draft = 0, empty = 0;
        Room room = null;
        try {
            User vm = userDAO.findByUsername("VoiceMaster").orElseThrow(() -> new IOException("нет VoiceMaster"));
            User admin = userDAO.findByUsername("Admin_Yuhnik").orElseThrow(() -> new IOException("нет Admin_Yuhnik"));
            User guest = userDAO.findByUsername("Viewer_01").orElseThrow(() -> new IOException("нет Viewer_01"));
            String stamp = String.valueOf(System.currentTimeMillis());

            // ---------- Статистика до и после раунда ----------
            out.println("<h3>Статистика (StatsDAO) — до и после раунда с итогами</h3><ol>");
            PlayerStats before = statsDAO.stats(vm.getId());
            PlayerStats adminBefore = statsDAO.stats(admin.getId());
            int weekBefore = weekPoints(vm.getId());
            step(out, "До раунда у VoiceMaster: " + line(before), before.getRounds() >= 0 && before.getEarnedCount() >= 0);

            Pack p = new Pack(vm.getId(), "Тест статистики " + stamp, "Пингвины", "/media/video/test-stats.mp4", 0, 12);
            p.setSourceType(Pack.SourceType.LOCAL);
            p.setStatus(Pack.Status.PUBLISHED);
            pack = packDAO.createWithContent(p,
                    Arrays.asList(new PackCharacter("Шкипер", "#5b9dff"), new PackCharacter("Рико", "#4dd4e8")),
                    Arrays.asList(new PackLine(0, 1.0, 3.0, "Улыбаемся и машем."), new PackLine(1, 4.25, 6.5, "Кабум!")));
            List<PackLine> lines = packDAO.findLines(pack);
            room = new Room("Тест статистики", null, Room.Privacy.PUBLIC, vm.getId());
            roomDAO.create(room);
            int round = roundDAO.create(new Round(room.getId(), pack, Round.GameMode.PARALLEL));
            roundDAO.addPlayer(round, vm.getId(), null);
            roundDAO.addPlayer(round, admin.getId(), null);
            Take take = new Take(round, vm.getId(), lines.get(0).getId(), "/media/take/test-stats-" + stamp + ".webm", 2000);
            take.setEffect(Take.Effect.ROBOT);
            takeDAO.save(take);
            voteDAO.vote(new Vote(round, admin.getId(), vm.getId()));
            voteDAO.vote(new Vote(round, guest.getId(), vm.getId()));
            roundDAO.addScore(round, vm.getId(), 4);
            roundDAO.addScore(round, admin.getId(), 1);
            roundDAO.setPhase(round, Round.Phase.RESULTS, null);
            packDAO.toggleLike(admin.getId(), pack);
            packDAO.toggleLike(vm.getId(), pack);          // свой лайк в статистику не идёт

            PlayerStats after = statsDAO.stats(vm.getId());
            PlayerStats adminAfter = statsDAO.stats(admin.getId());
            step(out, "После раунда у VoiceMaster: " + line(after), true);
            step(out, "Раундов +1, очков +4, дублей +1, голосов +2",
                    after.getRounds() == before.getRounds() + 1 && after.getPoints() == before.getPoints() + 4
                            && after.getTakes() == before.getTakes() + 1 && after.getVotes() == before.getVotes() + 2);
            step(out, "Победа засчитана VoiceMaster (2 голоса против 0), Admin_Yuhnik — нет",
                    after.getWins() == before.getWins() + 1 && adminAfter.getWins() == adminBefore.getWins()
                            && adminAfter.getRounds() == adminBefore.getRounds() + 1);
            step(out, "Лайк Admin_Yuhnik на пак засчитан, свой лайк — нет: лайков " + before.getLikes() + " → " + after.getLikes(),
                    after.getLikes() == before.getLikes() + 1);
            step(out, "Опубликованных паков +1, эффект «Робот» учтён: эффектов " + after.getEffects(),
                    after.getPacks() == before.getPacks() + 1 && after.getEffects() >= Math.max(1, before.getEffects()));
            Achievement.Progress win = after.getAchievements().stream().filter(a -> a.getAchievement() == Achievement.FIRST_WIN).findFirst().get();
            Achievement.Progress author = after.getAchievements().stream().filter(a -> a.getAchievement() == Achievement.AUTHOR).findFirst().get();
            step(out, "Значки «Первая победа» и «Автор» получены; всего значков " + after.getEarnedCount() + " из " + Achievement.values().length,
                    win.isEarned() && author.isEarned() && after.getEarnedCount() >= before.getEarnedCount());
            int weekAfter = weekPoints(vm.getId());
            step(out, "Очки недели VoiceMaster: " + weekBefore + " → " + weekAfter + " (раунд начат сейчас)", weekAfter == weekBefore + 4);

            // ---------- Профиль и главная ----------
            out.println("</ol><h3>Профиль и главная</h3><ol>");
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String guestS = TestHttp.login(base, "Viewer_01", "guest123");
            Reply profile = TestHttp.get(base + "/profile", vmS);
            step(out, "/profile показывает те же числа, что StatsDAO: раунды " + after.getRounds() + ", победы " + after.getWins()
                            + ", очки " + after.getPoints(),
                    profile.status == 200 && stat(profile.body, "rounds") == after.getRounds() && stat(profile.body, "wins") == after.getWins()
                            && stat(profile.body, "points") == after.getPoints() && stat(profile.body, "votes") == after.getVotes()
                            && stat(profile.body, "likes") == after.getLikes() && stat(profile.body, "takes") == after.getTakes());
            step(out, "Значки на странице: " + count(profile.body, "data-badge=") + " (все), полученных " + count(profile.body, "badge is-earned"),
                    count(profile.body, "data-badge=") == Achievement.values().length
                            && count(profile.body, "badge is-earned") == after.getEarnedCount()
                            && profile.body.contains("data-badge=\"FIRST_WIN\""));
            Reply guestProfile = TestHttp.get(base + "/profile", guestS);
            step(out, "Профиль гостя Viewer_01 тоже со статистикой (голосовал, но сам не играл)",
                    guestProfile.status == 200 && guestProfile.body.contains("data-stats"));
            List<WeeklyLeader> leaders = statsDAO.weeklyLeaders(7, 3);
            Reply home = TestHttp.get(base + "/home", vmS);
            step(out, "Главная: «Игрок недели» — " + (leaders.isEmpty() ? "—" : leaders.get(0).getUsername() + ", " + leaders.get(0).getPointsText()),
                    home.status == 200 && home.body.contains("data-leaders") && !leaders.isEmpty()
                            && home.body.contains("data-leader=\"" + leaders.get(0).getUserId() + "\""));
            step(out, "Лидеры недели — по убыванию очков, не больше трёх, без нулевых",
                    leaders.size() <= 3 && leaders.stream().allMatch(l -> l.getPoints() > 0)
                            && (leaders.size() < 2 || leaders.get(0).getPoints() >= leaders.get(1).getPoints()));

            // ---------- Субтитры .srt ----------
            out.println("</ol><h3>Субтитры .srt (/api/packs/{id}/subtitles.srt)</h3><ol>");
            Raw srt = TestHttp.raw(base + "/api/packs/" + pack + "/subtitles.srt", guestS, null);
            String text = new String(srt.body, StandardCharsets.UTF_8);
            step(out, "Опубликованный пак: 200, " + srt.header("Content-Type") + ", с BOM",
                    srt.status == 200 && String.valueOf(srt.header("Content-Type")).startsWith("application/x-subrip") && text.startsWith("\uFEFF1\r\n"));
            step(out, "Содержимое: " + text.replace("\uFEFF", "").trim().replace("\r\n", " | "),
                    text.contains("1\r\n00:00:01,000 --> 00:00:03,000\r\nШкипер: Улыбаемся и машем.\r\n")
                            && text.contains("2\r\n00:00:04,250 --> 00:00:06,500\r\nРико: Кабум!\r\n"));
            step(out, "Имя файла — название пака: " + srt.header("Content-Disposition"),
                    String.valueOf(srt.header("Content-Disposition")).contains("filename*=UTF-8''%D0%A2%D0%B5%D1%81%D1%82"));
            Pack d = new Pack(vm.getId(), "Тест черновика субтитров " + stamp, "Пингвины", "/media/video/test-stats.mp4", 0, 12);
            d.setSourceType(Pack.SourceType.LOCAL);
            d.setStatus(Pack.Status.DRAFT);
            draft = packDAO.createWithContent(d, Arrays.asList(new PackCharacter("Шкипер", "#5b9dff")),
                    Arrays.asList(new PackLine(0, 1.0, 3.0, "Секретный план.")));
            step(out, "Черновик: автору — 200, чужому — 404",
                    TestHttp.raw(base + "/api/packs/" + draft + "/subtitles.srt", vmS, null).status == 200
                            && TestHttp.raw(base + "/api/packs/" + draft + "/subtitles.srt", guestS, null).status == 404);
            Pack e = new Pack(vm.getId(), "Тест пустых реплик " + stamp, "Пингвины", "/media/video/test-stats.mp4", 0, 12);
            e.setSourceType(Pack.SourceType.LOCAL);
            e.setStatus(Pack.Status.DRAFT);
            empty = packDAO.createWithContent(e, Arrays.asList(new PackCharacter("Шкипер", "#5b9dff")),
                    Arrays.asList(new PackLine(0, 1.0, 3.0, "")));
            step(out, "Реплики без текста — 409 «нет реплик с текстом»",
                    TestHttp.raw(base + "/api/packs/" + empty + "/subtitles.srt", vmS, null).status == 409);
            step(out, "Без входа — на страницу входа", TestHttp.raw(base + "/api/packs/" + pack + "/subtitles.srt", null, null).status == 302);
            step(out, "Кнопка «Субтитры .srt» на странице пака", TestHttp.get(base + "/packs/" + pack, guestS).body.contains("/api/packs/" + pack + "/subtitles.srt"));
            Reply results = TestHttp.get(base + "/results/" + round, vmS);
            step(out, "Итоги раунда: флажок «Субтитры в видео» и ссылка на .srt у панели экспорта (" + results.status + ")",
                    results.status == 200 && results.body.contains("data-export-subtitles") && results.body.contains("/subtitles.srt"));
        } catch (Exception ex) {
            step(out, "Исключение: " + String.valueOf(ex), false);
        } finally {
            try {
                if (pack > 0) packDAO.delete(pack);       // раунд, голоса, дубли и лайки — каскадом
                if (draft > 0) packDAO.delete(draft);
                if (empty > 0) packDAO.delete(empty);
                if (room != null) {
                    LobbyManager.get().forget(room.getJoinCode());
                    roomDAO.delete(room.getId());
                }
            } catch (Exception ignored) {
                // временные записи можно удалить вручную
            }
        }

        // ---------- Субтитры поверх кадра: тот же export.js, что при записи видео ----------
        out.println("</ol><h3>Субтитры в видео (в браузере, VLExport.drawSubtitle на canvas)</h3>"
                + "<ol id='audio' data-state='running'><li>Идёт отрисовка…</li></ol>");
        out.println("<script src='" + req.getContextPath() + "/js/export.js'></script>");
        out.println("<script>" + CANVAS_TESTS + "</script>");
        out.println("</body></html>");
    }

    /** Кадр 640×360 чёрный; субтитр рисуется в момент реплики и не рисуется между репликами. */
    private static final String CANVAS_TESTS = String.join("\n",
            "(function () {",
            "  var list = document.getElementById('audio'), results = [];",
            "  function step(text, ok) { results.push('<li class=\"' + (ok ? 'ok' : 'fail') + '\">' + (ok ? '✔ ' : '✘ ') + text + '</li>'); }",
            "  var c = document.createElement('canvas'); c.width = 640; c.height = 360; var g = c.getContext('2d');",
            "  var script = { characters: [{ id: 7, name: 'Шкипер', color: '#ff0000' }], lines: [{ character: 7, start: 1, end: 3, text: 'Улыбаемся и машем, парни, просто улыбаемся и машем всем вокруг, пока нас не заметили' }, { character: 7, start: 4, end: 5, text: '  ' }] };",
            "  var subs = VLExport.subtitles(script);",
            "  step('VLExport.subtitles: пустая реплика пропущена, имя и цвет персонажа подставлены', subs.length === 1 && subs[0].name === 'Шкипер' && subs[0].color === '#ff0000');",
            "  function frame(t) { g.fillStyle = '#000'; g.fillRect(0, 0, 640, 360); VLExport.drawSubtitle(g, 640, 360, subs, t); return g.getImageData(0, 0, 640, 360).data; }",
            "  function count(d, y0, y1, test) { var n = 0; for (var y = y0; y < y1; y++) for (var x = 0; x < 640; x++) { var i = (y * 640 + x) * 4; if (test(d[i], d[i + 1], d[i + 2])) n++; } return n; }",
            "  var during = frame(2), white = count(during, 240, 360, function (r, g, b) { return r > 200 && g > 200 && b > 200; }), red = count(during, 240, 360, function (r, g, b) { return r > 200 && g < 60 && b < 60; });",
            "  var top = count(during, 0, 200, function (r, g, b) { return r + g + b > 30; });",
            "  step('Во время реплики: текст в нижней части кадра (белых точек ' + white + '), имя — цветом персонажа (' + red + ')', white > 300 && red > 50);",
            "  step('Верх кадра не закрыт субтитром (точек ' + top + ')', top === 0);",
            "  var between = frame(3.5), any = count(between, 0, 360, function (r, g, b) { return r + g + b > 30; });",
            "  step('Между репликами кадр без субтитра (точек ' + any + ')', any === 0);",
            "  list.innerHTML = results.join('');",
            "  list.setAttribute('data-state', 'done');",
            "})();");

    private int weekPoints(int userId) throws java.sql.SQLException {
        return statsDAO.weeklyLeaders(7, 1000).stream().filter(l -> l.getUserId() == userId).mapToInt(WeeklyLeader::getPoints).findFirst().orElse(0);
    }

    private static String line(PlayerStats s) {
        return "раундов " + s.getRounds() + ", побед " + s.getWins() + ", очков " + s.getPoints() + ", дублей " + s.getTakes()
                + ", голосов " + s.getVotes() + ", лайков " + s.getLikes() + ", паков " + s.getPacks() + ", значков " + s.getEarnedCount();
    }

    /** Число из &lt;dd data-stat="имя"&gt;. */
    private static int stat(String html, String name) {
        Matcher m = Pattern.compile("data-stat=\"" + name + "\">(\\d+)<").matcher(html);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static int count(String html, String what) {
        int n = 0;
        for (int i = html.indexOf(what); i >= 0; i = html.indexOf(what, i + 1)) n++;
        return n;
    }
}
