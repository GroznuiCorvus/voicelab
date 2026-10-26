package com.voicelab.controllers;

import com.voicelab.dao.UserDAO;
import com.voicelab.models.PendingRegistration;
import com.voicelab.models.User;
import com.voicelab.util.AccountGuard;
import com.voicelab.util.MailService;
import com.voicelab.util.PasswordUtil;
import com.voicelab.util.RateLimiter;
import com.voicelab.util.Validator;
import com.voicelab.demo.Showcase;

import java.io.IOException;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import javax.mail.MessagingException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Регистрация, вход и выход пользователей.
 *   GET/POST /login            — форма входа / вход по логину или email
 *   GET/POST /register         — форма регистрации / проверка данных и отправка кода на почту
 *   GET/POST /register/verify  — ввод кода из письма; верный код → пользователь создаётся в БД
 *   POST     /register/resend  — отправить код ещё раз (не чаще раза в минуту)
 *   GET/POST /logout           — выход
 * Вошедший пользователь хранится в HttpSession под ключом SESSION_USER.
 */
@WebServlet(urlPatterns = {"/login", "/register", "/logout", "/register/verify", "/register/resend"})
public class AuthController extends HttpServlet {

    private static final Logger LOG = Logger.getLogger(AuthController.class.getName());

    /** Ключ, под которым вошедший пользователь лежит в сессии. */
    public static final String SESSION_USER = "user";
    /** Ключ регистрации, ожидающей подтверждения email. */
    private static final String SESSION_PENDING = "pendingRegistration";
    /** Сессия без действий живёт 30 минут. */
    private static final int SESSION_TIMEOUT_SEC = 30 * 60;

    private static final String LOGIN_JSP = "/WEB-INF/views/login.jsp";
    private static final String REGISTER_JSP = "/WEB-INF/views/register.jsp";
    private static final String VERIFY_JSP = "/WEB-INF/views/verify_email.jsp";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserDAO userDAO = new UserDAO();

    /** Против подбора пароля (день 21): не больше 5 неудачных входов за 10 минут на один логин. */
    public static final RateLimiter LOGIN_FAILS = new RateLimiter(5, 10 * 60 * 1000L);

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        showcase(req);
        switch (req.getServletPath()) {
            case "/logout":
                logout(req, resp);
                break;
            case "/register":
                if (currentUser(req) != null) {
                    resp.sendRedirect(req.getContextPath() + "/home");
                    return;
                }
                req.getRequestDispatcher(REGISTER_JSP).forward(req, resp);
                break;
            case "/register/verify":
                if (pending(req) == null) {
                    resp.sendRedirect(req.getContextPath() + "/register");
                    return;
                }
                showVerifyPage(req, resp, null, null);
                break;
            case "/register/resend":
                // Повторная отправка меняет данные — только через POST (кнопка на странице)
                resp.sendRedirect(req.getContextPath() + "/register/verify");
                break;
            default:
                if (currentUser(req) != null) {
                    resp.sendRedirect(req.getContextPath() + "/home");
                    return;
                }
                if (req.getParameter("logout") != null) {
                    req.setAttribute("message", "Вы вышли из системы");
                }
                if (req.getParameter("blocked") != null) {
                    req.setAttribute("error", "Администратор заблокировал ваш аккаунт — вы вышли из всех сессий и лобби");
                }
                req.setAttribute("redirect", req.getParameter("redirect"));
                req.getRequestDispatcher(LOGIN_JSP).forward(req, resp);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        showcase(req);
        try {
            switch (req.getServletPath()) {
                case "/register":
                    register(req, resp);
                    break;
                case "/register/verify":
                    verify(req, resp);
                    break;
                case "/register/resend":
                    resend(req, resp);
                    break;
                case "/logout":
                    logout(req, resp);
                    break;
                default:
                    login(req, resp);
            }
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных при авторизации", e);
        }
    }

    // ======================== Вход ========================

    private void login(HttpServletRequest req, HttpServletResponse resp)
            throws SQLException, ServletException, IOException {
        String login = Validator.clean(req.getParameter("login"));
        String password = req.getParameter("password");
        String redirect = req.getParameter("redirect");

        // ===== Подбор пароля: после 5 неудачных попыток вход по этому логину закрыт до конца окна =====
        String key = login.toLowerCase(java.util.Locale.ROOT);
        if (LOGIN_FAILS.isLimited(key)) {
            long minutes = Math.max(1, (LOGIN_FAILS.retryAfterMs(key) + 59_999) / 60_000);
            resp.setStatus(429);
            req.setAttribute("error", "Слишком много неудачных попыток входа. Попробуйте через " + minutes + " мин.");
            req.setAttribute("login", login);
            req.setAttribute("redirect", redirect);
            req.getRequestDispatcher(LOGIN_JSP).forward(req, resp);
            return;
        }

        Optional<User> user = userDAO.authenticate(login, password);
        if (!user.isPresent()) {
            LOGIN_FAILS.record(key);
            // Не уточняем, что именно неверно — логин или пароль (чтобы нельзя было подбирать логины)
            req.setAttribute("error", "Неверный логин или пароль");
            req.setAttribute("login", login);
            req.setAttribute("redirect", redirect);
            req.getRequestDispatcher(LOGIN_JSP).forward(req, resp);
            return;
        }

        if (user.get().isBlocked()) {
            // Пароль верный, но администратор заблокировал аккаунт (день 20) — говорим срок и причину
            req.setAttribute("error", "Аккаунт заблокирован " + user.get().getBlockedText()
                    + (user.get().getBlockReason() == null ? "" : ". Причина: " + user.get().getBlockReason()));
            req.setAttribute("login", login);
            req.getRequestDispatcher(LOGIN_JSP).forward(req, resp);
            return;
        }

        AccountGuard.unblocked(user.get().getId());   // в базе блокировки нет — значит, и в памяти её быть не должно
        LOGIN_FAILS.reset(key);
        startSession(req, user.get());
        resp.sendRedirect(req.getContextPath() + safeRedirect(redirect));
    }

    // ======================== Регистрация ========================

    private void register(HttpServletRequest req, HttpServletResponse resp)
            throws SQLException, ServletException, IOException {
        String username = Validator.clean(req.getParameter("username"));
        String email = Validator.clean(req.getParameter("email")).toLowerCase();
        String password = req.getParameter("password");
        String confirm = req.getParameter("confirm");

        // Выбора роли при регистрации нет: каждый может загружать своё видео, создавать паки и лобби и озвучивать.
        // Параметр role из запроса игнорируется — ADMIN и GUEST назначает только администратор.
        // Описание «о себе» при регистрации тоже не спрашиваем — его можно написать позже в профиле.
        User.Role role = User.Role.MAIN_USER;

        Map<String, String> errors = Validator.validateRegistration(username, email, password, confirm);
        if (!errors.containsKey("username") && userDAO.existsByUsername(username)) {
            errors.put("username", Validator.USERNAME_TAKEN);
        }
        if (!errors.containsKey("email") && userDAO.existsByEmail(email)) {
            errors.put("email", Validator.EMAIL_TAKEN);
        }

        if (!errors.isEmpty()) {
            showRegisterForm(req, resp, errors, username, email);
            return;
        }

        // Данные верны — но пользователя ещё не создаём: сначала подтверждение email кодом из письма.
        // Пароль сразу хешируется (PBKDF2), открытый пароль в сессии не хранится.
        PendingRegistration pending = new PendingRegistration(username, email, PasswordUtil.hash(password),
                role, null);
        pending.newCode(generateCode());
        try {
            boolean delivered = MailService.sendVerificationCode(email, username, pending.getCodeForMail(),
                    PendingRegistration.CODE_VALID_MINUTES);
            req.getSession(true).setAttribute(SESSION_PENDING, pending);
            resp.sendRedirect(req.getContextPath() + "/register/verify" + (delivered ? "" : "?dev"));
        } catch (MessagingException e) {
            LOG.warning("[VoiceLab] Ошибка отправки письма на " + email + ": " + e);
            errors.put("email", "Не удалось отправить письмо с кодом на этот адрес. Проверьте email или попробуйте позже");
            showRegisterForm(req, resp, errors, username, email);
        }
    }

    /** Проверка кода из письма: верный код → пользователь создаётся в БД и входит в систему. */
    private void verify(HttpServletRequest req, HttpServletResponse resp)
            throws SQLException, ServletException, IOException {
        PendingRegistration pending = pending(req);
        if (pending == null) {
            resp.sendRedirect(req.getContextPath() + "/register");
            return;
        }
        String code = Validator.clean(req.getParameter("code")).replace(" ", "");
        if (pending.isExpired()) {
            showVerifyPage(req, resp, "Срок действия кода истёк — запросите новый код", null);
            return;
        }
        if (!pending.matches(code)) {
            pending.registerFailedAttempt();
            if (pending.getAttemptsLeft() == 0) {
                // Слишком много ошибок — регистрацию начинаем заново (защита от подбора кода)
                req.getSession().removeAttribute(SESSION_PENDING);
                req.setAttribute("errors", java.util.Collections.singletonMap("email",
                        "Код введён неверно " + PendingRegistration.MAX_ATTEMPTS + " раз. Заполните форму и получите новый код"));
                req.setAttribute("username", pending.getUsername());
                req.setAttribute("email", pending.getEmail());
                req.getRequestDispatcher(REGISTER_JSP).forward(req, resp);
                return;
            }
            showVerifyPage(req, resp, "Неверный код. Осталось попыток: " + pending.getAttemptsLeft(), null);
            return;
        }

        // Пока пользователь читал письмо, логин или email мог занять кто-то другой
        if (userDAO.existsByUsername(pending.getUsername()) || userDAO.existsByEmail(pending.getEmail())) {
            req.getSession().removeAttribute(SESSION_PENDING);
            req.setAttribute("errors", java.util.Collections.singletonMap("username",
                    "Логин или email уже заняты — выберите другие"));
            req.getRequestDispatcher(REGISTER_JSP).forward(req, resp);
            return;
        }

        User user = pending.toUser();
        userDAO.createHashed(user);
        startSession(req, user); // старая сессия (вместе с кодом) уничтожается
        resp.sendRedirect(req.getContextPath() + "/home?registered");
    }

    /** Повторная отправка кода — не чаще раза в минуту. */
    private void resend(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        PendingRegistration pending = pending(req);
        if (pending == null) {
            resp.sendRedirect(req.getContextPath() + "/register");
            return;
        }
        long wait = pending.getSecondsUntilResend();
        if (wait > 0) {
            showVerifyPage(req, resp, "Новый код можно запросить через " + wait + " с", null);
            return;
        }
        pending.newCode(generateCode());
        try {
            boolean delivered = MailService.sendVerificationCode(pending.getEmail(), pending.getUsername(),
                    pending.getCodeForMail(), PendingRegistration.CODE_VALID_MINUTES);
            if (!delivered) {
                req.setAttribute("dev", Boolean.TRUE);
            }
            showVerifyPage(req, resp, null, "Новый код отправлен на почту");
        } catch (MessagingException e) {
            LOG.warning("[VoiceLab] Ошибка повторной отправки письма на " + pending.getEmail() + ": " + e);
            showVerifyPage(req, resp, "Не удалось отправить письмо. Попробуйте позже", null);
        }
    }

    // ======================== Выход ========================

    private void logout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        resp.sendRedirect(req.getContextPath() + "/login?logout");
    }

    // ======================== Вспомогательные методы ========================

    /** Создаёт новую сессию для пользователя (старая уничтожается — защита от фиксации сессии). */
    private void startSession(HttpServletRequest req, User user) {
        HttpSession old = req.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        HttpSession session = req.getSession(true);
        user.setPasswordHash(null); // хэш пароля в сессии не нужен
        session.setAttribute(SESSION_USER, user);
        session.setMaxInactiveInterval(SESSION_TIMEOUT_SEC);
    }

    /** Сцена для фрагмента игры слева от форм входа и регистрации («Пингвины Мадагаскара», только как пример). */
    private static void showcase(HttpServletRequest req) {
        req.setAttribute("showcase", Showcase.scene());
    }

    /**
     * Пользователь из сессии или null, если никто не вошёл.
     * С 20-го дня — с учётом решений администратора (AccountGuard): заблокированного сразу выпускает из сессии.
     */
    public static User currentUser(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        User user = session == null ? null : (User) session.getAttribute(SESSION_USER);
        if (user != null && AccountGuard.check(user) == null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // сессию уже закрыли в другом запросе
            }
            return null;
        }
        return user;
    }

    private static PendingRegistration pending(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        return session == null ? null : (PendingRegistration) session.getAttribute(SESSION_PENDING);
    }

    private void showRegisterForm(HttpServletRequest req, HttpServletResponse resp, Map<String, String> errors,
                                  String username, String email)
            throws ServletException, IOException {
        req.setAttribute("errors", errors);
        req.setAttribute("username", username);
        req.setAttribute("email", email);
        req.getRequestDispatcher(REGISTER_JSP).forward(req, resp);
    }

    private void showVerifyPage(HttpServletRequest req, HttpServletResponse resp, String error, String message)
            throws ServletException, IOException {
        req.setAttribute("pending", pending(req));
        req.setAttribute("error", error);
        req.setAttribute("message", message);
        if (req.getParameter("dev") != null) {
            req.setAttribute("dev", Boolean.TRUE);
        }
        req.getRequestDispatcher(VERIFY_JSP).forward(req, resp);
    }

    /** Случайный 6-значный код (SecureRandom — его нельзя предсказать). */
    private static String generateCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    /**
     * Куда вернуть пользователя после входа. Разрешены только адреса внутри приложения,
     * иначе злоумышленник мог бы подставить ссылку на чужой сайт.
     */
    private static String safeRedirect(String redirect) {
        if (redirect != null && redirect.startsWith("/") && !redirect.startsWith("//") && !redirect.contains("\\")) {
            return redirect;
        }
        return "/home";
    }
}
