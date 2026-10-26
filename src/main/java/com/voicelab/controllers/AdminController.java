package com.voicelab.controllers;

import com.voicelab.dao.AdminLogDAO;
import com.voicelab.dao.PackDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.lobby.LobbyManager;
import com.voicelab.lobby.LobbyState;
import com.voicelab.models.Notification;
import com.voicelab.models.Pack;
import com.voicelab.models.User;
import com.voicelab.service.NotificationService;
import com.voicelab.util.AccountGuard;
import com.voicelab.util.LobbyCodeUtil;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Панель администратора (день 20): GET /admin?tab=users|packs|lobbies|log. Раздел /admin закрыт для всех,
 * кроме роли ADMIN, фильтром AuthFilter (с 5-го дня). Действия — POST, после них возврат на вкладку с сообщением:
 *   /admin/users/block    userId, days (1, 7, 30; 0 — навсегда), reason — блокировка: сразу выход из всех сессий и лобби
 *   /admin/users/unblock  userId
 *   /admin/users/role     userId, role — новая роль действует сразу, без повторного входа
 *   /admin/packs/hide     packId, reason — пак пропадает из каталога, автору и пожаловавшимся — уведомления
 *   /admin/packs/restore  packId — пак возвращается в каталог
 *   /admin/packs/reject   packId — жалобы отклонены, пак остаётся
 *   /admin/lobbies/close  code — лобби закрывается у всех игроков
 * Каждое действие записывается в журнал admin_log.
 */
@WebServlet("/admin/*")
public class AdminController extends HttpServlet {

    private static final String ADMIN_JSP = "/WEB-INF/views/admin.jsp";
    private static final String FLASH = "adminFlash";
    private static final int REASON_MAX = 300;
    private static final int LOG_LIMIT = 100;

    private final UserDAO userDAO = new UserDAO();
    private final PackDAO packDAO = new PackDAO();
    private final AdminLogDAO logDAO = new AdminLogDAO();

    // ======================== Вкладки ========================

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String path = req.getPathInfo() == null ? "/" : req.getPathInfo();
        if (!"/".equals(path)) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Нет такого раздела");
            return;
        }
        String tab = Validator.clean(req.getParameter("tab"));
        if (!tab.matches("packs|lobbies|log")) tab = "users";
        try {
            String q = Validator.clean(req.getParameter("q"));
            req.setAttribute("tab", tab);
            req.setAttribute("q", q);
            List<Map<String, Object>> queue = packDAO.moderationQueue();
            List<Map<String, Object>> lobbies = LobbyManager.get().all().stream().map(LobbyState::summary).collect(Collectors.toList());
            req.setAttribute("reportCount", queue.stream().mapToInt(p -> ((List<?>) p.get("reports")).size()).sum());
            req.setAttribute("lobbyCount", lobbies.size());
            switch (tab) {
                case "packs":
                    req.setAttribute("queue", queue);
                    break;
                case "lobbies":
                    req.setAttribute("lobbies", lobbies);
                    break;
                case "log": {
                    AdminLogDAO.Action action = null;
                    try {
                        action = AdminLogDAO.Action.valueOf(Validator.clean(req.getParameter("action")));
                    } catch (IllegalArgumentException e) {
                        // все действия
                    }
                    req.setAttribute("action", action == null ? "" : action.name());
                    req.setAttribute("actions", AdminLogDAO.Action.values());
                    req.setAttribute("log", logDAO.latest(action, q, LOG_LIMIT));
                    break;
                }
                default: {
                    User.Role role = role(req.getParameter("role"));
                    boolean blocked = "1".equals(req.getParameter("blocked"));
                    req.setAttribute("role", role == null ? "" : role.name());
                    req.setAttribute("blocked", blocked);
                    req.setAttribute("users", userDAO.search(q, role, blocked));
                }
            }
            HttpSession session = req.getSession(false);
            if (session != null && session.getAttribute(FLASH) != null) {
                req.setAttribute("flash", session.getAttribute(FLASH));
                session.removeAttribute(FLASH);
            }
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
        resp.setHeader("Cache-Control", "no-store");
        req.getRequestDispatcher(ADMIN_JSP).forward(req, resp);
    }

    // ======================== Действия ========================

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User admin = AuthController.currentUser(req);
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        String tab = path.startsWith("/packs") ? "packs" : path.startsWith("/lobbies") ? "lobbies" : "users";
        String message;
        boolean ok = true;
        try {
            switch (path) {
                case "/users/block": message = block(admin, req); break;
                case "/users/unblock": message = unblock(admin, req); break;
                case "/users/role": message = changeRole(admin, req); break;
                case "/packs/hide": message = hide(admin, req); break;
                case "/packs/restore": message = restore(admin, req); break;
                case "/packs/reject": message = reject(admin, req); break;
                case "/lobbies/close": message = closeLobby(admin, req); break;
                default:
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Нет такого действия");
                    return;
            }
        } catch (AdminException e) {
            message = e.getMessage();
            ok = false;
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
        req.getSession().setAttribute(FLASH, (ok ? "ok:" : "error:") + message);
        resp.setStatus(HttpServletResponse.SC_SEE_OTHER);
        resp.setHeader("Location", req.getContextPath() + "/admin?tab=" + tab + (ok ? "" : "&failed"));
    }

    // ---------- Пользователи ----------

    private String block(User admin, HttpServletRequest req) throws SQLException {
        User u = target(admin, req, "заблокировать");
        if (u.isAdmin()) throw new AdminException("Администратора сначала переведите в другую роль");
        String reason = reason(req);
        String daysText = Validator.clean(req.getParameter("days"));
        if (!daysText.matches("0|1|7|30")) throw new AdminException("Срок блокировки: 1, 7, 30 дней или навсегда");
        int days = Integer.parseInt(daysText);
        LocalDateTime until = days == 0 ? User.FOREVER : LocalDateTime.now().plusDays(days);
        userDAO.updateBlock(u.getId(), until, reason);
        // сразу: сессии закрываются на следующем запросе (AccountGuard), лобби и уведомления — прямо сейчас
        AccountGuard.blocked(u.getId(), until);
        int lobbies = LobbyManager.get().removeEverywhere(u.getId(), reason);
        NotificationService.get().disconnect(u.getId(), reason);
        String term = days == 0 ? "навсегда" : "на " + days + " дн.";
        logDAO.add(admin.getId(), AdminLogDAO.Action.BLOCK, AdminLogDAO.Target.USER, u.getId(), u.getUsername(), term + ": " + reason);
        return u.getUsername() + " заблокирован " + term + (lobbies > 0 ? " и убран из лобби (" + lobbies + ")" : "");
    }

    private String unblock(User admin, HttpServletRequest req) throws SQLException {
        User u = target(admin, req, "разблокировать");
        if (!u.isBlocked()) throw new AdminException(u.getUsername() + " не заблокирован");
        userDAO.updateBlock(u.getId(), null, null);
        AccountGuard.unblocked(u.getId());
        logDAO.add(admin.getId(), AdminLogDAO.Action.UNBLOCK, AdminLogDAO.Target.USER, u.getId(), u.getUsername(), null);
        return u.getUsername() + " разблокирован";
    }

    private String changeRole(User admin, HttpServletRequest req) throws SQLException {
        User u = target(admin, req, "сменить роль");
        User.Role role = role(req.getParameter("role"));
        if (role == null) throw new AdminException("Неизвестная роль");
        if (role == u.getRoleType()) throw new AdminException("У " + u.getUsername() + " уже эта роль");
        userDAO.updateRole(u.getId(), role);
        AccountGuard.roleChanged(u.getId(), role);
        User changed = new User();
        changed.setRoleType(role);
        logDAO.add(admin.getId(), AdminLogDAO.Action.ROLE, AdminLogDAO.Target.USER, u.getId(), u.getUsername(),
                u.getRoleTitle() + " → " + changed.getRoleTitle());
        return u.getUsername() + ": роль «" + changed.getRoleTitle() + "»";
    }

    /** Пользователь из параметра userId; над собой администратор действий не делает. */
    private User target(User admin, HttpServletRequest req, String what) throws SQLException {
        String id = Validator.clean(req.getParameter("userId"));
        Optional<User> u = id.matches("\\d{1,9}") ? userDAO.findById(Integer.parseInt(id)) : Optional.empty();
        if (!u.isPresent()) throw new AdminException("Пользователь не найден");
        if (u.get().getId() == admin.getId()) throw new AdminException("Нельзя " + what + " самому себе");
        return u.get();
    }

    // ---------- Паки и жалобы ----------

    private String hide(User admin, HttpServletRequest req) throws SQLException {
        Pack p = pack(req);
        String reason = reason(req);
        if (!packDAO.hide(p.getId(), reason)) throw new AdminException("Пак «" + p.getTitle() + "» не в каталоге — скрывать нечего");
        List<Integer> reporters = packDAO.closeReports(p.getId(), "RESOLVED");
        NotificationService ns = NotificationService.get();
        ns.sendQuietly(p.getAuthorId(), Notification.Type.PACK_HIDDEN,
                "Ваш пак «" + p.getTitle() + "» скрыт модератором. Причина: " + reason, "/packs/" + p.getId());
        for (int r : reporters) {
            ns.sendQuietly(r, Notification.Type.REPORT_RESOLVED, "Жалоба на пак «" + p.getTitle() + "» рассмотрена: пак скрыт", null);
        }
        logDAO.add(admin.getId(), AdminLogDAO.Action.HIDE_PACK, AdminLogDAO.Target.PACK, p.getId(), p.getTitle(),
                reason + (reporters.isEmpty() ? "" : " (жалоб: " + reporters.size() + ")"));
        return "Пак «" + p.getTitle() + "» скрыт из каталога, автор получил уведомление";
    }

    private String restore(User admin, HttpServletRequest req) throws SQLException {
        Pack p = pack(req);
        if (!packDAO.restore(p.getId())) throw new AdminException("Пак «" + p.getTitle() + "» не скрыт");
        NotificationService.get().sendQuietly(p.getAuthorId(), Notification.Type.PACK_RESTORED,
                "Ваш пак «" + p.getTitle() + "» снова в каталоге", "/packs/" + p.getId());
        logDAO.add(admin.getId(), AdminLogDAO.Action.RESTORE_PACK, AdminLogDAO.Target.PACK, p.getId(), p.getTitle(), null);
        return "Пак «" + p.getTitle() + "» восстановлен в каталоге";
    }

    private String reject(User admin, HttpServletRequest req) throws SQLException {
        Pack p = pack(req);
        List<Integer> reporters = packDAO.closeReports(p.getId(), "REJECTED");
        if (reporters.isEmpty()) throw new AdminException("Новых жалоб на «" + p.getTitle() + "» нет");
        for (int r : reporters) {
            NotificationService.get().sendQuietly(r, Notification.Type.REPORT_RESOLVED,
                    "Жалоба на пак «" + p.getTitle() + "» отклонена: нарушений не нашли", "/packs/" + p.getId());
        }
        logDAO.add(admin.getId(), AdminLogDAO.Action.REJECT_REPORTS, AdminLogDAO.Target.PACK, p.getId(), p.getTitle(),
                "жалоб: " + reporters.size());
        return "Жалобы на «" + p.getTitle() + "» отклонены (" + reporters.size() + ")";
    }

    private Pack pack(HttpServletRequest req) throws SQLException {
        String id = Validator.clean(req.getParameter("packId"));
        Optional<Pack> p = id.matches("\\d{1,9}") ? packDAO.findById(Integer.parseInt(id), 0) : Optional.empty();
        return p.orElseThrow(() -> new AdminException("Пак не найден"));
    }

    // ---------- Лобби ----------

    private String closeLobby(User admin, HttpServletRequest req) throws SQLException {
        String code = LobbyCodeUtil.normalize(Validator.clean(req.getParameter("code")));
        LobbyState state = LobbyCodeUtil.isValid(code) ? LobbyManager.get().all().stream()
                .filter(s -> s.getCode().equals(code)).findFirst().orElse(null) : null;
        if (state == null || !LobbyManager.get().closeByAdmin(code)) throw new AdminException("Лобби " + code + " уже закрыто");
        logDAO.add(admin.getId(), AdminLogDAO.Action.CLOSE_LOBBY, AdminLogDAO.Target.LOBBY, state.getRoomId(), code,
                "игроков: " + state.playerIds().size());
        return "Лобби " + code + " закрыто у всех игроков";
    }

    // ======================== Общее ========================

    private static String reason(HttpServletRequest req) {
        String reason = Validator.clean(req.getParameter("reason"));
        if (reason.isEmpty()) throw new AdminException("Укажите причину — её увидит пользователь");
        if (reason.length() > REASON_MAX) throw new AdminException("Причина — не длиннее " + REASON_MAX + " символов");
        return reason;
    }

    private static User.Role role(String value) {
        try {
            return User.Role.valueOf(Validator.clean(value));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Ошибка проверки: текст показывается администратору над вкладкой. */
    private static final class AdminException extends RuntimeException {
        AdminException(String message) {
            super(message);
        }
    }
}
