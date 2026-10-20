package com.voicelab.controllers;

import com.voicelab.dao.MediaDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.models.Media;
import com.voicelab.models.Room;
import com.voicelab.models.User;
import com.voicelab.util.Validator;
import com.voicelab.util.YouTubeUtil;

import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Управление комнатами (виртуальными студиями).
 *   GET  /rooms              — список комнат, доступных пользователю (+ поиск и фильтры)
 *   GET  /rooms/new          — форма создания        POST /rooms/new    — создание
 *   GET  /rooms/edit?id=N    — форма редактирования  POST /rooms/edit   — сохранение изменений
 *   POST /rooms/delete       — удаление (мягкое: статус DELETED)
 * Доступ: все адреса /rooms/* закрыты AuthFilter'ом (нужен вход).
 * Создавать комнаты может основной пользователь или администратор, гость — нет.
 * Редактировать и удалять — только владелец комнаты или администратор.
 */
@WebServlet(urlPatterns = {"/rooms", "/rooms/*"})
public class RoomController extends HttpServlet {

    private static final String LIST_JSP = "/WEB-INF/views/rooms.jsp";
    private static final String FORM_JSP = "/WEB-INF/views/room_form.jsp";

    private static final int TITLE_MAX = 100;
    private static final int DESCRIPTION_MAX = 1000;

    private final RoomDAO roomDAO = new RoomDAO();
    private final MediaDAO mediaDAO = new MediaDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        try {
            switch (action(req)) {
                case "":
                    list(req, resp, user);
                    break;
                case "/new":
                    if (!user.canManageRooms()) {
                        deny(resp, "Гостевой пользователь не может создавать комнаты");
                        return;
                    }
                    req.setAttribute("mode", "new");
                    req.setAttribute("privacy", Room.Privacy.PUBLIC.name());
                    req.getRequestDispatcher(FORM_JSP).forward(req, resp);
                    break;
                case "/edit":
                    showEditForm(req, resp, user);
                    break;
                case "/delete":
                    // Удаление меняет данные, поэтому только через POST (форма с подтверждением)
                    resp.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Удаление выполняется только через форму");
                    break;
                default:
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Страница не найдена");
            }
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = AuthController.currentUser(req);
        try {
            switch (action(req)) {
                case "/new":
                    create(req, resp, user);
                    break;
                case "/edit":
                    update(req, resp, user);
                    break;
                case "/delete":
                    delete(req, resp, user);
                    break;
                default:
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Страница не найдена");
            }
        } catch (SQLException e) {
            throw new ServletException("Ошибка базы данных", e);
        }
    }

    // ======================== Список и поиск ========================

    private void list(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, ServletException, IOException {
        String q = Validator.clean(req.getParameter("q"));
        Room.Privacy privacy = parseEnum(Room.Privacy.class, req.getParameter("privacy"));
        Room.Status status = parseEnum(Room.Status.class, req.getParameter("status"));
        if (status == Room.Status.DELETED && !user.isAdmin()) {
            status = null; // удалённые комнаты видит только администратор
        }

        // Пользователь видит открытые комнаты и свои закрытые; администратор — все
        List<Room> rooms = roomDAO.search(q, privacy, status).stream()
                .filter(r -> user.isAdmin() || !r.isPrivate() || r.isOwnedBy(user))
                .collect(Collectors.toList());

        if (req.getParameter("created") != null) {
            req.setAttribute("message", "Комната создана");
        } else if (req.getParameter("updated") != null) {
            req.setAttribute("message", "Изменения сохранены");
        } else if (req.getParameter("deleted") != null) {
            req.setAttribute("message", "Комната удалена");
        }

        // Видео каждой комнаты — для превью-кадра и длительности в списке
        Map<Integer, Media> media = new java.util.HashMap<>();
        for (Room r : rooms) {
            mediaDAO.findMainByRoom(r.getId()).ifPresent(m -> media.put(r.getId(), m));
        }

        req.setAttribute("rooms", rooms);
        req.setAttribute("media", media);
        req.setAttribute("q", q);
        req.setAttribute("privacy", privacy == null ? "" : privacy.name());
        req.setAttribute("status", status == null ? "" : status.name());
        req.getRequestDispatcher(LIST_JSP).forward(req, resp);
    }

    // ======================== Создание ========================

    private void create(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, ServletException, IOException {
        if (!user.canManageRooms()) {
            deny(resp, "Гостевой пользователь не может создавать комнаты");
            return;
        }
        RoomForm form = RoomForm.read(req);
        Map<String, String> errors = form.validate();
        if (!errors.isEmpty()) {
            showFormWithErrors(req, resp, "new", form, errors);
            return;
        }

        Room room = new Room(form.title, form.descriptionOrNull(), form.privacy, user.getId());
        Media video = new Media(Media.SourceType.YOUTUBE, form.normalizedUrl, null);
        int id = roomDAO.createWithMedia(room, video); // комната и видео — в одной транзакции
        resp.sendRedirect(req.getContextPath() + "/rooms?created=" + id);
    }

    // ======================== Редактирование ========================

    private void showEditForm(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, ServletException, IOException {
        Optional<Room> found = findEditableRoom(req, resp, user);
        if (!found.isPresent()) {
            return;
        }
        Room room = found.get();
        Optional<Media> media = mediaDAO.findMainByRoom(room.getId());

        req.setAttribute("mode", "edit");
        req.setAttribute("id", room.getId());
        req.setAttribute("title", room.getTitle());
        req.setAttribute("description", room.getDescription() == null ? "" : room.getDescription());
        req.setAttribute("videoUrl", media.map(Media::getMediaUrl).orElse(""));
        req.setAttribute("privacy", room.getPrivacyType().name());
        req.setAttribute("status", room.getStatus().name());
        req.getRequestDispatcher(FORM_JSP).forward(req, resp);
    }

    private void update(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, ServletException, IOException {
        Optional<Room> found = findEditableRoom(req, resp, user);
        if (!found.isPresent()) {
            return;
        }
        Room room = found.get();
        RoomForm form = RoomForm.read(req);
        Map<String, String> errors = form.validate();
        if (!errors.isEmpty()) {
            req.setAttribute("id", room.getId());
            showFormWithErrors(req, resp, "edit", form, errors);
            return;
        }

        room.setTitle(form.title);
        room.setDescription(form.descriptionOrNull());
        room.setPrivacyType(form.privacy);
        room.setStatus(form.status == Room.Status.FINISHED ? Room.Status.FINISHED : Room.Status.ACTIVE);
        roomDAO.update(room);

        // Видео: заменяем ссылку, если она изменилась (или добавляем, если видео ещё не было)
        Optional<Media> media = mediaDAO.findMainByRoom(room.getId());
        if (media.isPresent()) {
            if (!form.normalizedUrl.equals(media.get().getMediaUrl())) {
                Media m = media.get();
                m.setSourceType(Media.SourceType.YOUTUBE);
                m.setMediaUrl(form.normalizedUrl);
                m.setDuration(null);
                mediaDAO.update(m);
            }
        } else {
            Media m = new Media(Media.SourceType.YOUTUBE, form.normalizedUrl, null);
            m.setRoomId(room.getId());
            mediaDAO.create(m);
        }
        resp.sendRedirect(req.getContextPath() + "/rooms?updated=" + room.getId());
    }

    // ======================== Удаление ========================

    private void delete(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, IOException {
        Optional<Room> room = findEditableRoom(req, resp, user);
        if (!room.isPresent()) {
            return;
        }
        // Мягкое удаление: запись остаётся в БД как бэкап, из списков комната пропадает
        roomDAO.softDelete(room.get().getId());
        resp.sendRedirect(req.getContextPath() + "/rooms?deleted=" + room.get().getId());
    }

    // ======================== Вспомогательные методы ========================

    /** "" для /rooms, "/new", "/edit", "/delete" для /rooms/... */
    private static String action(HttpServletRequest req) {
        String path = req.getPathInfo();
        return path == null || path.equals("/") ? "" : path;
    }

    /**
     * Находит комнату по параметру id и проверяет, что пользователь может её менять.
     * Если нет — сразу отправляет 404 или 403 и возвращает пустой Optional.
     */
    private Optional<Room> findEditableRoom(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, IOException {
        int id;
        try {
            id = Integer.parseInt(req.getParameter("id"));
        } catch (NumberFormatException e) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Комната не найдена");
            return Optional.empty();
        }
        Optional<Room> room = roomDAO.findById(id);
        if (!room.isPresent() || room.get().getStatus() == Room.Status.DELETED) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Комната не найдена или удалена");
            return Optional.empty();
        }
        if (!room.get().canBeEditedBy(user)) {
            deny(resp, user.isGuest()
                    ? "Гостевой пользователь не может изменять комнаты"
                    : "Изменять и удалять комнату может только её владелец");
            return Optional.empty();
        }
        return room;
    }

    /** Отказ в доступе: код 403 и понятное сообщение на странице error.jsp. */
    private static void deny(HttpServletResponse resp, String message) throws IOException {
        resp.sendError(HttpServletResponse.SC_FORBIDDEN, message);
    }

    private void showFormWithErrors(HttpServletRequest req, HttpServletResponse resp, String mode,
                                    RoomForm form, Map<String, String> errors)
            throws ServletException, IOException {
        req.setAttribute("errors", errors);
        req.setAttribute("mode", mode);
        req.setAttribute("title", form.title);
        req.setAttribute("description", form.description);
        req.setAttribute("videoUrl", form.videoUrl);
        req.setAttribute("privacy", form.privacy.name());
        req.setAttribute("status", form.status.name());
        req.getRequestDispatcher(FORM_JSP).forward(req, resp);
    }

    /** Значение перечисления из параметра формы; null — параметр пустой или неверный. */
    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Данные формы создания/редактирования комнаты и их проверка. */
    private static class RoomForm {
        String title;
        String description;
        Room.Privacy privacy;
        Room.Status status;
        String videoUrl;
        String normalizedUrl;

        static RoomForm read(HttpServletRequest req) {
            RoomForm f = new RoomForm();
            f.title = Validator.clean(req.getParameter("title"));
            f.description = Validator.clean(req.getParameter("description"));
            Room.Privacy p = parseEnum(Room.Privacy.class, req.getParameter("privacy"));
            f.privacy = p == null ? Room.Privacy.PUBLIC : p;
            Room.Status s = parseEnum(Room.Status.class, req.getParameter("status"));
            f.status = s == null ? Room.Status.ACTIVE : s;
            f.videoUrl = Validator.clean(req.getParameter("videoUrl"));
            f.normalizedUrl = YouTubeUtil.normalize(f.videoUrl).orElse(null);
            return f;
        }

        Map<String, String> validate() {
            Map<String, String> errors = new LinkedHashMap<>();
            if (title.isEmpty()) {
                errors.put("title", "Введите название комнаты");
            } else if (title.length() > TITLE_MAX) {
                errors.put("title", "Название — не больше " + TITLE_MAX + " символов");
            }
            if (description.length() > DESCRIPTION_MAX) {
                errors.put("description", "Описание — не больше " + DESCRIPTION_MAX + " символов");
            }
            if (videoUrl.isEmpty()) {
                errors.put("videoUrl", "Вставьте ссылку на видео YouTube");
            } else if (normalizedUrl == null) {
                errors.put("videoUrl", "Ссылка не ведёт на видео YouTube. Пример: https://www.youtube.com/watch?v=dQw4w9WgXcQ");
            }
            return errors;
        }

        String descriptionOrNull() {
            return description.isEmpty() ? null : description;
        }
    }
}
