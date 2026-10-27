package com.voicelab.models;

import com.voicelab.util.Ru;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Готовая озвучка (таблица exports, день 19): файл WAV, MP3 или WebM, сведённый в браузере из сцены пака и дублей раунда.
 * В режиме «По ролям» это общая озвучка (versionOf = null), в параллельном — версия одного игрока (versionOf = его ID).
 * Файл видит владелец, участники раунда и администратор; всем вошедшим — если владелец показал его в галерее;
 * всем без входа — по ссылке «Поделиться» со случайным ключом (shareKey).
 */
public class Export {

    /** Формат файла: расширение и MIME-тип. */
    public enum Format {
        WAV("wav", "audio/wav"), MP3("mp3", "audio/mpeg"), WEBM("webm", "video/webm");

        public final String extension;
        public final String mime;

        Format(String extension, String mime) {
            this.extension = extension;
            this.mime = mime;
        }
    }

    /** Только звук (WAV, MP3) или видео со звуком (WebM). */
    public enum Kind {
        AUDIO, VIDEO
    }

    /** Сколько файлов может хранить один пользователь. */
    public static final int LIMIT_PER_USER = 20;

    private int id;
    private int roomId;
    private int userId;
    private Integer roundId;
    private Integer versionOf;
    private String fileUrl;
    private Format format;
    private Kind kind = Kind.AUDIO;
    private long fileSize;
    private int durationMs;
    private String shareKey;
    private boolean publicInGallery;
    private LocalDateTime createdAt;

    // ===== Из связанных таблиц (для страницы просмотра и галереи) =====
    private int packId;
    private String packTitle;
    private String thumbnailUrl;
    private String ownerName;
    private String versionName;
    private int likes;
    private boolean liked;

    public Export() {
    }

    public boolean isVideo() { return kind == Kind.VIDEO; }
    public boolean isJoint() { return versionOf == null; }
    public boolean isOwnedBy(User user) { return user != null && user.getId() == userId; }

    /** Имя файла для скачивания: латиница и цифры, без пользовательского текста. */
    public String getDownloadName() { return "voicelab-dub-" + id + "." + format.extension; }

    /** Размер для людей: «3,7 МБ» или «470 КБ». */
    public String getSizeText() {
        return fileSize >= 1024 * 1024 ? String.format(Locale.ROOT, "%.1f МБ", fileSize / 1048576.0).replace('.', ',')
                : Math.max(1, Math.round(fileSize / 1024.0)) + " КБ";
    }

    /** Длительность «м:сс». */
    public String getDurationText() {
        int sec = Math.round(durationMs / 1000f);
        return String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
    }

    public String getLikesText() { return Ru.plural(likes, "лайк", "лайка", "лайков"); }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getRoomId() { return roomId; }
    public void setRoomId(int roomId) { this.roomId = roomId; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public Integer getRoundId() { return roundId; }
    public void setRoundId(Integer roundId) { this.roundId = roundId; }

    public Integer getVersionOf() { return versionOf; }
    public void setVersionOf(Integer versionOf) { this.versionOf = versionOf; }

    public String getFileUrl() { return fileUrl; }
    public void setFileUrl(String fileUrl) { this.fileUrl = fileUrl; }

    public Format getFormat() { return format; }
    public void setFormat(Format format) { this.format = format; }

    public Kind getKind() { return kind; }
    public void setKind(Kind kind) { this.kind = kind; }

    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }

    public int getDurationMs() { return durationMs; }
    public void setDurationMs(int durationMs) { this.durationMs = durationMs; }

    public String getShareKey() { return shareKey; }
    public void setShareKey(String shareKey) { this.shareKey = shareKey; }

    public boolean isPublicInGallery() { return publicInGallery; }
    public void setPublicInGallery(boolean publicInGallery) { this.publicInGallery = publicInGallery; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public int getPackId() { return packId; }
    public void setPackId(int packId) { this.packId = packId; }

    public String getPackTitle() { return packTitle; }
    public void setPackTitle(String packTitle) { this.packTitle = packTitle; }

    public String getThumbnailUrl() { return thumbnailUrl; }
    public void setThumbnailUrl(String thumbnailUrl) { this.thumbnailUrl = thumbnailUrl; }

    public String getOwnerName() { return ownerName; }
    public void setOwnerName(String ownerName) { this.ownerName = ownerName; }

    public String getVersionName() { return versionName; }
    public void setVersionName(String versionName) { this.versionName = versionName; }

    public int getLikes() { return likes; }
    public void setLikes(int likes) { this.likes = likes; }

    public boolean isLiked() { return liked; }
    public void setLiked(boolean liked) { this.liked = liked; }
}
