-- =====================================================
-- День 15: запись реплик — задержка микрофона игрока и смещение начала дубля.
-- Для базы, развёрнутой раньше (данные сохраняются). На новом компьютере достаточно setup.sql.
-- Запускать в MySQL Workbench под root один раз.
-- =====================================================
USE voicelab_db;

-- Задержка микрофона по калибровке хлопком (учитывается при сведении дублей)
ALTER TABLE users
    ADD COLUMN latency_ms SMALLINT NULL AFTER player_color,
    ADD CHECK (latency_ms BETWEEN 0 AND 1000);

-- Запись начинается чуть раньше реплики: сколько миллисекунд дубля идёт до её начала
ALTER TABLE takes
    ADD COLUMN offset_ms SMALLINT UNSIGNED NOT NULL DEFAULT 0 AFTER duration_ms;
