-- =====================================================
-- День 12: публикация пака — отметка о правах на видео и дата публикации.
-- Для базы, развёрнутой раньше (данные сохраняются). На новом компьютере достаточно setup.sql.
-- Запускать в MySQL Workbench под root один раз.
-- =====================================================
USE voicelab_db;

ALTER TABLE packs
    ADD COLUMN rights_confirmed BOOLEAN NOT NULL DEFAULT FALSE AFTER created_at,
    ADD COLUMN published_at     DATETIME NULL AFTER rights_confirmed;

-- Уже опубликованные паки (тестовые — по фильмам Blender Studio, лицензия CC BY)
UPDATE packs SET rights_confirmed = TRUE, published_at = created_at WHERE status = 'PUBLISHED';
