package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.get;
import static com.voicelab.controllers.TestHttp.post;
import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.User;
import com.voicelab.util.MailService;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;
import java.util.Optional;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 5: http://localhost:8080/VoiceLab/test/auth
 * Сама отправляет HTTP-запросы к /login, /register, /logout и /home, как браузер,
 * и проверяет ответы: коды, перенаправления, сообщения и данные в БД.
 * Письма на адреса *.test не отправляются — код берётся из журнала MailService.
 */
@WebServlet("/test/auth")
public class AuthTestServlet extends HttpServlet {

    private static final String PASSWORD = "secret123";

    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест AuthController",
                "День 5 — проверка AuthController.java (регистрация, вход, сессия)");

        String base = TestHttp.base(req);
        String ctx = req.getContextPath();
        String name = "test_" + System.currentTimeMillis();
        String name2 = name + "b";
        String email = name + "@VoiceLab.test"; // заглавные буквы — проверка приведения к нижнему регистру

        try {
            // ---------- Валидация ----------
            out.println("<h3>Валидация данных (Validator)</h3><ol>");
            step(out, "Логин «VoiceMaster» и «Актёр_01» — верные, «ab» и «a b c» — нет",
                    Validator.isValidUsername("VoiceMaster") && Validator.isValidUsername("Актёр_01")
                            && !Validator.isValidUsername("ab") && !Validator.isValidUsername("a b c"));
            step(out, "Email «actor1@mail.com» — верный, «actor1@» и «actor1.mail.com» — нет",
                    Validator.isValidEmail("actor1@mail.com")
                            && !Validator.isValidEmail("actor1@") && !Validator.isValidEmail("actor1.mail.com"));
            step(out, "Пароль «user123» — верный, «12345678» (нет букв) и «abc1» (короткий) — нет",
                    Validator.isValidPassword("user123")
                            && !Validator.isValidPassword("12345678") && !Validator.isValidPassword("abc1"));

            // ---------- Вход и сессия ----------
            out.println("</ol><h3>Вход и сессия</h3><ol>");
            Reply r = get(base + "/home", null);
            step(out, "Без входа /home недоступна → перенаправление на " + r.location,
                    r.status == 302 && (ctx + "/login?redirect=%2Fhome").equals(r.location));

            r = get(base + "/login", null);
            step(out, "GET /login — открывается форма входа (код " + r.status + ")",
                    r.status == 200 && r.body.contains("Вход в VoiceLab"));

            r = post(base + "/login", null, "login", "VoiceMaster", "password", "wrong_pass1");
            Reply home = get(base + "/home", r.cookie);
            step(out, "Неверный пароль → сообщение «Неверный логин или пароль», сессия не создана",
                    r.status == 200 && r.body.contains("Неверный логин или пароль") && home.status == 302);

            r = post(base + "/login", null, "login", "VoiceMaster", "password", "user123");
            String session = r.cookie;
            step(out, "Верный логин VoiceMaster / user123 → перенаправление на " + r.location + ", выдана cookie сессии",
                    r.status == 302 && (ctx + "/home").equals(r.location) && session != null);

            r = get(base + "/home", session);
            step(out, "С cookie сессии /home открывается и показывает «VoiceMaster»",
                    r.status == 200 && r.body.contains("VoiceMaster"));

            r = get(base + "/admin", session);
            step(out, "Основной пользователь в раздел /admin не допускается → код " + r.status, r.status == 403);

            r = get(base + "/logout", session);
            step(out, "GET /logout → перенаправление на " + r.location,
                    r.status == 302 && (ctx + "/login?logout").equals(r.location));

            r = get(base + "/home", session);
            step(out, "После выхода старая сессия недействительна → снова на /login",
                    r.status == 302 && r.location != null && r.location.startsWith(ctx + "/login"));

            r = post(base + "/login", null, "login", "admin@voicelab.by", "password", "admin123");
            Reply admin = get(base + "/admin", r.cookie);
            step(out, "Вход администратора по email; фильтр пропускает его в /admin (код " + admin.status
                            + " — самой страницы ещё нет, она будет на 18-й день)",
                    r.status == 302 && admin.status == 404);

            r = post(base + "/login", null, "login", "VoiceMaster", "password", "user123", "redirect", "//evil.com");
            step(out, "Защита от перенаправления на чужой сайт: redirect=//evil.com → " + r.location,
                    r.status == 302 && (ctx + "/home").equals(r.location));

            // ---------- Регистрация ----------
            out.println("</ol><h3>Регистрация</h3><ol>");
            r = post(base + "/register", null, "username", name, "email", email,
                    "password", "abc1", "confirm", "abc1");
            step(out, "Короткий пароль → ошибка на форме, пользователь не создан",
                    r.status == 200 && r.body.contains("Пароль: не меньше") && !userDAO.existsByUsername(name));

            r = post(base + "/register", null, "username", name, "email", email,
                    "password", PASSWORD, "confirm", PASSWORD + "x");
            step(out, "Пароли не совпадают → «Пароли не совпадают»",
                    r.status == 200 && r.body.contains("Пароли не совпадают") && !userDAO.existsByUsername(name));

            // ---------- Подтверждение email ----------
            out.println("</ol><h3>Подтверждение email кодом из письма</h3><ol>");
            r = get(base + "/register/verify", null);
            step(out, "Без заполненной формы страница ввода кода недоступна → " + r.location,
                    r.status == 302 && (ctx + "/register").equals(r.location));

            r = post(base + "/register", null, "username", name, "email", email,
                    "password", PASSWORD, "confirm", PASSWORD, "role", "ADMIN", "voiceTags", "тенор, дубляж");
            String reg = r.cookie;
            step(out, "Верные данные → перенаправление на " + r.location + ", пользователь ещё НЕ создан",
                    r.status == 302 && r.location != null && r.location.startsWith(ctx + "/register/verify")
                            && reg != null && !userDAO.existsByUsername(name));

            String code = MailService.devCode(email);
            step(out, "На почту отправлен 6-значный код (адрес .test — код взят из журнала MailService)",
                    code != null && code.matches("\\d{6}"));

            r = get(base + "/register/verify", reg);
            String masked = name.substring(0, 2) + "***@voicelab.test";
            step(out, "Страница ввода кода показывает адрес не целиком («" + masked + "»), сам код на странице не виден",
                    r.status == 200 && r.body.contains(masked) && code != null && !r.body.contains(code));

            r = post(base + "/register/verify", reg, "code", wrongCode(code));
            step(out, "Неверный код → «Неверный код. Осталось попыток: 4», пользователь не создан",
                    r.body.contains("Неверный код. Осталось попыток: 4") && !userDAO.existsByUsername(name));

            r = post(base + "/register/resend", reg);
            step(out, "Повторная отправка сразу после первой → «Новый код можно запросить через … с»",
                    r.body.contains("Новый код можно запросить через"));

            r = post(base + "/register/verify", reg, "code", code == null ? "" : code);
            step(out, "Верный код → пользователь " + name + " создан, сразу выполнен вход (" + r.location + ")",
                    r.status == 302 && (ctx + "/home?registered").equals(r.location) && userDAO.existsByUsername(name));

            String email2 = name2 + "@voicelab.test";
            r = post(base + "/register", null, "username", name2, "email", email2,
                    "password", PASSWORD, "confirm", PASSWORD);
            String reg2 = r.cookie;
            String code2 = MailService.devCode(email2);
            for (int i = 0; i < 5; i++) {
                post(base + "/register/verify", reg2, "code", wrongCode(code2));
            }
            r = post(base + "/register/verify", reg2, "code", code2 == null ? "" : code2);
            step(out, "5 неверных кодов подряд → регистрация сброшена, даже верный код больше не принимается",
                    reg2 != null && r.status == 302 && (ctx + "/register").equals(r.location)
                            && !userDAO.existsByUsername(name2));

            // ---------- Данные нового пользователя ----------
            out.println("</ol><h3>Данные нового пользователя</h3><ol>");
            Optional<User> created = userDAO.findByUsername(name);
            User u = created.orElse(null);
            // С 10-го дня выбора роли нет: все регистрируются игроками с правом создавать комнаты и паки
            step(out, "Попытка зарегистрироваться с ролью ADMIN → сохранена обычная роль игрока " + (u != null ? u.getRoleType() : "-"),
                    u != null && u.getRoleType() == User.Role.MAIN_USER);
            // Голосовых тегов в форме регистрации нет — присланный параметр не сохраняется, теги задаются в профиле
            step(out, "Голосовые теги при регистрации не сохраняются (заполняются в профиле): " + (u != null ? u.getVoiceTags() : "-"),
                    u != null && u.getVoiceTags() == null);
            step(out, "Email приведён к нижнему регистру: " + (u != null ? u.getEmail() : "-"),
                    u != null && (name + "@voicelab.test").equals(u.getEmail()));
            step(out, "Пароль хранится в виде хэша PBKDF2",
                    u != null && u.getPasswordHash().startsWith("pbkdf2$") && !u.getPasswordHash().contains(PASSWORD));

            r = post(base + "/register", null, "username", name, "email", "other_" + name + "@voicelab.test",
                    "password", PASSWORD, "confirm", PASSWORD);
            step(out, "Повторная регистрация с тем же логином → «Такой логин уже занят»",
                    r.status == 200 && r.body.contains("Такой логин уже занят"));

            r = post(base + "/login", null, "login", name, "password", PASSWORD);
            step(out, "Новый пользователь может войти со своим паролем",
                    r.status == 302 && (ctx + "/home").equals(r.location));

            step(out, "Временный пользователь удалён из БД", u != null && userDAO.delete(u.getId()));
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>"
                    + "<p>Проверь: запущена ли служба MySQL и выполнен ли database/setup.sql.</p>");
        } finally {
            cleanup(name);
            cleanup(name2);
        }
        out.println("</body></html>");
    }

    /** Любой 6-значный код, кроме верного. */
    private static String wrongCode(String code) {
        return "000000".equals(code) ? "111111" : "000000";
    }

    /** Удаляет временного пользователя, если проверка прервалась на середине. */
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
