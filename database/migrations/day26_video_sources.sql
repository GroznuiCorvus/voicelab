-- =====================================================
-- После плана (28.10.2026): новые источники видео пака — VK Видео и Rutube.
--   packs.source_type — к LOCAL и YOUTUBE добавлены VK и RUTUBE
--   (в video_url: VK — «oid_id» или «oid_id_hash», Rutube — ID ролика или «ID:ключ» закрытого ролика).
-- Для базы, развёрнутой раньше (данные сохраняются). На новом компьютере достаточно setup.sql.
-- Запускать в MySQL Workbench под root один раз.
-- =====================================================
USE voicelab_db;

ALTER TABLE packs
    MODIFY source_type ENUM('LOCAL', 'YOUTUBE', 'VK', 'RUTUBE') NOT NULL;
