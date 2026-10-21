-- =====================================================
-- База данных VoiceLab (структура по таблицам 1.1–1.6)
-- Запускать в MySQL Workbench под root.
-- ВНИМАНИЕ: скрипт пересоздаёт базу — все данные удаляются.
-- =====================================================

-- 1. Создание и выбор базы данных
DROP DATABASE IF EXISTS voicelab_db;
CREATE DATABASE voicelab_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE voicelab_db;

-- 2. Таблица 1.1 «Пользователи» (users)
CREATE TABLE users (
    id            INT AUTO_INCREMENT PRIMARY KEY,           -- ID-пользователя
    username      VARCHAR(50)  NOT NULL UNIQUE,             -- Логин
    email         VARCHAR(100) NOT NULL UNIQUE,             -- Эл. почта
    password_hash VARCHAR(255) NOT NULL,                    -- Пароль (хэш PBKDF2)
    role_type     ENUM('ADMIN', 'MAIN_USER', 'GUEST') NOT NULL DEFAULT 'GUEST', -- Роль
    bio           VARCHAR(300) NULL,                        -- Описание «о себе»
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата создания
    avatar        VARCHAR(20)  NOT NULL DEFAULT 'mic',      -- Аватар: ключ иконки (день 8)
    player_color  CHAR(7)      NOT NULL DEFAULT '#5b9dff'   -- Цвет игрока в студии (день 8)
);

-- 3. Таблица 1.2 «Комнаты» (rooms)
CREATE TABLE rooms (
    id           INT AUTO_INCREMENT PRIMARY KEY,            -- ID комнаты
    title        VARCHAR(100) NOT NULL,                     -- Название
    description  TEXT NULL,                                 -- Описание
    privacy_type ENUM('PUBLIC', 'PRIVATE') NOT NULL DEFAULT 'PUBLIC', -- Тип приватности
    owner_id     INT NOT NULL,                              -- ID-владельца
    status       ENUM('ACTIVE', 'FINISHED', 'DELETED') NOT NULL DEFAULT 'ACTIVE', -- Статус
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата создания
    FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 4. Таблица 1.3 «Медиаконтент» (media_content)
CREATE TABLE media_content (
    id          INT AUTO_INCREMENT PRIMARY KEY,             -- ID-медиа
    room_id     INT NOT NULL,                               -- ID-комнаты
    source_type ENUM('LOCAL', 'YOUTUBE') NOT NULL,          -- Тип источника
    media_url   VARCHAR(500) NOT NULL,                      -- Ссылка на медиа
    duration    INT UNSIGNED NULL,                          -- Длительность, сек
    FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE
);

-- 5. Таблица 1.4 «Назначение ролей» (role_assignments)
CREATE TABLE role_assignments (
    id             INT AUTO_INCREMENT PRIMARY KEY,          -- ID-назначения
    media_id       INT NOT NULL,                            -- ID-медиа
    character_name VARCHAR(100) NOT NULL,                   -- Имя персонажа
    start_time     DECIMAL(10,3) NOT NULL,                  -- Тайм-код начала, сек
    end_time       DECIMAL(10,3) NOT NULL,                  -- Тайм-код окончания, сек
    actor_id       INT NULL,                                -- ID-актера
    FOREIGN KEY (media_id) REFERENCES media_content(id) ON DELETE CASCADE,
    FOREIGN KEY (actor_id) REFERENCES users(id) ON DELETE SET NULL,
    CHECK (end_time > start_time)
);

-- 6. Таблица 1.5 «Календарь событий» (event_calendar)
CREATE TABLE event_calendar (
    id                INT AUTO_INCREMENT PRIMARY KEY,       -- ID-события
    room_id           INT NOT NULL,                         -- ID-комнаты
    scheduled_at      DATETIME NOT NULL,                    -- Запланированная дата
    reminder_interval INT NOT NULL DEFAULT 15,              -- Интервал напоминания, мин (5, 15, 30, 1440 = 1 день)
    status            ENUM('SCHEDULED', 'COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'SCHEDULED', -- Статус
    FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE,
    CHECK (reminder_interval IN (5, 15, 30, 1440))
);

-- 7. Таблица 1.6 «Экспорт и бэкапы» (exports)
CREATE TABLE exports (
    id          INT AUTO_INCREMENT PRIMARY KEY,             -- ID-архива
    room_id     INT NOT NULL,                               -- ID-комнаты
    audio_url   VARCHAR(500) NOT NULL,                      -- Ссылка на аудио
    file_format ENUM('MP3', 'WAV') NOT NULL,                -- Формат файла
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата создания
    FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE
);

-- =====================================================
-- 8. Тестовые данные
-- Пароли захешированы PBKDF2 (формат pbkdf2$итерации$соль$хэш, как в PasswordUtil):
--   Admin_Yuhnik / admin123, VoiceMaster / user123, Viewer_01 / guest123
-- =====================================================
INSERT INTO users (username, email, password_hash, role_type, bio, avatar, player_color) VALUES
('Admin_Yuhnik', 'admin@voicelab.by', 'pbkdf2$65536$2wCQ2kFF1ryj3FvF86m8/A==$hI9b+7IUetsnm6JFQvAgb59YTjuv5x+2JlIsCGbNOMs=', 'ADMIN',     NULL,                     'bolt',       '#4dd4e8'),
('VoiceMaster',  'actor1@mail.com',   'pbkdf2$65536$6pFT90aQPvcN/mAXtNMcAw==$nRgEKgIOBnsvIN3VlHf2JchEWt9SVTGGyr5kBx1ogv0=', 'MAIN_USER', 'Баритон. Люблю драматические сцены и злодеев', 'headphones', '#5b9dff'),
('Viewer_01',    'guest@mail.com',    'pbkdf2$65536$rIy2chUcZK2ihJLtsqw11A==$u8mV7yJE0idPynWOLHPzQD0olCdbaPiwDHSP5H8no+c=', 'GUEST',     'Пока смотрю, скоро начну озвучивать', 'star',       '#5ee6a8');

INSERT INTO rooms (title, description, privacy_type, owner_id, status) VALUES
('Озвучка Аниме (Серия 1)', 'Озвучка первой серии, 3 персонажа', 'PUBLIC',  2, 'ACTIVE'),
('Дубляж трейлера фильма',  'Дубляж официального трейлера',      'PRIVATE', 2, 'FINISHED');

INSERT INTO media_content (room_id, source_type, media_url, duration) VALUES
(1, 'YOUTUBE', 'https://youtube.com/watch?v=example1', 1420),
(2, 'LOCAL',   '/uploads/video/trailer_01.mp4',        150);

INSERT INTO role_assignments (media_id, character_name, start_time, end_time, actor_id) VALUES
(1, 'Главный герой', 12.500, 18.200, 2),
(1, 'Героиня',       19.000, 24.750, 3),
(2, 'Рассказчик',     0.000, 15.000, 2);

INSERT INTO event_calendar (room_id, scheduled_at, reminder_interval, status) VALUES
(1, '2026-10-10 18:00:00', 30,   'SCHEDULED'),
(2, '2026-09-20 15:00:00', 1440, 'COMPLETED');

INSERT INTO exports (room_id, audio_url, file_format) VALUES
(2, '/exports/room_2/trailer_dub.mp3', 'MP3'),
(2, '/exports/room_2/trailer_dub.wav', 'WAV');

-- =====================================================
-- 9. Отдельный пользователь MySQL для приложения (день 3)
-- Приложение подключается не под root: только к voicelab_db.
-- =====================================================
CREATE USER IF NOT EXISTS 'voicelab'@'localhost' IDENTIFIED BY 'voicelab123';
GRANT SELECT, INSERT, UPDATE, DELETE ON voicelab_db.* TO 'voicelab'@'localhost';
FLUSH PRIVILEGES;
