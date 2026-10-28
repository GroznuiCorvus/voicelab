package com.voicelab.testpages;

import com.voicelab.dao.MediaDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.Media;
import com.voicelab.models.Room;
import com.voicelab.models.User;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.Optional;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 4: http://localhost:8080/VoiceLab/test/rooms
 * Прогоняет все операции RoomDAO и MediaDAO на временной комнате и показывает результат.
 */
@WebServlet("/test/rooms")
public class RoomTestServlet extends HttpServlet {

    private final RoomDAO roomDAO = new RoomDAO();
    private final MediaDAO mediaDAO = new MediaDAO();
    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        out.println("<!DOCTYPE html><html><head><meta charset='UTF-8'><title>VoiceLab — тест RoomDAO</title>"
                + "<style>body{font-family:Arial;background:#1e1e1e;color:#eee;padding:20px}"
                + "table{border-collapse:collapse}td,th{border:1px solid #555;padding:6px 10px}"
                + ".ok{color:#7c4}.fail{color:#e55}</style></head><body>");
        out.println("<h2>День 4 — проверка Room.java и RoomDAO.java</h2><ol>");

        String title = "Тест_" + System.currentTimeMillis();
        int id = 0;
        try {
            int before = roomDAO.count();
            step(out, "Подключение к БД, комнат в таблице: " + before, true);

            // Тестовые пользователи из setup.sql
            User owner = userDAO.findByUsername("VoiceMaster").orElseThrow(() -> new IllegalStateException("нет VoiceMaster"));
            User guest = userDAO.findByUsername("Viewer_01").orElseThrow(() -> new IllegalStateException("нет Viewer_01"));
            User admin = userDAO.findByUsername("Admin_Yuhnik").orElseThrow(() -> new IllegalStateException("нет Admin_Yuhnik"));

            Room room = new Room(title, "Временная комната для проверки", Room.Privacy.PRIVATE, owner.getId());
            Media video = new Media(Media.SourceType.YOUTUBE, "https://www.youtube.com/watch?v=dQw4w9WgXcQ", 300);
            id = roomDAO.createWithMedia(room, video);
            final int roomId = id;
            step(out, "CREATE: комната «" + title + "» с видео создана, id=" + id, id > 0 && video.getId() > 0);

            Optional<Room> found = roomDAO.findById(id);
            step(out, "READ findById (с логином владельца через JOIN): " + found.map(Room::toString).orElse("не найдена"),
                    found.isPresent() && "VoiceMaster".equals(found.get().getOwnerUsername()));

            Optional<Media> media = mediaDAO.findMainByRoom(id);
            step(out, "READ видео комнаты: " + media.map(Media::toString).orElse("нет"),
                    media.isPresent() && media.get().isYoutube() && "5:00".equals(media.get().getDurationText()));

            int countBefore = roomDAO.count();
            boolean rolledBack;
            try {
                // media_url NOT NULL → вставка видео упадёт, и комната тоже должна откатиться
                roomDAO.createWithMedia(new Room(title + "_bad", null, Room.Privacy.PUBLIC, owner.getId()),
                        new Media(Media.SourceType.LOCAL, null, null));
                rolledBack = false;
            } catch (Exception expected) {
                rolledBack = roomDAO.count() == countBefore;
            }
            step(out, "Транзакция: при ошибке в видео комната не создаётся (откат)", rolledBack);

            step(out, "Поиск по названию «" + title + "»",
                    roomDAO.search(title, null, null).stream().anyMatch(r -> r.getId() == roomId));
            step(out, "Знаки % и _ в поиске ищутся как обычные символы, а не как шаблон LIKE",
                    roomDAO.search("%", null, null).isEmpty()
                            && roomDAO.search("_", null, null).stream().allMatch(r -> r.getTitle().contains("_")
                                    || (r.getDescription() != null && r.getDescription().contains("_"))));
            step(out, "Фильтры: закрытые + активные",
                    roomDAO.search(null, Room.Privacy.PRIVATE, Room.Status.ACTIVE).stream().anyMatch(r -> r.getId() == roomId)
                            && roomDAO.search(null, Room.Privacy.PUBLIC, null).stream().noneMatch(r -> r.getId() == roomId));
            step(out, "Видимость: владелец видит свою закрытую комнату",
                    roomDAO.findVisibleTo(owner.getId()).stream().anyMatch(r -> r.getId() == roomId));
            step(out, "Видимость: гость НЕ видит чужую закрытую комнату",
                    roomDAO.findVisibleTo(guest.getId()).stream().noneMatch(r -> r.getId() == roomId));

            Room r0 = found.orElseThrow(IllegalStateException::new);
            step(out, "Права: владелец и админ могут редактировать, гость — нет",
                    r0.canBeEditedBy(owner) && r0.canBeEditedBy(admin) && !r0.canBeEditedBy(guest));

            r0.setTitle(title + " (изм.)");
            r0.setPrivacyType(Room.Privacy.PUBLIC);
            boolean updated = roomDAO.update(r0);
            Room afterUpdate = roomDAO.findById(id).orElse(null);
            step(out, "UPDATE: название и приватность → "
                            + (afterUpdate != null ? afterUpdate.getTitle() + ", " + afterUpdate.getPrivacyType() : "-"),
                    updated && afterUpdate != null && afterUpdate.getTitle().endsWith("(изм.)") && !afterUpdate.isPrivate());

            Media m = media.orElseThrow(IllegalStateException::new);
            m.setDuration(95);
            mediaDAO.update(m);
            Optional<Media> m2 = mediaDAO.findById(m.getId());
            step(out, "UPDATE видео: длительность → " + m2.map(Media::getDurationText).orElse("-"),
                    m2.isPresent() && "1:35".equals(m2.get().getDurationText()));

            roomDAO.softDelete(id);
            Optional<Room> soft = roomDAO.findById(id);
            step(out, "Мягкое удаление: статус DELETED, комнаты нет в списках, но запись осталась",
                    soft.isPresent() && soft.get().getStatus() == Room.Status.DELETED
                            && roomDAO.findVisibleTo(owner.getId()).stream().noneMatch(r -> r.getId() == roomId)
                            && roomDAO.search(title, null, null).isEmpty());

            boolean deleted = roomDAO.delete(id);
            step(out, "DELETE: комната удалена окончательно, её видео удалено каскадно",
                    deleted && !roomDAO.findById(id).isPresent() && mediaDAO.findByRoom(id).isEmpty());
            id = 0;

            out.println("</ol><h3>Комнаты в базе voicelab_db</h3><table><tr><th>ID</th><th>Название</th>"
                    + "<th>Владелец</th><th>Приватность</th><th>Статус</th><th>Видео</th><th>Длительность</th><th>Создана</th></tr>");
            for (Room r : roomDAO.findAll()) {
                Optional<Media> v = mediaDAO.findMainByRoom(r.getId());
                out.println("<tr><td>" + r.getId() + "</td><td>" + esc(r.getTitle()) + "</td><td>"
                        + esc(r.getOwnerUsername()) + "</td><td>" + r.getPrivacyType() + "</td><td>" + r.getStatus()
                        + "</td><td>" + esc(v.map(x -> x.getSourceType() + ": " + x.getMediaUrl()).orElse("—"))
                        + "</td><td>" + v.map(Media::getDurationText).orElse("—")
                        + "</td><td>" + r.getCreatedAt() + "</td></tr>");
            }
            out.println("</table>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + esc(e.toString()) + "</p>"
                    + "<p>Проверь: запущена ли служба MySQL и выполнен ли database/setup.sql.</p>");
        } finally {
            if (id > 0) {
                try {
                    roomDAO.delete(id); // проверка прервалась — убираем временную комнату
                } catch (Exception ignored) {
                    // комната останется в БД, её можно удалить вручную
                }
            }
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
