-- =====================================================
-- День 19: сведение и экспорт озвучки.
-- Таблица exports (есть с 1-го дня) становится хранилищем готовых файлов игры: кто сохранил, из какого раунда,
-- чья версия (параллельный режим), формат WAV / MP3 / WEBM и тип AUDIO / VIDEO, ключ ссылки «Поделиться»,
-- показ в галерее. Лайки озвучек — новая таблица export_likes (галерея лучших озвучек недели на главной).
-- Архивы дня 1 (без раунда) остаются как были: в списках файлов и в лимите 20 файлов они не участвуют.
-- Для базы, развёрнутой раньше (данные сохраняются). На новом компьютере достаточно setup.sql.
-- Запускать в MySQL Workbench под root один раз.
-- =====================================================
USE voicelab_db;

ALTER TABLE exports
    ADD COLUMN user_id     INT NULL AFTER room_id,                                   -- Кто сохранил файл
    ADD COLUMN round_id    INT NULL AFTER user_id,                                   -- Раунд, из которого озвучка
    ADD COLUMN version_of  INT NULL AFTER round_id,                                  -- Чья версия (параллельный режим); NULL — общая озвучка
    MODIFY COLUMN file_format ENUM('MP3', 'WAV', 'WEBM') NOT NULL,                   -- Формат файла
    ADD COLUMN kind        ENUM('AUDIO', 'VIDEO') NOT NULL DEFAULT 'AUDIO' AFTER file_format, -- Только звук или видео со звуком
    ADD COLUMN file_size   INT UNSIGNED NULL AFTER kind,                             -- Размер файла, байт
    ADD COLUMN duration_ms INT UNSIGNED NULL AFTER file_size,                        -- Длительность, мс
    ADD COLUMN share_key   CHAR(24) NULL UNIQUE AFTER duration_ms,                   -- Ключ ссылки «Поделиться» (открывается без входа)
    ADD COLUMN is_public   BOOLEAN NOT NULL DEFAULT FALSE AFTER share_key,           -- Показывать в галерее на главной
    ADD FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    ADD FOREIGN KEY (round_id) REFERENCES rounds(id) ON DELETE CASCADE,
    ADD FOREIGN KEY (version_of) REFERENCES users(id) ON DELETE CASCADE;

-- Архивы дня 1 принадлежат владельцу комнаты
UPDATE exports e JOIN rooms r ON r.id = e.room_id SET e.user_id = r.owner_id WHERE e.user_id IS NULL;

CREATE TABLE IF NOT EXISTS export_likes (
    user_id    INT NOT NULL,                                -- Кто поставил лайк
    export_id  INT NOT NULL,                                -- Озвучка
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата лайка
    PRIMARY KEY (user_id, export_id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (export_id) REFERENCES exports(id) ON DELETE CASCADE
);
