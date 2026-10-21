package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.Pack;
import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 12: http://localhost:8080/VoiceLab/test/editor
 * Разбор JSON, редактор разметки (/packs/edit), автосохранение (/packs/markup) с проверками,
 * публикация (/packs/publish): права на видео, реплика без текста, пересечения, персонаж без реплик.
 * Работает на временном черновике (ролик YouTube Sintel, фрагмент 30 с), в конце удаляет его.
 */
@WebServlet("/test/editor")
public class PackEditorTestServlet extends HttpServlet {

    private final PackDAO packDAO = new PackDAO();
    private final UserDAO userDAO = new UserDAO();

    @Override
    @SuppressWarnings("unchecked")
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест редактора разметки", "День 12 — проверка разметки реплик и публикации пака");

        String base = TestHttp.base(req);
        String ctx = req.getContextPath();
        String title = "Тест_" + System.currentTimeMillis();
        int packId = 0;

        try {
            // ---------- JSON ----------
            out.println("<h3>Разбор JSON (JsonUtil.parse)</h3><ol>");
            Object parsed = JsonUtil.parse("{\"a\":[1,2.5,-3e2],\"b\":{\"t\":\"При\\u0432ет \\\"мир\\\"\"},\"c\":true,\"d\":null}");
            Map<String, Object> m = (Map<String, Object>) parsed;
            step(out, "Объект, массив, числа, вложенный объект, \\u-escape, true и null: " + m,
                    ((List<Object>) m.get("a")).get(2).equals(-300.0) && "Привет \"мир\"".equals(((Map<String, Object>) m.get("b")).get("t"))
                            && Boolean.TRUE.equals(m.get("c")) && m.containsKey("d") && m.get("d") == null);
            int broken = 0;
            for (String bad : new String[]{"{\"a\":}", "[1,2", "{\"a\":1}x", "{a:1}", "\"\\q\"", "[[[[[[[[[[[[[[[[[[[1]]]]]]]]]]]]]]]]]]"}) {
                try { JsonUtil.parse(bad); } catch (IllegalArgumentException e) { broken++; }
            }
            step(out, "Неверный JSON и слишком глубокая вложенность отклоняются: " + broken + " из 6", broken == 6);

            // ---------- Редактор ----------
            out.println("</ol><h3>Редактор (/packs/edit)</h3><ol>");
            User vm = userDAO.findByUsername("VoiceMaster").orElseThrow(IllegalStateException::new);
            Pack pack = new Pack(vm.getId(), title, "Sintel", "eRsGyueVLvQ", 180, 210);
            pack.setCredit("Blender Foundation, лицензия CC BY");
            packId = packDAO.create(pack);
            String vmS = TestHttp.login(base, "VoiceMaster", "user123");
            String other = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            String guest = TestHttp.login(base, "Viewer_01", "guest123");

            Reply r = TestHttp.get(base + "/packs/edit?id=" + packId, vmS);
            step(out, "Автор открывает редактор: таймлайн, таблица реплик, персонажи, публикация",
                    r.status == 200 && r.body.contains("data-track") && r.body.contains("data-lines") && r.body.contains("data-cast")
                            && r.body.contains("name=\"rights\""));
            step(out, "Гостю чужой черновик не открыть → " + TestHttp.get(base + "/packs/edit?id=" + packId, guest).status
                            + "; администратор может (" + TestHttp.get(base + "/packs/edit?id=" + packId, other).status + ")",
                    TestHttp.get(base + "/packs/edit?id=" + packId, guest).status == 404
                            && TestHttp.get(base + "/packs/edit?id=" + packId, other).status == 200);
            Reply published = TestHttp.get(base + "/packs/edit?id=6", vmS);
            step(out, "Опубликованный пак в редактор не открывается — перенаправление на " + published.location,
                    published.status == 302 && (ctx + "/packs/6").equals(published.location));

            // ---------- Автосохранение ----------
            out.println("</ol><h3>Автосохранение (/packs/markup)</h3><ol>");
            String draft = "{\"characters\":[{\"name\":\"Синтел\",\"color\":\"#ff6fb1\"},{\"name\":\"Страж\",\"color\":\"#d9b38c\"}],"
                    + "\"lines\":[{\"character\":1,\"start\":4.04,\"end\":7.5,\"text\":\"Что привело тебя к стражам?\"},"
                    + "{\"character\":0,\"start\":1.0,\"end\":3.2,\"text\":\"\"}]}";
            r = postJson(base + "/packs/markup?id=" + packId, vmS, draft);
            Pack saved = packDAO.findById(packId, 0).orElse(null);
            step(out, "Черновик разметки сохранён (реплика без текста допустима): " + r.body,
                    r.status == 200 && r.body.contains("\"saved\":true") && saved != null
                            && saved.getCharacters().size() == 2 && saved.getLines().size() == 2);
            step(out, "Реплики упорядочены по времени, тайм-код 4,04 округлён до 0,1 с: " + (saved == null ? "-" : saved.getLines()),
                    saved != null && saved.getLines().get(0).getStartTime() == 1.0 && saved.getLines().get(1).getStartTime() == 4.0
                            && "Страж".equals(saved.getLines().get(1).getCharacter()));
            step(out, "Ответ сразу сообщает, что мешает публикации: «У реплики 1 нет текста»", r.body.contains("У реплики 1 нет текста"));

            r = TestHttp.get(base + "/packs/edit?id=" + packId, vmS);
            step(out, "После перезагрузки страницы разметка на месте (JSON в странице)",
                    r.body.contains("Что привело тебя к стражам?") && r.body.contains("\"start\":4.0"));

            int rejected = 0;
            String[] bad = {
                    "{\"characters\":[{\"name\":\"А\",\"color\":\"#123456\"}],\"lines\":[]}",                                      // цвет не из палитры
                    "{\"characters\":[{\"name\":\"А\",\"color\":\"#ff6fb1\"}],\"lines\":[{\"character\":0,\"start\":25,\"end\":31,\"text\":\"\"}]}", // за концом фрагмента
                    "{\"characters\":[{\"name\":\"А\",\"color\":\"#ff6fb1\"}],\"lines\":[{\"character\":3,\"start\":1,\"end\":2,\"text\":\"\"}]}",  // нет такого персонажа
                    "{\"characters\":[{\"name\":\"А\",\"color\":\"#ff6fb1\"},{\"name\":\"а\",\"color\":\"#5b9dff\"}],\"lines\":[]}",              // одинаковые имена
                    "{\"characters\":[" + nine() + "],\"lines\":[]}",                                                                   // 9 персонажей
                    "{\"characters\":[], \"lines\":"                                                                                     // оборванный JSON
            };
            String lastError = "";
            for (String body : bad) {
                Reply x = postJson(base + "/packs/markup?id=" + packId, vmS, body);
                if (x.status == 400) rejected++;
                lastError = x.body;
            }
            step(out, "Неверная разметка не сохраняется (чужой цвет, за концом фрагмента, нет персонажа, одинаковые имена, 9 персонажей, оборванный JSON): "
                    + rejected + " из 6, например " + lastError, rejected == 6 && packDAO.findById(packId, 0).get().getLines().size() == 2);
            r = postJson(base + "/packs/markup?id=" + packId, guest, draft);
            step(out, "Чужому сохранить разметку нельзя → код " + r.status, r.status == 404);

            // ---------- Публикация ----------
            out.println("</ol><h3>Публикация (/packs/publish)</h3><ol>");
            r = TestHttp.post(base + "/packs/publish", vmS, "id", String.valueOf(packId), "rights", "on");
            step(out, "Пак с репликой без текста не публикуется", r.status == 200 && r.body.contains("У реплики 1 нет текста")
                    && packDAO.findById(packId, 0).get().isDraft());

            postJson(base + "/packs/markup?id=" + packId, vmS, draft.replace("\"text\":\"\"", "\"text\":\"Я ищу дракона\"")
                    .replace("\"start\":1.0,\"end\":3.2", "\"start\":1.0,\"end\":5.0").replace("\"character\":0", "\"character\":1"));
            r = TestHttp.post(base + "/packs/publish", vmS, "id", String.valueOf(packId), "rights", "on");
            step(out, "Пересекающиеся реплики одного персонажа и персонаж без реплик не публикуются",
                    r.body.contains("одного персонажа пересекаются") && r.body.contains("нет реплик"));

            postJson(base + "/packs/markup?id=" + packId, vmS, draft.replace("\"text\":\"\"", "\"text\":\"Я ищу дракона\""));
            r = TestHttp.post(base + "/packs/publish", vmS, "id", String.valueOf(packId));
            step(out, "Без отметки о правах на видео пак не публикуется", r.body.contains("Подтвердите, что у вас есть права")
                    && packDAO.findById(packId, 0).get().isDraft());

            r = TestHttp.post(base + "/packs/publish", guest, "id", String.valueOf(packId), "rights", "on");
            step(out, "Чужой черновик опубликовать нельзя → код " + r.status, r.status == 404);

            r = TestHttp.post(base + "/packs/publish", vmS, "id", String.valueOf(packId), "rights", "on");
            Pack done = packDAO.findById(packId, 0).orElse(null);
            step(out, "Исправленный пак опубликован → " + r.location + ": статус " + (done == null ? "-" : done.getStatus())
                            + ", права подтверждены, дата публикации " + (done == null ? "-" : done.getPublishedAt()),
                    r.status == 302 && done != null && done.isPublished() && done.isRightsConfirmed() && done.getPublishedAt() != null);
            r = TestHttp.get(base + "/api/packs?q=" + URLEncoder.encode(title, "UTF-8"), guest);
            step(out, "Опубликованный пак виден в каталоге другим игрокам, отмечен «Новый»",
                    r.body.contains("\"id\":" + packId + ",") && r.body.contains("\"fresh\":true"));
            r = postJson(base + "/packs/markup?id=" + packId, vmS, draft);
            step(out, "Разметку опубликованного пака больше не изменить → код " + r.status, r.status == 409);

            step(out, "Временный пак удалён", packDAO.delete(packId));
            packId = 0;
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>"
                    + "<p>Проверь: выполнен ли database/migrations/day12_publish.sql (столбцы rights_confirmed и published_at).</p>");
        } finally {
            try { if (packId > 0) packDAO.delete(packId); } catch (Exception ignored) { /* удалить вручную */ }
        }
        out.println("</body></html>");
    }

    /** POST с телом JSON, как автосохранение редактора. */
    private static Reply postJson(String url, String cookie, String json) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setInstanceFollowRedirects(false);
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Cookie", cookie);
        con.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = con.getOutputStream()) {
            os.write(json.getBytes(StandardCharsets.UTF_8));
        }
        int status = con.getResponseCode();
        InputStream in = status >= 400 ? con.getErrorStream() : con.getInputStream();
        String text = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        con.disconnect();
        return new Reply(status, text, con.getHeaderField("Location"), null);
    }

    /** 9 персонажей — на одного больше, чем цветов в палитре. */
    private static String nine() {
        String[] colors = {"#5b9dff", "#4dd4e8", "#5ee6a8", "#ffd23f", "#ff9f43", "#ff7a6b", "#ff6fb1", "#d9b38c", "#5b9dff"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < colors.length; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"name\":\"П").append(i).append("\",\"color\":\"").append(colors[i]).append("\"}");
        }
        return sb.toString();
    }
}
