package com.voicelab.controllers;

import com.voicelab.dao.UserDAO;
import com.voicelab.models.User;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;
import java.util.Optional;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 3: http://localhost:8080/VoiceLab/test/users
 * Прогоняет все операции UserDAO на временном пользователе и показывает результат.
 */
@WebServlet("/test/users")
public class UserTestServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        out.println("<!DOCTYPE html><html><head><meta charset='UTF-8'><title>VoiceLab — тест UserDAO</title>"
                + "<style>body{font-family:Arial;background:#1e1e1e;color:#eee;padding:20px}"
                + "table{border-collapse:collapse}td,th{border:1px solid #555;padding:6px 10px}"
                + ".ok{color:#7c4}.fail{color:#e55}</style></head><body>");
        out.println("<h2>День 3 — проверка User.java и UserDAO.java</h2><ol>");

        String name = "test_" + System.currentTimeMillis();
        try {
            int before = userDAO.count();
            step(out, "Подключение к БД, пользователей в таблице: " + before, true);

            User u = new User(name, name + "@voicelab.by", User.Role.MAIN_USER, "тенор");
            int id = userDAO.create(u, "secret123");
            step(out, "CREATE: создан пользователь " + name + " с id=" + id, id > 0);

            Optional<User> found = userDAO.findById(id);
            step(out, "READ findById: " + found.map(User::toString).orElse("не найден"), found.isPresent());

            boolean hashed = found.isPresent() && !found.get().getPasswordHash().contains("secret123");
            step(out, "Пароль в БД хранится в виде хэша, а не открытым текстом", hashed);

            step(out, "AUTH: вход с верным паролем (по логину)",
                    userDAO.authenticate(name, "secret123").isPresent());
            step(out, "AUTH: вход с верным паролем (по email)",
                    userDAO.authenticate(name + "@voicelab.by", "secret123").isPresent());
            step(out, "AUTH: вход с неверным паролем отклонён",
                    !userDAO.authenticate(name, "wrong").isPresent());

            u.setVoiceTags("баритон, аниме");
            u.setRoleType(User.Role.GUEST);
            boolean updated = userDAO.update(u);
            User after = userDAO.findById(id).orElse(null);
            step(out, "UPDATE: теги и роль изменены → " + (after != null ? after.getVoiceTags() + ", " + after.getRoleType() : "-"),
                    updated && after != null && after.isGuest());

            step(out, "Поиск по голосовому тегу «баритон»: найдено " + userDAO.searchByVoiceTag("баритон").size(),
                    userDAO.searchByVoiceTag("баритон").stream().anyMatch(x -> x.getId() == id));

            step(out, "Проверка уникальности логина (existsByUsername)", userDAO.existsByUsername(name));

            boolean deleted = userDAO.delete(id);
            step(out, "DELETE: временный пользователь удалён", deleted && !userDAO.findById(id).isPresent());

            out.println("</ol><h3>Пользователи в базе voicelab_db</h3><table><tr>"
                    + "<th>ID</th><th>Логин</th><th>Email</th><th>Роль</th><th>Голосовые теги</th><th>Создан</th></tr>");
            List<User> all = userDAO.findAll();
            for (User x : all) {
                out.println("<tr><td>" + x.getId() + "</td><td>" + esc(x.getUsername()) + "</td><td>"
                        + esc(x.getEmail()) + "</td><td>" + x.getRoleType() + "</td><td>"
                        + esc(x.getVoiceTags()) + "</td><td>" + x.getCreatedAt() + "</td></tr>");
            }
            out.println("</table>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + esc(e.toString()) + "</p>"
                    + "<p>Проверь: запущена ли служба MySQL (MySQL84) "
                    + "и выполнен ли весь database/setup.sql (включая создание пользователя voicelab).</p>");
        }
        out.println("</body></html>");
    }

    private void step(PrintWriter out, String text, boolean ok) {
        out.println("<li class='" + (ok ? "ok" : "fail") + "'>" + (ok ? "✔ " : "✘ ") + esc(text) + "</li>");
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
