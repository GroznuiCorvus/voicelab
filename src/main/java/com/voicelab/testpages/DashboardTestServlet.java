package com.voicelab.testpages;

import static com.voicelab.testpages.TestHttp.step;

import com.voicelab.testpages.TestHttp.Reply;
import com.voicelab.dao.PackDAO;
import com.voicelab.models.Pack;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 9: http://localhost:8080/VoiceLab/test/dashboard
 * Каталог паков (/api/packs): поиск, фильтры, сортировка, вкладки, подписка; главная /home и страница пака /packs/{id}.
 * С 10-го дня каталог в базе: ожидаемые значения берутся из PackDAO, а не из демонстрационного класса.
 */
@WebServlet("/test/dashboard")
public class DashboardTestServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест главной", "День 9 — проверка главной страницы и каталога паков");

        String base = TestHttp.base(req);
        String ctx = req.getContextPath();
        PackDAO packDAO = new PackDAO();
        Reply r;

        try {
            List<Pack> all = packDAO.search(PackDAO.Tab.ALL, null, null, PackDAO.Sort.POPULAR, 0);
            int catalog = all.size();
            // ---------- API каталога ----------
            out.println("<h3>Каталог паков (/api/packs)</h3><ol>");
            r = TestHttp.get(base + "/api/packs", null);
            step(out, "Без входа каталог недоступен → " + r.location,
                    r.status == 302 && r.location != null && r.location.startsWith(ctx + "/login"));

            String vm = TestHttp.login(base, "VoiceMaster", "user123");
            r = api(base, vm, "");
            step(out, "Каталог открывается: паков " + total(r) + " из " + catalog + ", ответ в JSON",
                    r.status == 200 && total(r) == catalog && r.body.contains("\"counts\":{\"all\":" + catalog));

            step(out, "Сначала популярные: первый пак — «Ты разбил мне сердце» (3 лайка)",
                    firstTitle(api(base, vm, "sort=popular")).equals("Ты разбил мне сердце"));

            r = api(base, vm, "sort=new");
            String newest = packDAO.search(PackDAO.Tab.ALL, null, null, PackDAO.Sort.NEW, 0).get(0).getTitle();
            step(out, "Сначала новые: первый пак — «" + firstTitle(r) + "»", firstTitle(r).equals(newest));

            // ожидания — из самой базы: на демо-наборе к защите (паки 9–11) «sintel» находит больше одного пака
            List<Pack> sintel = packDAO.search(PackDAO.Tab.ALL, "sintel", null, null, 0);
            r = api(base, vm, "q=" + enc("sintel"));
            step(out, "Поиск по фильму «sintel» без учёта регистра → " + total(r) + " (в базе " + sintel.size() + "), среди них «Поиски дракона»",
                    total(r) == sintel.size() && r.body.contains("\"title\":\"Поиски дракона\""));

            r = api(base, vm, "q=" + enc("Грибы"));
            step(out, "Поиск по-русски «Грибы» → «" + firstTitle(r) + "»", total(r) == 1 && firstTitle(r).equals("Грибы в лесу"));

            r = api(base, vm, "q=" + enc("sintel"));
            step(out, "Счётчики вкладок учитывают поиск: «Все паки» = " + count(r, "all"), count(r, "all") == sintel.size());

            long two = all.stream().filter(p -> p.getCharacterCount() == 2).count();
            long many = all.stream().filter(p -> p.getCharacterCount() >= 3).count();
            step(out, "Фильтр персонажей: ровно 2 → " + total(api(base, vm, "characters=2")) + ", 3 и больше → "
                            + total(api(base, vm, "characters=3")),
                    total(api(base, vm, "characters=2")) == two && total(api(base, vm, "characters=3")) == many);

            r = api(base, vm, "characters=7&sort=xyz&tab=hack");
            step(out, "Неверные параметры заменяются значениями по умолчанию (весь каталог)", total(r) == catalog);

            long mine = all.stream().filter(p -> p.getAuthor().equals("VoiceMaster")).count();
            r = api(base, vm, "tab=mine");
            step(out, "Вкладка «Мои паки» у VoiceMaster: " + total(r) + " (только его паки)",
                    total(r) == mine && !r.body.contains("\"author\":\"Admin_Yuhnik\""));

            step(out, "Склонение по числу: " + com.voicelab.util.Ru.plural(1, "реплика", "реплики", "реплик") + ", " + com.voicelab.util.Ru.plural(4, "реплика", "реплики", "реплик") + ", " + com.voicelab.util.Ru.plural(11, "реплика", "реплики", "реплик") + ", " + com.voicelab.util.Ru.plural(22, "реплика", "реплики", "реплик"),
                    com.voicelab.util.Ru.plural(1, "реплика", "реплики", "реплик").equals("1 реплика") && com.voicelab.util.Ru.plural(4, "реплика", "реплики", "реплик").equals("4 реплики")
                            && com.voicelab.util.Ru.plural(11, "реплика", "реплики", "реплик").equals("11 реплик") && com.voicelab.util.Ru.plural(22, "реплика", "реплики", "реплик").equals("22 реплики"));

            r = api(base, vm, "tab=dubs");
            step(out, "Вкладка «Мои озвучки» пуста, пока не было игр", total(r) == 0);

            // ---------- Подписка ----------
            out.println("</ol><h3>Подписка на пак</h3><ol>");
            r = TestHttp.post(base + "/api/packs/5/subscribe", vm);
            Reply subs = api(base, vm, "tab=subs");
            step(out, "Подписка на пак 5 → в «Подписках» " + total(subs) + " пак",
                    r.body.contains("\"subscribed\":true") && total(subs) == 1 && firstTitle(subs).equals("Поиски дракона"));

            r = TestHttp.post(base + "/api/packs/5/subscribe", vm);
            step(out, "Повторное нажатие отменяет подписку → «Подписки» пусты",
                    r.body.contains("\"subscribed\":false") && total(api(base, vm, "tab=subs")) == 0);

            r = TestHttp.post(base + "/api/packs/999/subscribe", vm);
            step(out, "Подписка на несуществующий пак → код " + r.status, r.status == 404);

            // ---------- Страницы ----------
            out.println("</ol><h3>Главная и страница пака</h3><ol>");
            r = TestHttp.get(base + "/home", vm);
            step(out, "Главная без JavaScript показывает " + cards(r) + " карточек паков, вход по коду и «Создать лобби»",
                    r.status == 200 && cards(r) == catalog && r.body.contains("data-join") && r.body.contains("Создать лобби"));

            r = TestHttp.get(base + "/home?q=" + enc("sintel"), vm);
            step(out, "Фильтр работает и без JavaScript: /home?q=sintel → карточек " + cards(r), cards(r) == sintel.size());

            r = TestHttp.get(base + "/packs/6", vm);
            step(out, "Страница пака 6: название, 6 реплик, плеер YouTube без cookie",
                    r.status == 200 && r.body.contains("Ты разбил мне сердце") && count(r.body, "<td class=\"n num\">") == 6
                            && r.body.contains("youtube-nocookie.com/embed/R6MlUcmOul8"));

            Reply missing = TestHttp.get(base + "/packs/999", vm);
            Reply bad = TestHttp.get(base + "/packs/abc", vm);
            step(out, "Несуществующий пак → " + missing.status + " «Пак не найден», /packs/abc → " + bad.status,
                    missing.status == 404 && missing.body.contains("Пак не найден") && bad.status == 404);

            String guest = TestHttp.login(base, "Viewer_01", "guest123");
            r = TestHttp.get(base + "/home", guest);
            step(out, "Гость тоже видит каталог (код " + r.status + ")", r.status == 200 && cards(r) == catalog);

            r = TestHttp.get(base + "/js/dashboard.js", null);
            step(out, "Скрипт dashboard.js отдаётся в UTF-8 (русский текст не искажён)",
                    r.status == 200 && r.body.contains("Новый") && r.body.contains("Мои озвучки") == false && r.body.contains("Подписаться"));
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>");
        }
        out.println("</body></html>");
    }

    // ======================== Вспомогательные методы ========================

    private static Reply api(String base, String session, String query) throws IOException {
        return TestHttp.get(base + "/api/packs" + (query.isEmpty() ? "" : "?" + query), session);
    }

    private static String enc(String s) throws IOException {
        return URLEncoder.encode(s, StandardCharsets.UTF_8.name());
    }

    private static int total(Reply r) {
        Matcher m = Pattern.compile("\"total\":(\\d+)").matcher(r.body);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static int count(Reply r, String tab) {
        Matcher m = Pattern.compile("\"" + tab + "\":(\\d+)").matcher(r.body);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static String firstTitle(Reply r) {
        Matcher m = Pattern.compile("\"title\":\"([^\"]*)\"").matcher(r.body);
        return m.find() ? m.group(1) : "";
    }

    private static final java.util.regex.Pattern CATALOG_CARD = java.util.regex.Pattern.compile("class=\"pack-card\" href=\"[^\"]*/packs/\\d+\"");

    private static int cards(Reply r) {
        // только карточки каталога (/packs/N): в «Лучших озвучках недели» те же карточки ведут на /replay/N
        return (int) CATALOG_CARD.matcher(r.body).results().count();
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) n++;
        return n;
    }
}
