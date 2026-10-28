package com.voicelab.models;

import com.voicelab.util.Ru;
import com.voicelab.util.VideoLinkUtil;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Модель пака — сцены из видео с размеченными репликами (день 10).
 * Соответствует таблице packs; персонажи и реплики — таблицы pack_characters и pack_lines.
 * Геттеры совпадают с демонстрационным паком дня 9, поэтому страницы dashboard.jsp и pack.jsp не изменились.
 */
public class Pack {

    /** Источник видео (столбец source_type). */
    public enum SourceType {
        LOCAL,    // файл, загруженный в папку uploads (день 11)
        YOUTUBE,  // ролик YouTube: в video_url хранится ID ролика
        VK,       // VK Видео: в video_url — «oid_id» или «oid_id_hash» (VideoLinkUtil)
        RUTUBE    // Rutube: в video_url — ID ролика или «ID:ключ» для закрытого
    }

    /** Статус пака (столбец status). */
    public enum Status {
        DRAFT,      // черновик — виден только автору
        PUBLISHED,  // в каталоге
        HIDDEN      // скрыт администратором после жалобы
    }

    /** Самый длинный фрагмент сцены, сек (как CHECK в таблице packs). */
    public static final int MAX_CLIP_SEC = 120;

    private int id;
    private int authorId;
    private String title;
    private String film;
    private SourceType sourceType = SourceType.YOUTUBE;
    private String videoUrl;
    private String backgroundUrl;
    private double clipStart;
    private double clipEnd;
    private String posterUrl;
    private String credit;
    private Status status = Status.DRAFT;
    private LocalDateTime createdAt;
    private boolean rightsConfirmed;      // автор подтвердил права на видео (день 12)
    private LocalDateTime publishedAt;    // когда пак попал в каталог
    private String hiddenReason;          // почему модератор скрыл пак (день 20)

    // Не хранится в packs — подставляется запросом PackDAO (JOIN и подзапросы)
    private String authorUsername;
    private int likes;
    private int characterCount;
    private int lineCount;
    private boolean subscribed;
    private boolean liked;
    private int dubRoundId;      // вкладка «Мои озвучки»: раунд с сохранённой озвучкой этого пака (день 18)
    private List<PackCharacter> characters = new ArrayList<>();
    private List<PackLine> lines = new ArrayList<>();

    public Pack() {
    }

    /** Новый пак из ролика YouTube: фрагмент с clipStart по clipEnd секунду. */
    public Pack(int authorId, String title, String film, String youtubeId, double clipStart, double clipEnd) {
        this.authorId = authorId;
        this.title = title;
        this.film = film;
        this.sourceType = SourceType.YOUTUBE;
        this.videoUrl = youtubeId;
        this.clipStart = clipStart;
        this.clipEnd = clipEnd;
    }

    // ---------- Проверки ----------

    public boolean isYoutube() { return sourceType == SourceType.YOUTUBE; }
    /** Ролик встраивается плеером сервиса (YouTube, VK Видео, Rutube), а не лежит файлом у нас. */
    public boolean isEmbed() { return sourceType != SourceType.LOCAL; }
    /** Название сервиса ролика для подписей: «YouTube», «VK Видео», «Rutube». */
    public String getSourceTitle() { return VideoLinkUtil.title(sourceType); }
    public boolean isDraft() { return status == Status.DRAFT; }
    public boolean isPublished() { return status == Status.PUBLISHED; }

    /** Изменять пак может только автор или администратор (как комнаты в дне 6). */
    public boolean canBeEditedBy(User user) {
        return user != null && !user.isGuest() && (user.isAdmin() || user.getId() == authorId);
    }

    /** «Новый» — опубликован (или создан, если ещё не опубликован) за последние 7 дней. */
    public boolean isFresh() {
        LocalDateTime when = publishedAt != null ? publishedAt : createdAt;
        return when != null && when.isAfter(LocalDateTime.now().minusDays(7));
    }

    /** Длина фрагмента в секундах — предел для тайм-кодов реплик (они отсчитываются от начала фрагмента). */
    public double getClipLength() { return Math.round((clipEnd - clipStart) * 1000) / 1000.0; }

    // ---------- Для страниц ----------

    public int getStartSec() { return (int) Math.floor(clipStart); }
    public int getEndSec() { return (int) Math.ceil(clipEnd); }
    public int getDurationSec() { return (int) Math.round(clipEnd - clipStart); }
    public String getDurationText() { return String.format(Locale.ROOT, "%d:%02d", getDurationSec() / 60, getDurationSec() % 60); }
    public String getLinesText() { return Ru.plural(lineCount, "реплика", "реплики", "реплик"); }
    public String getCharactersText() { return Ru.plural(characterCount, "персонаж", "персонажа", "персонажей"); }
    public String getAuthor() { return authorUsername; }
    public String getYoutubeId() { return isYoutube() ? videoUrl : null; }

    /** Начало сцены на сайте сервиса — ссылка для страницы без JavaScript. */
    public String getWatchUrl() {
        return isEmbed() ? VideoLinkUtil.watchUrl(sourceType, videoUrl, getStartSec()) : videoUrl;
    }

    /** Встроенный плеер сервиса (YouTube — без cookie), только фрагмент сцены. */
    public String getEmbedUrl() {
        return isEmbed() ? VideoLinkUtil.embedUrl(sourceType, videoUrl, getStartSec(), getEndSec()) : null;
    }

    /** Заглушка вместо кадра, если у ролика VK нет превью (его не получить без ключа API VK). */
    public static final String NO_POSTER = "/img/no-poster.svg";

    /** Крупный кадр для плеера: свой превью-кадр, превью ролика YouTube или заглушка. */
    public String getPosterUrl() {
        if (posterUrl != null) return posterUrl;
        if (isYoutube()) return "https://i.ytimg.com/vi/" + videoUrl + "/hqdefault.jpg";
        return isEmbed() ? NO_POSTER : null;
    }

    /** Маленькое превью для карточки каталога. */
    public String getThumbnailUrl() {
        return isYoutube() && posterUrl == null ? "https://i.ytimg.com/vi/" + videoUrl + "/mqdefault.jpg" : getPosterUrl();
    }

    // ---------- Геттеры и сеттеры ----------

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getAuthorId() { return authorId; }
    public void setAuthorId(int authorId) { this.authorId = authorId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getFilm() { return film; }
    public void setFilm(String film) { this.film = film; }

    public SourceType getSourceType() { return sourceType; }
    public void setSourceType(SourceType sourceType) { this.sourceType = sourceType; }

    public String getVideoUrl() { return videoUrl; }
    public void setVideoUrl(String videoUrl) { this.videoUrl = videoUrl; }

    public String getBackgroundUrl() { return backgroundUrl; }
    public void setBackgroundUrl(String backgroundUrl) { this.backgroundUrl = backgroundUrl; }

    public double getClipStart() { return clipStart; }
    public void setClipStart(double clipStart) { this.clipStart = clipStart; }

    public double getClipEnd() { return clipEnd; }
    public void setClipEnd(double clipEnd) { this.clipEnd = clipEnd; }

    public void setPosterUrl(String posterUrl) { this.posterUrl = posterUrl; }
    /** Сохранённый превью-кадр без подстановки превью YouTube (для записи в базу). */
    public String getOwnPosterUrl() { return posterUrl; }

    public String getCredit() { return credit; }
    public void setCredit(String credit) { this.credit = credit; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public boolean isRightsConfirmed() { return rightsConfirmed; }
    public void setRightsConfirmed(boolean rightsConfirmed) { this.rightsConfirmed = rightsConfirmed; }

    public LocalDateTime getPublishedAt() { return publishedAt; }

    public String getHiddenReason() { return hiddenReason; }
    public void setHiddenReason(String hiddenReason) { this.hiddenReason = hiddenReason; }
    public boolean isHidden() { return status == Status.HIDDEN; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }

    public String getAuthorUsername() { return authorUsername; }
    public void setAuthorUsername(String authorUsername) { this.authorUsername = authorUsername; }

    public int getLikes() { return likes; }
    public void setLikes(int likes) { this.likes = likes; }

    public int getCharacterCount() { return characterCount; }
    public void setCharacterCount(int characterCount) { this.characterCount = characterCount; }

    public int getLineCount() { return lineCount; }
    public void setLineCount(int lineCount) { this.lineCount = lineCount; }

    public boolean isSubscribed() { return subscribed; }
    public void setSubscribed(boolean subscribed) { this.subscribed = subscribed; }

    public boolean isLiked() { return liked; }
    public void setLiked(boolean liked) { this.liked = liked; }

    public int getDubRoundId() { return dubRoundId; }
    public void setDubRoundId(int dubRoundId) { this.dubRoundId = dubRoundId; }

    /** Куда ведёт карточка: страница пака или итоги раунда с сохранённой озвучкой. */
    public String getLink() { return dubRoundId > 0 ? "/results/" + dubRoundId : "/packs/" + id; }

    public List<PackCharacter> getCharacters() { return characters; }
    public void setCharacters(List<PackCharacter> characters) { this.characters = characters; }

    public List<PackLine> getLines() { return lines; }
    public void setLines(List<PackLine> lines) { this.lines = lines; }

    @Override
    public String toString() {
        return "Pack{id=" + id + ", title='" + title + "', film='" + film + "', source=" + sourceType
                + ", clip=" + clipStart + "–" + clipEnd + ", status=" + status + ", author='" + authorUsername + "'}";
    }
}
