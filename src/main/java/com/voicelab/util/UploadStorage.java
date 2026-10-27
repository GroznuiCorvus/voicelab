package com.voicelab.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Хранилище загруженных файлов (день 11): видео паков, превью-кадры и фоновые дорожки; дубли (день 15) и готовые озвучки (день 19).
 * Файлы лежат вне war-архива — иначе они пропадали бы при каждом развёртывании.
 * Папка задаётся в conf/voicelab.properties сервера Tomcat (uploads.dir=...), как настройки почты;
 * по умолчанию — {@code <Tomcat>/voicelab-uploads}. Имя файла — случайный UUID, имя с компьютера игрока не используется.
 * Адрес файла в приложении: /media/{вид}/{uuid}.{расширение}, его отдаёт MediaServlet.
 */
public final class UploadStorage {

    private static final Logger LOG = Logger.getLogger(UploadStorage.class.getName());
    private static final String CONFIG_FILE = "voicelab.properties";

    /** Вид файла: папка, допустимые расширения и предельный размер. */
    public enum Kind {
        VIDEO("video", 100L * 1024 * 1024, "mp4", "webm"),
        POSTER("poster", 5L * 1024 * 1024, "png", "jpg"),
        AUDIO("audio", 20L * 1024 * 1024, "mp3", "wav"),
        TAKE("take", 5L * 1024 * 1024, "webm"),      // дубль реплики из студии записи (день 15)
        EXPORT("export", 60L * 1024 * 1024, "wav", "mp3", "webm");   // готовая озвучка (день 19): отдаёт ExportController с проверкой прав

        public final String folder;
        public final long maxBytes;
        private final String[] extensions;

        Kind(String folder, long maxBytes, String... extensions) {
            this.folder = folder;
            this.maxBytes = maxBytes;
            this.extensions = extensions;
        }

        public boolean allows(String ext) {
            for (String e : extensions) {
                if (e.equals(ext)) return true;
            }
            return false;
        }

        public String extensionsText() {
            return String.join(", ", extensions).toUpperCase(Locale.ROOT);
        }

        public long maxMegabytes() {
            return maxBytes / (1024 * 1024);
        }
    }

    /** Адрес загруженного файла: /media/video/1b4e28ba-2fa1-11d2-883f-0016d3cca427.mp4 */
    private static final Pattern URL = Pattern.compile(
            "^/media/(video|poster|audio|take|export)/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\\.(mp4|webm|png|jpg|mp3|wav)$");

    private static volatile Path root;

    private UploadStorage() {
    }

    /** Папка загрузок (создаётся при первом обращении). */
    public static Path root() throws IOException {
        if (root == null) {
            Path dir = configuredRoot();
            Files.createDirectories(dir);
            root = dir;
            LOG.info("[VoiceLab] Папка загрузок: " + dir);
        }
        return root;
    }

    /** Сохраняет поток под новым именем. @return адрес файла в приложении, например /media/video/uuid.mp4 */
    public static String save(Kind kind, String ext, InputStream data) throws IOException {
        Path dir = root().resolve(kind.folder);
        Files.createDirectories(dir);
        String name = UUID.randomUUID() + "." + ext;
        Files.copy(data, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        return "/media/" + kind.folder + "/" + name;
    }

    /**
     * Файл по адресу /media/...; пустой Optional — адрес не наш (чужая папка, «..», не UUID) или файла нет.
     * Поэтому через MediaServlet нельзя прочитать ничего, кроме загруженных файлов.
     */
    public static Optional<Path> resolve(String url) throws IOException {
        if (url == null) return Optional.empty();
        Matcher m = URL.matcher(url);
        if (!m.matches() || !folderAllows(m.group(1), m.group(3))) {
            return Optional.empty();
        }
        Path file = root().resolve(m.group(1)).resolve(m.group(2) + "." + m.group(3));
        return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
    }

    /** Это адрес загруженного файла (а не ссылка YouTube или чужой сайт). */
    public static boolean isUploadUrl(String url) {
        return url != null && URL.matcher(url).matches();
    }

    /** Удаляет загруженный файл; адреса не из хранилища пропускаются. @return true — файл удалён */
    public static boolean delete(String url) throws IOException {
        Optional<Path> file = resolve(url);
        return file.isPresent() && Files.deleteIfExists(file.get());
    }

    private static boolean folderAllows(String folder, String ext) {
        for (Kind k : Kind.values()) {
            if (k.folder.equals(folder)) return k.allows(ext);
        }
        return false;
    }

    private static Path configuredRoot() {
        String base = System.getProperty("catalina.base", System.getProperty("java.io.tmpdir"));
        Path file = Paths.get(base, "conf", CONFIG_FILE);
        if (Files.exists(file)) {
            Properties p = new Properties();
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(reader);
                String dir = p.getProperty("uploads.dir");
                if (dir != null && !dir.trim().isEmpty()) {
                    return Paths.get(dir.trim()).toAbsolutePath().normalize();
                }
            } catch (IOException e) {
                LOG.warning("[VoiceLab] Не удалось прочитать " + file + ": " + e);
            }
        }
        return Paths.get(base, "voicelab-uploads").toAbsolutePath().normalize();
    }
}
