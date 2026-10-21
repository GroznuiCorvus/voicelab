package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.User;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Optional;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 8: http://localhost:8080/VoiceLab/test/profile
 * Проверяет /api/check (занятость логина и email), профиль игрока (аватар, цвет, описание),
 * смену пароля и наличие скриптов и светлой темы.
 */
@WebServlet("/test/profile")
public class ProfileTestServlet extends HttpServlet {

    private static final String PASSWORD = "secret123";
    private static final String NEW_PASSWORD = "newSecret456";

    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест профиля", "День 8 — проверка профиля игрока и проверки форм");

        String base = TestHttp.base(req);
        String ctx = req.getContextPath();
        String name = "test_" + System.currentTimeMillis();
        Reply r;

        try {
            // ---------- /api/check ----------
            out.println("<h3>Проверка логина и email при вводе (/api/check)</h3><ol>");
            r = check(base, "username", "VoiceMaster");
            step(out, "Логин VoiceMaster → занят: " + r.body,
                    r.status == 200 && r.body.contains("\"available\":false") && r.body.contains("Такой логин уже занят"));

            r = check(base, "username", name);
            step(out, "Свободный логин → \"available\":true",
                    r.status == 200 && r.body.contains("\"valid\":true") && r.body.contains("\"available\":true"));

            r = check(base, "username", "ab");
            step(out, "Короткий логин «ab» → \"valid\":false и правило логина",
                    r.body.contains("\"valid\":false") && r.body.contains("от 3 до 50 символов"));

            r = check(base, "email", "ACTOR1@mail.com");
            step(out, "Email ACTOR1@mail.com (другой регистр) → занят",
                    r.body.contains("\"available\":false") && r.body.contains("уже зарегистрирован"));

            r = check(base, "password", "x");
            step(out, "Неизвестное поле → код " + r.status, r.status == 400);

            // ---------- Профиль ----------
            out.println("</ol><h3>Профиль игрока</h3><ol>");
            r = TestHttp.get(base + "/profile", null);
            step(out, "Без входа /profile недоступен → " + r.location,
                    r.status == 302 && (ctx + "/login?redirect=%2Fprofile").equals(r.location));

            User u = new User(name, name + "@voicelab.by", User.Role.MAIN_USER, null);
            userDAO.create(u, PASSWORD);
            Optional<User> fresh = userDAO.findById(u.getId());
            step(out, "Новый пользователь получает аватар и цвет по умолчанию: "
                            + fresh.map(x -> x.getAvatar() + ", " + x.getPlayerColor()).orElse("-"),
                    fresh.isPresent() && "mic".equals(fresh.get().getAvatar()) && "#5b9dff".equals(fresh.get().getPlayerColor()));

            String session = TestHttp.login(base, name, PASSWORD);
            r = TestHttp.get(base + "/profile", session);
            step(out, "GET /profile — страница открывается (код " + r.status + ")",
                    r.status == 200 && r.body.contains("Профиль игрока") && r.body.contains(name));

            r = TestHttp.post(base + "/profile", session, "action", "profile",
                    "avatar", "headphones", "playerColor", "#5EE6A8", "bio", "Озвучиваю злодеев, низкий голос");
            Optional<User> saved = userDAO.findById(u.getId());
            step(out, "Сохранение: аватар headphones, цвет #5ee6a8, описание «Озвучиваю злодеев…» → "
                            + saved.map(x -> x.getAvatar() + ", " + x.getPlayerColor() + ", " + x.getBio()).orElse("-"),
                    r.status == 302 && (ctx + "/profile?saved").equals(r.location) && saved.isPresent()
                            && "headphones".equals(saved.get().getAvatar()) && "#5ee6a8".equals(saved.get().getPlayerColor())
                            && "Озвучиваю злодеев, низкий голос".equals(saved.get().getBio()));

            r = TestHttp.get(base + "/home", session);
            step(out, "Шапка сразу показывает новый аватар и цвет игрока",
                    r.status == 200 && r.body.contains("#av-headphones") && r.body.contains("--player:#5ee6a8"));

            r = TestHttp.post(base + "/profile", session, "action", "profile",
                    "avatar", "hacker", "playerColor", "red;background:url(x)", "bio", "");
            Optional<User> unchanged = userDAO.findById(u.getId());
            step(out, "Чужой аватар и цвет не из списка → ошибки на форме, данные в БД не изменились",
                    r.status == 200 && r.body.contains("Выберите аватар из списка") && r.body.contains("Выберите цвет из списка")
                            && !r.body.contains("url(x)")
                            && unchanged.map(x -> "headphones".equals(x.getAvatar())).orElse(false));

            // ---------- Смена пароля ----------
            out.println("</ol><h3>Смена пароля</h3><ol>");
            r = TestHttp.post(base + "/profile", session, "action", "password",
                    "currentPassword", "wrong123", "newPassword", NEW_PASSWORD, "confirmPassword", NEW_PASSWORD);
            step(out, "Неверный текущий пароль → «Текущий пароль указан неверно», пароль не изменён",
                    r.status == 200 && r.body.contains("Текущий пароль указан неверно")
                            && userDAO.authenticate(name, PASSWORD).isPresent());

            r = TestHttp.post(base + "/profile", session, "action", "password",
                    "currentPassword", PASSWORD, "newPassword", "abc", "confirmPassword", "abc");
            step(out, "Слабый новый пароль «abc» → правило пароля",
                    r.status == 200 && r.body.contains("Пароль: не меньше"));

            r = TestHttp.post(base + "/profile", session, "action", "password",
                    "currentPassword", PASSWORD, "newPassword", NEW_PASSWORD, "confirmPassword", NEW_PASSWORD + "x");
            step(out, "Повтор не совпадает → «Пароли не совпадают»",
                    r.status == 200 && r.body.contains("Пароли не совпадают"));

            r = TestHttp.post(base + "/profile", session, "action", "password",
                    "currentPassword", PASSWORD, "newPassword", NEW_PASSWORD, "confirmPassword", NEW_PASSWORD);
            step(out, "Верные данные → пароль изменён (" + r.location + ")",
                    r.status == 302 && (ctx + "/profile?passwordChanged").equals(r.location));

            step(out, "Вход с новым паролем работает, со старым — нет",
                    userDAO.authenticate(name, NEW_PASSWORD).isPresent() && !userDAO.authenticate(name, PASSWORD).isPresent());

            // ---------- Скрипты и тема ----------
            out.println("</ol><h3>Скрипты и светлая тема</h3><ol>");
            boolean scripts = true;
            for (String js : new String[]{"validation", "theme", "mic-check", "profile"}) {
                scripts &= TestHttp.get(base + "/js/" + js + ".js", null).status == 200;
            }
            step(out, "Скрипты validation.js, theme.js, mic-check.js, profile.js доступны", scripts);

            r = TestHttp.get(base + "/css/style.css", null);
            step(out, "В style.css есть светлая тема ([data-theme=\"light\"])",
                    r.status == 200 && r.body.contains(":root[data-theme=\"light\"]"));

            r = TestHttp.get(base + "/register", null);
            step(out, "Форма регистрации размечена для проверки при вводе (data-rule, data-check, data-strength)",
                    r.status == 200 && r.body.contains("data-check=\"username\"") && r.body.contains("data-strength")
                            && r.body.contains("/js/validation.js"));
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>"
                    + "<p>Проверь: запущена ли служба MySQL и выполнен ли database/setup.sql "
                    + "(или database/migrations/day08_profile.sql для старой базы).</p>");
        } finally {
            cleanup(name);
        }
        out.println("</body></html>");
    }

    private static Reply check(String base, String field, String value) throws IOException {
        return TestHttp.get(base + "/api/check?field=" + field + "&value="
                + URLEncoder.encode(value, StandardCharsets.UTF_8.name()), null);
    }

    /** Удаляет временного пользователя. */
    private void cleanup(String username) {
        try {
            Optional<User> u = userDAO.findByUsername(username);
            if (u.isPresent()) {
                userDAO.delete(u.get().getId());
            }
        } catch (SQLException ignored) {
            // пользователь останется в БД, его можно удалить вручную
        }
    }
}
