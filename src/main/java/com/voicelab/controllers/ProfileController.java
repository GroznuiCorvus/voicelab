package com.voicelab.controllers;

import com.voicelab.dao.StatsDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.User;
import com.voicelab.util.PasswordUtil;
import com.voicelab.util.ProfileOptions;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Профиль игрока (день 8).
 *   GET  /profile                     — страница профиля
 *   POST /profile (action=profile)    — аватар, цвет игрока, описание «о себе»
 *   POST /profile (action=password)   — смена пароля с вводом текущего
 * Доступ: только после входа (AuthFilter).
 */
@WebServlet("/profile")
public class ProfileController extends HttpServlet {

    private static final String PROFILE_JSP = "/WEB-INF/views/profile.jsp";
    private static final int BIO_MAX = 300;

    private final UserDAO userDAO = new UserDAO();
    private final StatsDAO statsDAO = new StatsDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        if (req.getParameter("saved") != null) {
            req.setAttribute("message", "Профиль сохранён");
        } else if (req.getParameter("passwordChanged") != null) {
            req.setAttribute("message", "Пароль изменён");
        }
        showPage(req, resp, user.getAvatar(), user.getPlayerColor(), user.getBio());
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        try {
            if ("password".equals(req.getParameter("action"))) {
                changePassword(req, resp, user);
            } else {
                saveProfile(req, resp, user);
            }
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    // ======================== Внешний вид ========================

    private void saveProfile(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, ServletException, IOException {
        String avatar = Validator.clean(req.getParameter("avatar"));
        String color = Validator.clean(req.getParameter("playerColor")).toLowerCase();
        String bio = Validator.clean(req.getParameter("bio"));

        // Принимаются только значения из списков — их потом можно безопасно выводить в style="..."
        Map<String, String> errors = new LinkedHashMap<>();
        if (!ProfileOptions.isAvatar(avatar)) {
            errors.put("avatar", "Выберите аватар из списка");
        }
        if (!ProfileOptions.isColor(color)) {
            errors.put("playerColor", "Выберите цвет из списка");
        }
        if (bio.length() > BIO_MAX) {
            errors.put("bio", "Описание — не больше " + BIO_MAX + " символов");
        }
        if (!errors.isEmpty()) {
            req.setAttribute("errors", errors);
            showPage(req, resp, avatar, color, bio);
            return;
        }

        String text = bio.isEmpty() ? null : bio;
        userDAO.updateProfile(user.getId(), avatar, color, text);

        // Пользователь в сессии — копия из БД: обновляем её, чтобы шапка сразу показала новый аватар
        user.setAvatar(avatar);
        user.setPlayerColor(color);
        user.setBio(text);
        req.getSession().setAttribute(AuthController.SESSION_USER, user);
        resp.sendRedirect(req.getContextPath() + "/profile?saved");
    }

    // ======================== Смена пароля ========================

    private void changePassword(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, ServletException, IOException {
        String current = req.getParameter("currentPassword");
        String fresh = req.getParameter("newPassword");
        String confirm = req.getParameter("confirmPassword");

        Map<String, String> errors = new LinkedHashMap<>();
        // В сессии хэша пароля нет (startSession его убирает) — берём из БД
        Optional<User> stored = userDAO.findById(user.getId());
        if (!stored.isPresent() || !PasswordUtil.verify(current, stored.get().getPasswordHash())) {
            errors.put("currentPassword", "Текущий пароль указан неверно");
        }
        if (!Validator.isValidPassword(fresh)) {
            errors.put("newPassword", Validator.PASSWORD_RULE);
        } else if (!fresh.equals(confirm)) {
            errors.put("confirmPassword", "Пароли не совпадают");
        } else if (fresh.equals(current)) {
            errors.put("newPassword", "Новый пароль совпадает с текущим");
        }

        if (!errors.isEmpty()) {
            req.setAttribute("passwordErrors", errors);
            showPage(req, resp, user.getAvatar(), user.getPlayerColor(), user.getBio());
            return;
        }
        userDAO.updatePassword(user.getId(), fresh);
        resp.sendRedirect(req.getContextPath() + "/profile?passwordChanged");
    }

    // ======================== Вспомогательные методы ========================

    private void showPage(HttpServletRequest req, HttpServletResponse resp,
                          String avatar, String color, String bio) throws ServletException, IOException {
        req.setAttribute("avatars", ProfileOptions.AVATARS);
        req.setAttribute("colors", ProfileOptions.COLORS);
        // Неверный аватар или цвет из формы в страницу не попадает — показываются значения по умолчанию
        req.setAttribute("avatar", ProfileOptions.safeAvatar(avatar));
        req.setAttribute("playerColor", ProfileOptions.safeColor(color));
        req.setAttribute("bio", bio == null ? "" : bio);
        // Статистика и значки (после плана): считаются по раундам, голосам, дублям и лайкам при каждом показе
        try {
            req.setAttribute("stats", statsDAO.stats(AuthController.currentUser(req).getId()));
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных при подсчёте статистики", e);
        }
        req.getRequestDispatcher(PROFILE_JSP).forward(req, resp);
    }
}
