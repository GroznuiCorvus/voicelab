package com.voicelab.controllers;

import static com.voicelab.controllers.TestHttp.step;

import com.voicelab.controllers.TestHttp.Reply;
import com.voicelab.dao.MediaDAO;
import com.voicelab.dao.RoomDAO;
import com.voicelab.dao.UserDAO;
import com.voicelab.models.Media;
import com.voicelab.models.Room;
import com.voicelab.models.User;
import com.voicelab.util.YouTubeUtil;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверочная страница дня 6: http://localhost:8080/VoiceLab/test/roomcontroller
 * Проверяет ссылки YouTube, создание, редактирование и удаление комнат через HTTP-запросы,
 * а также права разных пользователей (основной пользователь, гость, администратор).
 */
@WebServlet("/test/roomcontroller")
public class RoomControllerTestServlet extends HttpServlet {

    private static final String VIDEO_ID = "dQw4w9WgXcQ";
    private static final String VIDEO_ID_2 = "9bZkp7q19f0";
    private static final String WATCH = "https://www.youtube.com/watch?v=";

    private final RoomDAO roomDAO = new RoomDAO();
    private final MediaDAO mediaDAO = new MediaDAO();
    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — тест RoomController",
                "День 6 — проверка RoomController.java (создание, редактирование, удаление комнат)");

        String base = TestHttp.base(req);
        String ctx = req.getContextPath();
        long ts = System.currentTimeMillis();
        String title = "Озвучка_тест_" + ts;
        String otherName = "other_" + ts;
        int roomId = 0;
        Reply r;

        try {
            // ---------- YouTubeUtil ----------
            out.println("<h3>Проверка ссылок YouTube (YouTubeUtil)</h3><ol>");
            List<String> good = Arrays.asList(
                    WATCH + VIDEO_ID,
                    "https://youtu.be/" + VIDEO_ID,
                    "youtube.com/watch?v=" + VIDEO_ID,
                    "https://m.youtube.com/watch?v=" + VIDEO_ID + "&t=30s",
                    "https://www.youtube.com/embed/" + VIDEO_ID,
                    "https://www.youtube.com/shorts/" + VIDEO_ID);
            step(out, "Принимаются ссылки watch?v=, youtu.be, без https://, мобильная, embed, shorts → ID " + VIDEO_ID,
                    good.stream().allMatch(u -> YouTubeUtil.extractVideoId(u).map(VIDEO_ID::equals).orElse(false)));

            List<String> bad = Arrays.asList(
                    "https://vimeo.com/76979871",
                    WATCH + "short",
                    "просто текст",
                    "https://youtube.com.evil.com/watch?v=" + VIDEO_ID,
                    "");
            step(out, "Отклоняются: Vimeo, неверный ID, текст, поддельный домен youtube.com.evil.com, пустая строка",
                    bad.stream().noneMatch(YouTubeUtil::isValid));

            step(out, "Ссылка приводится к единому виду: youtu.be/… → " + WATCH + VIDEO_ID,
                    YouTubeUtil.normalize("https://youtu.be/" + VIDEO_ID).map((WATCH + VIDEO_ID)::equals).orElse(false));

            // ---------- Создание ----------
            out.println("</ol><h3>Создание комнаты (основной пользователь VoiceMaster)</h3><ol>");
            r = TestHttp.get(base + "/rooms", null);
            step(out, "Без входа /rooms недоступен → перенаправление на вход",
                    r.status == 302 && r.location != null && r.location.startsWith(ctx + "/login"));

            String owner = TestHttp.login(base, "VoiceMaster", "user123");
            r = TestHttp.get(base + "/rooms", owner);
            step(out, "Список комнат открывается и содержит комнату из БД «Озвучка Аниме (Серия 1)»",
                    r.status == 200 && r.body.contains("Озвучка Аниме (Серия 1)"));

            r = TestHttp.get(base + "/rooms/new", owner);
            step(out, "GET /rooms/new — открывается форма создания",
                    r.status == 200 && r.body.contains("Новая комната"));

            int before = roomDAO.count();
            r = TestHttp.post(base + "/rooms/new", owner, "title", "", "videoUrl", "https://vimeo.com/76979871");
            step(out, "Пустое название и ссылка на Vimeo → ошибки на форме, комната не создана",
                    r.status == 200 && r.body.contains("Введите название комнаты")
                            && r.body.contains("Ссылка не ведёт на видео YouTube") && roomDAO.count() == before);

            r = TestHttp.post(base + "/rooms/new", owner, "title", title, "description", "Проверочная комната",
                    "videoUrl", "https://youtu.be/" + VIDEO_ID, "privacy", "PRIVATE");
            String prefix = ctx + "/rooms?created=";
            if (r.status == 302 && r.location != null && r.location.startsWith(prefix)) {
                roomId = Integer.parseInt(r.location.substring(prefix.length()));
            }
            step(out, "Верные данные → комната создана (id=" + roomId + "), перенаправление на " + r.location, roomId > 0);

            Optional<Room> saved = roomDAO.findById(roomId);
            step(out, "В БД: владелец VoiceMaster, закрытая, название на русском без искажений",
                    saved.isPresent() && "VoiceMaster".equals(saved.get().getOwnerUsername())
                            && saved.get().isPrivate() && title.equals(saved.get().getTitle()));

            Optional<Media> video = mediaDAO.findMainByRoom(roomId);
            step(out, "Видео сохранено в media_content в едином виде: " + video.map(Media::getMediaUrl).orElse("-"),
                    video.isPresent() && (WATCH + VIDEO_ID).equals(video.get().getMediaUrl()));

            // ---------- Редактирование ----------
            out.println("</ol><h3>Редактирование</h3><ol>");
            r = TestHttp.get(base + "/rooms/edit?id=" + roomId, owner);
            step(out, "GET /rooms/edit — форма заполнена текущими данными комнаты",
                    r.status == 200 && r.body.contains(title) && r.body.contains(WATCH + VIDEO_ID));

            String newTitle = title + " (изм.)";
            r = TestHttp.post(base + "/rooms/edit", owner, "id", String.valueOf(roomId), "title", newTitle,
                    "description", "Изменённое описание", "videoUrl", WATCH + VIDEO_ID_2,
                    "privacy", "PUBLIC", "status", "FINISHED");
            Room edited = roomDAO.findById(roomId).orElse(null);
            Optional<Media> editedVideo = mediaDAO.findMainByRoom(roomId);
            step(out, "Изменены название, приватность, статус и видео → "
                            + (edited != null ? edited.getTitle() + ", " + edited.getPrivacyType() + ", " + edited.getStatus() : "-"),
                    r.status == 302 && edited != null && newTitle.equals(edited.getTitle())
                            && edited.getPrivacyType() == Room.Privacy.PUBLIC && edited.getStatus() == Room.Status.FINISHED
                            && editedVideo.map(m -> (WATCH + VIDEO_ID_2).equals(m.getMediaUrl())).orElse(false));

            r = TestHttp.post(base + "/rooms/edit", owner, "id", String.valueOf(roomId), "title", "Не сохранится",
                    "videoUrl", "https://vimeo.com/76979871");
            step(out, "Неверная ссылка при редактировании → ошибка, данные в БД не изменились",
                    r.status == 200 && r.body.contains("Ссылка не ведёт на видео YouTube")
                            && roomDAO.findById(roomId).map(x -> newTitle.equals(x.getTitle())).orElse(false));

            r = TestHttp.get(base + "/rooms/edit?id=999999999", owner);
            step(out, "Несуществующая комната → код " + r.status + " «Комната не найдена»",
                    r.status == 404 && r.body.contains("Комната не найдена"));

            // ---------- Права доступа ----------
            out.println("</ol><h3>Права доступа</h3><ol>");
            String guest = TestHttp.login(base, "Viewer_01", "guest123");
            r = TestHttp.get(base + "/rooms/new", guest);
            step(out, "Гость открывает /rooms/new → код " + r.status + " и сообщение «Гостевой пользователь не может создавать комнаты»",
                    r.status == 403 && r.body.contains("Гостевой пользователь не может создавать комнаты"));

            before = roomDAO.count();
            r = TestHttp.post(base + "/rooms/new", guest, "title", "Комната гостя", "videoUrl", "https://youtu.be/" + VIDEO_ID);
            step(out, "Гость отправляет форму создания напрямую → отказ " + r.status + ", комната не создана",
                    r.status == 403 && roomDAO.count() == before);

            final int id = roomId;
            r = TestHttp.post(base + "/rooms/delete", guest, "id", String.valueOf(id));
            step(out, "Гость пытается удалить комнату → отказ " + r.status + ", комната на месте",
                    r.status == 403 && roomDAO.findById(id).map(x -> x.getStatus() != Room.Status.DELETED).orElse(false));

            User other = new User(otherName, otherName + "@voicelab.by", User.Role.MAIN_USER, null);
            userDAO.create(other, "other123");
            String otherSession = TestHttp.login(base, otherName, "other123");
            r = TestHttp.post(base + "/rooms/edit", otherSession, "id", String.valueOf(id), "title", "Взлом",
                    "videoUrl", "https://youtu.be/" + VIDEO_ID, "privacy", "PUBLIC");
            step(out, "Другой основной пользователь не может изменить чужую комнату → " + r.status
                            + " «Изменять и удалять комнату может только её владелец»",
                    r.status == 403 && r.body.contains("только её владелец")
                            && roomDAO.findById(id).map(x -> !"Взлом".equals(x.getTitle())).orElse(false));

            String admin = TestHttp.login(base, "Admin_Yuhnik", "admin123");
            r = TestHttp.get(base + "/rooms/edit?id=" + id, admin);
            step(out, "Администратор может открыть редактирование любой комнаты (код " + r.status + ")", r.status == 200);

            // ---------- Удаление ----------
            out.println("</ol><h3>Удаление</h3><ol>");
            r = TestHttp.get(base + "/rooms/delete?id=" + id, owner);
            step(out, "Удаление через GET-ссылку запрещено → код " + r.status, r.status == 405);

            r = TestHttp.post(base + "/rooms/delete", owner, "id", String.valueOf(id));
            step(out, "Владелец удаляет комнату → статус DELETED (запись осталась для бэкапа)",
                    r.status == 302 && roomDAO.findById(id).map(x -> x.getStatus() == Room.Status.DELETED).orElse(false));

            r = TestHttp.get(base + "/rooms", owner);
            step(out, "Удалённой комнаты больше нет в списке", r.status == 200 && !r.body.contains(title));
            out.println("</ol>");
        } catch (Exception e) {
            out.println("</ol><p class='fail'><b>Ошибка:</b> " + TestHttp.esc(e.toString()) + "</p>"
                    + "<p>Проверь: запущена ли служба MySQL и выполнен ли database/setup.sql.</p>");
        } finally {
            try {
                if (roomId > 0) {
                    roomDAO.delete(roomId);
                }
                Optional<User> other = userDAO.findByUsername(otherName);
                if (other.isPresent()) {
                    userDAO.delete(other.get().getId());
                }
                out.println("<p>Временная комната и пользователь удалены из БД.</p>");
            } catch (Exception e) {
                out.println("<p class='fail'>Не удалось удалить временные данные: " + TestHttp.esc(e.toString()) + "</p>");
            }
        }
        out.println("</body></html>");
    }
}
