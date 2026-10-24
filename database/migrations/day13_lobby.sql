-- =====================================================
-- День 13: лобби — число раундов игры (ведущий выбирает от 1 до 10).
-- Для базы, развёрнутой раньше (данные сохраняются). На новом компьютере достаточно setup.sql.
-- Запускать в MySQL Workbench под root один раз.
-- =====================================================
USE voicelab_db;

ALTER TABLE rooms
    ADD COLUMN round_count TINYINT NOT NULL DEFAULT 3 AFTER streamer_mode,
    ADD CHECK (round_count BETWEEN 1 AND 10);
