-- =====================================================
-- День 8: профиль игрока — аватар, цвет и описание «о себе»
-- (описание заменяет голосовые теги, старые теги сохраняются как текст описания).
-- Для базы, развёрнутой раньше (данные сохраняются).
-- На новом компьютере достаточно setup.sql — там эти столбцы уже есть.
-- Запускать в MySQL Workbench под root один раз.
-- =====================================================
USE voicelab_db;

ALTER TABLE users
    CHANGE COLUMN voice_tags bio   VARCHAR(300) NULL,
    ADD COLUMN avatar       VARCHAR(20) NOT NULL DEFAULT 'mic'     AFTER created_at,
    ADD COLUMN player_color CHAR(7)     NOT NULL DEFAULT '#5b9dff' AFTER avatar;

UPDATE users SET avatar = 'bolt',       player_color = '#4dd4e8' WHERE username = 'Admin_Yuhnik';
UPDATE users SET avatar = 'headphones', player_color = '#5b9dff',
                 bio = 'Баритон. Люблю драматические сцены и злодеев' WHERE username = 'VoiceMaster';
UPDATE users SET avatar = 'star',       player_color = '#5ee6a8',
                 bio = 'Пока смотрю, скоро начну озвучивать'          WHERE username = 'Viewer_01';
