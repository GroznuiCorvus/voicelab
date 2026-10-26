package com.voicelab.dao;

import com.voicelab.models.Pack;
import com.voicelab.models.PackCharacter;
import com.voicelab.models.PackLine;
import com.voicelab.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * DAO для паков (день 10): таблицы packs, pack_characters, pack_lines,
 * а также подписки, лайки и жалобы (pack_subscriptions, pack_likes, pack_reports).
 * Число лайков, персонажей и реплик считается подзапросами; «подписан» и «лайкнул» — для текущего игрока.
 * Все запросы через PreparedStatement.
 */
public class PackDAO {

    /** Вкладка каталога на главной. */
    public enum Tab {
        ALL,   // все опубликованные паки
        MINE,  // паки игрока, включая черновики
        SUBS   // опубликованные паки, на которые игрок подписан
    }

    /** Порядок каталога. */
    public enum Sort {
        POPULAR, NEW
    }

    /** Причина жалобы (столбец pack_reports.reason). */
    public enum ReportReason {
        COPYRIGHT("Авторские права"), OFFENSIVE("Оскорбительное содержание"), BROKEN("Не работает"), OTHER("Другое");

        private final String title;

        ReportReason(String title) {
            this.title = title;
        }

        public String getTitle() { return title; }
    }

    // Первые два параметра запроса — ID текущего игрока (для subscribed и liked)
    private static final String SELECT =
            "SELECT p.id, p.author_id, p.title, p.film, p.source_type, p.video_url, p.background_url, "
                    + "p.clip_start, p.clip_end, p.poster_url, p.credit, p.status, p.created_at, p.rights_confirmed, p.published_at, p.hidden_reason, "
                    + "u.username AS author_username, "
                    + "(SELECT COUNT(*) FROM pack_likes l WHERE l.pack_id = p.id) AS likes, "
                    + "(SELECT COUNT(*) FROM pack_characters c WHERE c.pack_id = p.id) AS character_count, "
                    + "(SELECT COUNT(*) FROM pack_lines n WHERE n.pack_id = p.id) AS line_count, "
                    + "EXISTS (SELECT 1 FROM pack_subscriptions s WHERE s.pack_id = p.id AND s.user_id = ?) AS subscribed, "
                    + "EXISTS (SELECT 1 FROM pack_likes k WHERE k.pack_id = p.id AND k.user_id = ?) AS liked "
                    + "FROM packs p JOIN users u ON u.id = p.author_id ";

    // ======================== CREATE ========================

    /** Создаёт пак без персонажей и реплик (черновик создателя паков, день 11). @return ID пака */
    public int create(Pack pack) throws SQLException {
        try (Connection con = DBConnection.getConnection()) {
            return insert(con, pack);
        }
    }

    /**
     * Создаёт пак вместе с персонажами и репликами в одной транзакции.
     * У реплик в characterId передаётся номер персонажа в списке characters (с 0) —
     * настоящие ID появятся только после вставки персонажей.
     * @return ID пака
     */
    public int createWithContent(Pack pack, List<PackCharacter> characters, List<PackLine> lines) throws SQLException {
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                int packId = insert(con, pack);
                List<Integer> ids = new ArrayList<>();
                int order = 1;
                for (PackCharacter ch : characters) {
                    ch.setPackId(packId);
                    ch.setSortOrder(order++);
                    ids.add(insertCharacter(con, ch));
                }
                order = 1;
                for (PackLine line : lines) {
                    line.setPackId(packId);
                    line.setCharacterId(ids.get(line.getCharacterId()));
                    line.setLineOrder(order++);
                    insertLine(con, line);
                }
                con.commit();
                return packId;
            } catch (SQLException | RuntimeException e) {
                con.rollback();
                pack.setId(0);
                throw e;
            }
        }
    }

    // ======================== READ ========================

    /** Пак с персонажами и репликами. @param viewerId текущий игрок (0 — без отметок подписки и лайка) */
    public Optional<Pack> findById(int id, int viewerId) throws SQLException {
        List<Pack> list = findMany(SELECT + "WHERE p.id = ?", viewerId, viewerId, id);
        if (list.isEmpty()) {
            return Optional.empty();
        }
        Pack pack = list.get(0);
        pack.setCharacters(findCharacters(id));
        pack.setLines(findLines(id));
        return Optional.of(pack);
    }

    /**
     * Каталог для главной: вкладка, поиск по названию пака и фильма, число персонажей
     * (1, 2 или 3 — «3 и больше»), порядок. Любой фильтр может быть null — тогда он не применяется.
     */
    public List<Pack> search(Tab tab, String text, Integer characters, Sort sort, int viewerId) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT).append("WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        params.add(viewerId);
        params.add(viewerId);

        if (tab == Tab.MINE) {
            sql.append(" AND p.author_id = ?");
            params.add(viewerId);
        } else {
            sql.append(" AND p.status = 'PUBLISHED'");
            if (tab == Tab.SUBS) {
                sql.append(" AND EXISTS (SELECT 1 FROM pack_subscriptions s2 WHERE s2.pack_id = p.id AND s2.user_id = ?)");
                params.add(viewerId);
            }
        }
        if (text != null && !text.trim().isEmpty()) {
            sql.append(" AND (p.title LIKE ? OR p.film LIKE ?)");
            String like = "%" + escapeLike(text.trim()) + "%";
            params.add(like);
            params.add(like);
        }
        if (characters != null) {
            sql.append(" AND (SELECT COUNT(*) FROM pack_characters c2 WHERE c2.pack_id = p.id) ")
                    .append(characters >= 3 ? ">= ?" : "= ?");
            params.add(Math.min(characters, 3));
        }
        sql.append(sort == Sort.NEW
                ? " ORDER BY COALESCE(p.published_at, p.created_at) DESC, p.id DESC"
                : " ORDER BY likes DESC, COALESCE(p.published_at, p.created_at) DESC, p.id");
        return findMany(sql.toString(), params.toArray());
    }

    /** Опубликованных паков в каталоге. */
    public int countPublished() throws SQLException {
        return count("SELECT COUNT(*) FROM packs WHERE status = 'PUBLISHED'");
    }

    /** Персонажи пака по порядку, с числом реплик каждого. */
    public List<PackCharacter> findCharacters(int packId) throws SQLException {
        String sql = "SELECT c.id, c.pack_id, c.name, c.color, c.sort_order, "
                + "(SELECT COUNT(*) FROM pack_lines n WHERE n.character_id = c.id) AS line_count "
                + "FROM pack_characters c WHERE c.pack_id = ? ORDER BY c.sort_order, c.id";
        List<PackCharacter> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, packId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    PackCharacter ch = new PackCharacter(rs.getString("name"), rs.getString("color"));
                    ch.setId(rs.getInt("id"));
                    ch.setPackId(rs.getInt("pack_id"));
                    ch.setSortOrder(rs.getInt("sort_order"));
                    ch.setLineCount(rs.getInt("line_count"));
                    result.add(ch);
                }
            }
        }
        return result;
    }

    /** Реплики пака по порядку, с именем и цветом персонажа (JOIN с pack_characters). */
    public List<PackLine> findLines(int packId) throws SQLException {
        String sql = "SELECT n.id, n.pack_id, n.character_id, n.start_time, n.end_time, n.text, n.line_order, "
                + "c.name, c.color FROM pack_lines n JOIN pack_characters c ON c.id = n.character_id "
                + "WHERE n.pack_id = ? ORDER BY n.line_order";
        List<PackLine> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, packId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    PackLine line = new PackLine(rs.getInt("character_id"), rs.getDouble("start_time"),
                            rs.getDouble("end_time"), rs.getString("text"));
                    line.setId(rs.getInt("id"));
                    line.setPackId(rs.getInt("pack_id"));
                    line.setLineOrder(rs.getInt("line_order"));
                    line.setCharacter(rs.getString("name"));
                    line.setColor(rs.getString("color"));
                    result.add(line);
                }
            }
        }
        return result;
    }

    // ======================== UPDATE ========================

    /**
     * Заменяет разметку пака (персонажей и реплики) в одной транзакции — так работает автосохранение редактора.
     * Как в createWithContent, у реплик в characterId — номер персонажа в списке characters (с 0).
     * Менять разметку можно только у черновика: у опубликованного пака могут быть раунды с дублями этих реплик.
     * @return false — пака нет или он уже не черновик
     */
    public boolean replaceMarkup(int packId, List<PackCharacter> characters, List<PackLine> lines) throws SQLException {
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT status FROM packs WHERE id = ? FOR UPDATE")) {   // блокировка: два сохранения не смешаются
                    ps.setInt(1, packId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next() || !Pack.Status.DRAFT.name().equals(rs.getString(1))) {
                            con.rollback();
                            return false;
                        }
                    }
                }
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM pack_characters WHERE pack_id = ?")) {
                    ps.setInt(1, packId);
                    ps.executeUpdate();   // реплики удалятся каскадно
                }
                List<Integer> ids = new ArrayList<>();
                int order = 1;
                for (PackCharacter ch : characters) {
                    ch.setPackId(packId);
                    ch.setSortOrder(order++);
                    ids.add(insertCharacter(con, ch));
                }
                order = 1;
                for (PackLine line : lines) {
                    line.setPackId(packId);
                    line.setCharacterId(ids.get(line.getCharacterId()));
                    line.setLineOrder(order++);
                    insertLine(con, line);
                }
                con.commit();
                return true;
            } catch (SQLException | RuntimeException e) {
                con.rollback();
                throw e;
            }
        }
    }

    /** Публикация черновика: автор подтвердил права на видео, пак появляется в каталоге. */
    public boolean publish(int packId) throws SQLException {
        return update("UPDATE packs SET status = 'PUBLISHED', rights_confirmed = TRUE, published_at = NOW() "
                + "WHERE id = ? AND status = 'DRAFT'", packId) == 1;
    }

    /** Публикация, возврат в черновик или скрытие администратором. */
    public boolean updateStatus(int packId, Pack.Status status) throws SQLException {
        return update("UPDATE packs SET status = ? WHERE id = ?", status.name(), packId) == 1;
    }

    // ======================== Подписки, лайки, жалобы ========================

    /** Подписаться или отписаться. @return true — теперь игрок подписан */
    public boolean toggleSubscription(int userId, int packId) throws SQLException {
        return toggle("pack_subscriptions", userId, packId);
    }

    /** Поставить или снять лайк. @return true — лайк стоит */
    public boolean toggleLike(int userId, int packId) throws SQLException {
        return toggle("pack_likes", userId, packId);
    }

    /** Жалоба на пак. @return false — этот игрок уже жаловался на пак (одна жалоба от игрока) */
    public boolean report(int packId, int userId, ReportReason reason, String comment) throws SQLException {
        try {
            return update("INSERT INTO pack_reports (pack_id, user_id, reason, comment) VALUES (?, ?, ?, ?)",
                    packId, userId, reason.name(), comment) == 1;
        } catch (SQLIntegrityConstraintViolationException e) {
            return false;
        }
    }

    public int countReports(int packId) throws SQLException {
        return count("SELECT COUNT(*) FROM pack_reports WHERE pack_id = ?", packId);
    }

    // ======================== Модерация (день 20) ========================

    /** Скрыть опубликованный пак: он пропадает из каталога, автор видит причину. @return false — пак не в каталоге */
    public boolean hide(int packId, String reason) throws SQLException {
        return update("UPDATE packs SET status = 'HIDDEN', hidden_reason = ? WHERE id = ? AND status = 'PUBLISHED'", reason, packId) == 1;
    }

    /** Вернуть скрытый пак в каталог. */
    public boolean restore(int packId) throws SQLException {
        return update("UPDATE packs SET status = 'PUBLISHED', hidden_reason = NULL WHERE id = ? AND status = 'HIDDEN'", packId) == 1;
    }

    /**
     * Закрыть новые жалобы на пак: RESOLVED — пак скрыт, REJECTED — нарушения нет.
     * @return кто жаловался (им уйдёт уведомление о решении)
     */
    public List<Integer> closeReports(int packId, String status) throws SQLException {
        List<Integer> reporters = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT user_id FROM pack_reports WHERE pack_id = ? AND status = 'NEW'")) {
            ps.setInt(1, packId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) reporters.add(rs.getInt(1));
            }
        }
        update("UPDATE pack_reports SET status = ?, resolved_at = NOW() WHERE pack_id = ? AND status = 'NEW'", status, packId);
        return reporters;
    }

    /**
     * Очередь модерации: паки с новыми жалобами (больше жалоб — выше) и скрытые паки.
     * Каждый элемент — карта: id, title, film, author, status, hiddenReason, reports (список: user, reason, comment, time).
     */
    public List<Map<String, Object>> moderationQueue() throws SQLException {
        Map<Integer, Map<String, Object>> packs = new LinkedHashMap<>();
        String sql = "SELECT p.id, p.title, p.film, p.status, p.hidden_reason, a.username AS author, "
                + "r.reason, r.comment, r.created_at, u.username AS reporter, "
                + "(SELECT COUNT(*) FROM pack_reports x WHERE x.pack_id = p.id AND x.status = 'NEW') AS fresh "
                + "FROM packs p JOIN users a ON a.id = p.author_id "
                + "LEFT JOIN pack_reports r ON r.pack_id = p.id AND r.status = 'NEW' LEFT JOIN users u ON u.id = r.user_id "
                + "WHERE p.status = 'HIDDEN' OR EXISTS (SELECT 1 FROM pack_reports y WHERE y.pack_id = p.id AND y.status = 'NEW') "
                + "ORDER BY fresh DESC, p.status, p.id, r.id";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> pack = packs.get(rs.getInt("id"));
                if (pack == null) {
                    pack = new LinkedHashMap<>();
                    pack.put("id", rs.getInt("id"));
                    pack.put("title", rs.getString("title"));
                    pack.put("film", rs.getString("film"));
                    pack.put("author", rs.getString("author"));
                    pack.put("status", rs.getString("status"));
                    pack.put("hiddenReason", rs.getString("hidden_reason"));
                    pack.put("reports", new ArrayList<Map<String, Object>>());
                    packs.put(rs.getInt("id"), pack);
                }
                if (rs.getString("reason") != null) {
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("user", rs.getString("reporter"));
                    r.put("reason", ReportReason.valueOf(rs.getString("reason")).getTitle());
                    r.put("comment", rs.getString("comment"));
                    Timestamp t = rs.getTimestamp("created_at");
                    r.put("time", t == null ? "" : t.toLocalDateTime().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")));
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> list = (List<Map<String, Object>>) pack.get("reports");
                    list.add(r);
                }
            }
        }
        return new ArrayList<>(packs.values());
    }

    // ======================== DELETE ========================

    /** Удаляет пак: персонажи, реплики, раунды с дублями и голосами, подписки, лайки и жалобы удалятся каскадно. */
    public boolean delete(int packId) throws SQLException {
        return update("DELETE FROM packs WHERE id = ?", packId) == 1;
    }

    // ======================== Вспомогательные методы ========================

    /**
     * Переключатель для таблиц-связей «игрок — пак»: если записи нет — добавить, есть — удалить.
     * Имя таблицы — только из кода этого класса, не из запроса пользователя.
     */
    private boolean toggle(String table, int userId, int packId) throws SQLException {
        if (update("DELETE FROM " + table + " WHERE user_id = ? AND pack_id = ?", userId, packId) == 1) {
            return false;
        }
        update("INSERT INTO " + table + " (user_id, pack_id) VALUES (?, ?)", userId, packId);
        return true;
    }

    /** Экранирует % и _ в поиске: «100%» ищет именно «100%», а не всё подряд. */
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private int insert(Connection con, Pack pack) throws SQLException {
        String sql = "INSERT INTO packs (author_id, title, film, source_type, video_url, background_url, "
                + "clip_start, clip_end, poster_url, credit, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, pack.getAuthorId());
            ps.setString(2, pack.getTitle());
            ps.setString(3, pack.getFilm());
            ps.setString(4, pack.getSourceType().name());
            ps.setString(5, pack.getVideoUrl());
            ps.setString(6, pack.getBackgroundUrl());
            ps.setDouble(7, pack.getClipStart());
            ps.setDouble(8, pack.getClipEnd());
            ps.setString(9, pack.getOwnPosterUrl());
            ps.setString(10, pack.getCredit());
            ps.setString(11, pack.getStatus().name());
            ps.executeUpdate();
            pack.setId(generatedId(ps));
        }
        return pack.getId();
    }

    private int insertCharacter(Connection con, PackCharacter ch) throws SQLException {
        String sql = "INSERT INTO pack_characters (pack_id, name, color, sort_order) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, ch.getPackId());
            ps.setString(2, ch.getName());
            ps.setString(3, ch.getColor());
            ps.setInt(4, ch.getSortOrder());
            ps.executeUpdate();
            ch.setId(generatedId(ps));
        }
        return ch.getId();
    }

    private void insertLine(Connection con, PackLine line) throws SQLException {
        String sql = "INSERT INTO pack_lines (pack_id, character_id, start_time, end_time, text, line_order) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, line.getPackId());
            ps.setInt(2, line.getCharacterId());
            ps.setDouble(3, line.getStartTime());
            ps.setDouble(4, line.getEndTime());
            ps.setString(5, line.getText());
            ps.setInt(6, line.getLineOrder());
            ps.executeUpdate();
            line.setId(generatedId(ps));
        }
    }

    private static int generatedId(PreparedStatement ps) throws SQLException {
        try (ResultSet keys = ps.getGeneratedKeys()) {
            return keys.next() ? keys.getInt(1) : 0;
        }
    }

    private int update(String sql, Object... params) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            return ps.executeUpdate();
        }
    }

    private int count(String sql, Object... params) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<Pack> findMany(String sql, Object... params) throws SQLException {
        List<Pack> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
        }
        return result;
    }

    /** Строка результата (packs + автор + счётчики) → Pack. */
    private Pack mapRow(ResultSet rs) throws SQLException {
        Pack p = new Pack();
        p.setId(rs.getInt("id"));
        p.setAuthorId(rs.getInt("author_id"));
        p.setTitle(rs.getString("title"));
        p.setFilm(rs.getString("film"));
        p.setSourceType(Pack.SourceType.valueOf(rs.getString("source_type")));
        p.setVideoUrl(rs.getString("video_url"));
        p.setBackgroundUrl(rs.getString("background_url"));
        p.setClipStart(rs.getDouble("clip_start"));
        p.setClipEnd(rs.getDouble("clip_end"));
        p.setPosterUrl(rs.getString("poster_url"));
        p.setCredit(rs.getString("credit"));
        p.setStatus(Pack.Status.valueOf(rs.getString("status")));
        Timestamp created = rs.getTimestamp("created_at");
        p.setCreatedAt(created != null ? created.toLocalDateTime() : null);
        p.setRightsConfirmed(rs.getBoolean("rights_confirmed"));
        Timestamp published = rs.getTimestamp("published_at");
        p.setPublishedAt(published != null ? published.toLocalDateTime() : null);
        p.setHiddenReason(rs.getString("hidden_reason"));
        p.setAuthorUsername(rs.getString("author_username"));
        p.setLikes(rs.getInt("likes"));
        p.setCharacterCount(rs.getInt("character_count"));
        p.setLineCount(rs.getInt("line_count"));
        p.setSubscribed(rs.getBoolean("subscribed"));
        p.setLiked(rs.getBoolean("liked"));
        return p;
    }
}
