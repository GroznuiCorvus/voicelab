-- =====================================================
-- База данных VoiceLab: таблицы 1.1–1.6 (дни 1–8), таблицы паков и игры (дни 10, 18, 19), модерация и уведомления (день 20) — всего 20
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
    player_color  CHAR(7)      NOT NULL DEFAULT '#5b9dff',  -- Цвет игрока в студии (день 8)
    latency_ms    SMALLINT     NULL,                        -- Задержка микрофона по калибровке, мс (день 15)
    blocked_until DATETIME     NULL,                        -- Заблокирован до (день 20; 9999-12-31 — навсегда, NULL — нет)
    block_reason  VARCHAR(300) NULL,                        -- Причина блокировки (день 20)
    CHECK (latency_ms BETWEEN 0 AND 1000)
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
    -- Комната — игровое лобби (день 10)
    join_code     CHAR(6)  NOT NULL UNIQUE,                 -- Код входа: 6 символов без 0, O, 1, I
    game_mode     ENUM('PARALLEL', 'CHARACTER') NOT NULL DEFAULT 'PARALLEL', -- Режим: параллельный / по ролям
    max_players   TINYINT  NOT NULL DEFAULT 8,              -- Игроков в лобби
    pack_id       INT NULL,                                 -- Выбранный пак (внешний ключ — после таблицы packs)
    streamer_mode BOOLEAN  NOT NULL DEFAULT FALSE,          -- Режим стримера: код лобби скрыт
    FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE,
    CHECK (max_players BETWEEN 2 AND 8)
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

-- 7. Таблица 1.6 «Экспорт и бэкапы» (exports); с 19-го дня — готовые файлы озвучки из раунда
CREATE TABLE exports (
    id          INT AUTO_INCREMENT PRIMARY KEY,             -- ID-архива
    room_id     INT NOT NULL,                               -- ID-комнаты
    user_id     INT NULL,                                   -- Кто сохранил файл (день 19)
    round_id    INT NULL,                                   -- Раунд, из которого озвучка (день 19; у архивов дня 1 — NULL)
    version_of  INT NULL,                                   -- Чья версия (параллельный режим); NULL — общая озвучка «По ролям»
    audio_url   VARCHAR(500) NOT NULL,                      -- Ссылка на файл
    file_format ENUM('MP3', 'WAV', 'WEBM') NOT NULL,        -- Формат файла
    kind        ENUM('AUDIO', 'VIDEO') NOT NULL DEFAULT 'AUDIO', -- Только звук или видео со звуком (день 19)
    file_size   INT UNSIGNED NULL,                          -- Размер файла, байт
    duration_ms INT UNSIGNED NULL,                          -- Длительность, мс
    share_key   CHAR(24) NULL UNIQUE,                       -- Ключ ссылки «Поделиться»: открывается без входа
    is_public   BOOLEAN NOT NULL DEFAULT FALSE,             -- Показывать в галерее на главной
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата создания
    FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (version_of) REFERENCES users(id) ON DELETE CASCADE
);

-- =====================================================
-- Паки и игра (день 10)
-- =====================================================

-- 8. Паки (packs): сцена из видео, которую озвучивают игроки
CREATE TABLE packs (
    id             INT AUTO_INCREMENT PRIMARY KEY,          -- ID пака
    author_id      INT NOT NULL,                            -- Автор
    title          VARCHAR(100) NOT NULL,                   -- Название пака
    film           VARCHAR(100) NOT NULL,                   -- Фильм или ролик, из которого сцена
    source_type    ENUM('LOCAL', 'YOUTUBE', 'VK', 'RUTUBE') NOT NULL, -- Источник видео
    video_url      VARCHAR(500) NOT NULL,                   -- ID ролика (YouTube, VK Видео, Rutube) или путь к файлу в uploads
    background_url VARCHAR(500) NULL,                       -- Фоновая дорожка без голосов (необязательно)
    clip_start     DECIMAL(8,3) NOT NULL DEFAULT 0,         -- Начало фрагмента, сек
    clip_end       DECIMAL(8,3) NOT NULL,                   -- Конец фрагмента, сек
    poster_url     VARCHAR(500) NULL,                       -- Превью-кадр (для YouTube — превью ролика)
    credit         VARCHAR(200) NULL,                       -- Правообладатель и лицензия видео
    status         ENUM('DRAFT', 'PUBLISHED', 'HIDDEN') NOT NULL DEFAULT 'DRAFT', -- Черновик / в каталоге / скрыт
    created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата создания
    rights_confirmed BOOLEAN NOT NULL DEFAULT FALSE,        -- Автор подтвердил права на видео (день 12)
    published_at   DATETIME NULL,                           -- Дата публикации в каталоге (день 12)
    hidden_reason  VARCHAR(300) NULL,                       -- Почему модератор скрыл пак (день 20)
    FOREIGN KEY (author_id) REFERENCES users(id) ON DELETE CASCADE,
    CHECK (clip_end > clip_start),
    CHECK (clip_end - clip_start <= 120)                    -- Фрагмент не длиннее 2 минут
);

ALTER TABLE rooms ADD FOREIGN KEY (pack_id) REFERENCES packs(id) ON DELETE SET NULL;

-- 9. Персонажи пака (pack_characters)
CREATE TABLE pack_characters (
    id         INT AUTO_INCREMENT PRIMARY KEY,              -- ID персонажа
    pack_id    INT NOT NULL,                                -- Пак
    name       VARCHAR(50) NOT NULL,                        -- Имя персонажа
    color      CHAR(7) NOT NULL,                            -- Цвет реплик #rrggbb
    sort_order TINYINT NOT NULL DEFAULT 0,                  -- Порядок в списке
    FOREIGN KEY (pack_id) REFERENCES packs(id) ON DELETE CASCADE,
    UNIQUE (pack_id, name)
);

-- 10. Реплики пака (pack_lines): кто, когда и что говорит
CREATE TABLE pack_lines (
    id           INT AUTO_INCREMENT PRIMARY KEY,            -- ID реплики
    pack_id      INT NOT NULL,                              -- Пак
    character_id INT NOT NULL,                              -- Персонаж
    start_time   DECIMAL(8,3) NOT NULL,                     -- Начало от начала фрагмента, сек
    end_time     DECIMAL(8,3) NOT NULL,                     -- Конец, сек
    text         VARCHAR(500) NOT NULL,                     -- Текст реплики для суфлёра
    line_order   SMALLINT NOT NULL,                         -- Порядковый номер
    FOREIGN KEY (pack_id) REFERENCES packs(id) ON DELETE CASCADE,
    FOREIGN KEY (character_id) REFERENCES pack_characters(id) ON DELETE CASCADE,
    UNIQUE (pack_id, line_order),
    CHECK (end_time > start_time)
);

-- 11. Раунды (rounds): одна игра лобби с выбранным паком
CREATE TABLE rounds (
    id            INT AUTO_INCREMENT PRIMARY KEY,           -- ID раунда
    room_id       INT NOT NULL,                             -- Лобби
    pack_id       INT NOT NULL,                             -- Пак
    game_mode     ENUM('PARALLEL', 'CHARACTER') NOT NULL,   -- Режим на момент раунда
    phase         ENUM('RECORDING', 'REVIEW', 'VOTING', 'RESULTS', 'FINISHED') NOT NULL DEFAULT 'RECORDING', -- Фаза
    phase_ends_at DATETIME NULL,                            -- Когда закончится текущая фаза
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Начало раунда
    FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE,
    FOREIGN KEY (pack_id) REFERENCES packs(id) ON DELETE CASCADE
);

-- 12. Игроки раунда (round_players): в режиме «По ролям» — с персонажем
CREATE TABLE round_players (
    round_id     INT NOT NULL,                              -- Раунд
    user_id      INT NOT NULL,                              -- Игрок
    character_id INT NULL,                                  -- Персонаж (NULL в параллельном режиме)
    score        INT NOT NULL DEFAULT 0,                    -- Очки за раунд
    PRIMARY KEY (round_id, user_id),
    FOREIGN KEY (round_id) REFERENCES rounds(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (character_id) REFERENCES pack_characters(id) ON DELETE SET NULL
);

-- 13. Дубли (takes): запись одной реплики игроком
CREATE TABLE takes (
    id          INT AUTO_INCREMENT PRIMARY KEY,             -- ID дубля
    round_id    INT NOT NULL,                               -- Раунд
    user_id     INT NOT NULL,                               -- Игрок
    line_id     INT NOT NULL,                               -- Реплика
    file_url    VARCHAR(500) NOT NULL,                      -- Файл записи
    effect      ENUM('NONE', 'CHIPMUNK', 'GIANT', 'ROBOT', 'ECHO', 'PHONE', 'RADIO') NOT NULL DEFAULT 'NONE', -- Эффект голоса (применяется при воспроизведении)
    duration_ms INT UNSIGNED NOT NULL,                      -- Длительность записи, мс
    offset_ms   SMALLINT UNSIGNED NOT NULL DEFAULT 0,       -- Сколько мс записи идёт до начала реплики (день 15)
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Время записи
    FOREIGN KEY (round_id) REFERENCES rounds(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (line_id) REFERENCES pack_lines(id) ON DELETE CASCADE,
    UNIQUE (round_id, user_id, line_id)                     -- Перезапись реплики заменяет дубль
);

-- 14. Голоса (votes): за чью версию сцены проголосовал игрок.
-- У voter_id и target_id нет ON DELETE: MySQL запрещает каскад на столбцах из CHECK,
-- голоса удаляются вместе с раундом.
CREATE TABLE votes (
    id         INT AUTO_INCREMENT PRIMARY KEY,              -- ID голоса
    round_id   INT NOT NULL,                                -- Раунд
    voter_id   INT NOT NULL,                                -- Кто голосует
    target_id  INT NOT NULL,                                -- За кого
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Время голоса
    FOREIGN KEY (round_id) REFERENCES rounds(id) ON DELETE CASCADE,
    FOREIGN KEY (voter_id) REFERENCES users(id),
    FOREIGN KEY (target_id) REFERENCES users(id),
    UNIQUE (round_id, voter_id),                            -- Один голос за раунд
    CHECK (voter_id <> target_id)                           -- За себя голосовать нельзя
);

-- 15. Подписки на паки (pack_subscriptions)
CREATE TABLE pack_subscriptions (
    user_id    INT NOT NULL,                                -- Игрок
    pack_id    INT NOT NULL,                                -- Пак
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата подписки
    PRIMARY KEY (user_id, pack_id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (pack_id) REFERENCES packs(id) ON DELETE CASCADE
);

-- 16. Лайки паков (pack_likes)
CREATE TABLE pack_likes (
    user_id    INT NOT NULL,                                -- Игрок
    pack_id    INT NOT NULL,                                -- Пак
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата лайка
    PRIMARY KEY (user_id, pack_id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (pack_id) REFERENCES packs(id) ON DELETE CASCADE
);

-- 17. Жалобы на паки (pack_reports): разбирает администратор (день 18)
CREATE TABLE pack_reports (
    id         INT AUTO_INCREMENT PRIMARY KEY,              -- ID жалобы
    pack_id    INT NOT NULL,                                -- Пак
    user_id    INT NOT NULL,                                -- Кто пожаловался
    reason     ENUM('COPYRIGHT', 'OFFENSIVE', 'BROKEN', 'OTHER') NOT NULL, -- Причина
    comment    VARCHAR(500) NULL,                           -- Пояснение
    status     ENUM('NEW', 'RESOLVED', 'REJECTED') NOT NULL DEFAULT 'NEW', -- Статус разбора
    resolved_at DATETIME NULL,                              -- Когда разобрали (день 20)
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата жалобы
    FOREIGN KEY (pack_id) REFERENCES packs(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    UNIQUE (pack_id, user_id)                               -- Одна жалоба от игрока на пак
);

-- 18. Сохранённые озвучки (saved_dubs): общая озвучка режима «По ролям» во вкладке «Мои озвучки» (день 18)
CREATE TABLE saved_dubs (
    user_id  INT NOT NULL,                                  -- Кто сохранил
    round_id INT NOT NULL,                                  -- Раунд «По ролям» с общей озвучкой
    saved_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,   -- Когда сохранил
    PRIMARY KEY (user_id, round_id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (round_id) REFERENCES rounds(id) ON DELETE CASCADE
);

-- Внешний ключ экспорта на раунд — после таблицы rounds
ALTER TABLE exports ADD FOREIGN KEY (round_id) REFERENCES rounds(id) ON DELETE CASCADE;

-- 19. Лайки озвучек (export_likes): галерея лучших озвучек недели на главной (день 19)
CREATE TABLE export_likes (
    user_id    INT NOT NULL,                                -- Кто поставил лайк
    export_id  INT NOT NULL,                                -- Озвучка
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Дата лайка
    PRIMARY KEY (user_id, export_id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (export_id) REFERENCES exports(id) ON DELETE CASCADE
);

-- 20. Журнал действий администратора (admin_log, день 20): кто, что, когда и над чем
CREATE TABLE admin_log (
    id          INT AUTO_INCREMENT PRIMARY KEY,             -- ID записи
    admin_id    INT NOT NULL,                               -- Кто сделал
    action      ENUM('BLOCK', 'UNBLOCK', 'ROLE', 'HIDE_PACK', 'RESTORE_PACK', 'REJECT_REPORTS', 'CLOSE_LOBBY') NOT NULL, -- Что сделал
    target_type ENUM('USER', 'PACK', 'LOBBY') NOT NULL,     -- Над чем
    target_id   INT NOT NULL,                               -- ID пользователя, пака или комнаты
    target_name VARCHAR(100) NOT NULL,                      -- Логин, название пака или код лобби на момент действия
    details     VARCHAR(500) NULL,                          -- Причина, срок, новая роль
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Когда
    FOREIGN KEY (admin_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX (created_at)
);

-- 21. Уведомления (notifications, день 20): колокольчик в шапке, доставка по WebSocket сразу
CREATE TABLE notifications (
    id         INT AUTO_INCREMENT PRIMARY KEY,              -- ID уведомления
    user_id    INT NOT NULL,                                -- Кому
    type       ENUM('INVITE', 'PACK_HIDDEN', 'PACK_RESTORED', 'EXPORT_LIKED', 'REPORT_RESOLVED') NOT NULL, -- Вид
    text       VARCHAR(300) NOT NULL,                       -- Текст
    link       VARCHAR(300) NULL,                           -- Куда ведёт (адрес внутри приложения)
    is_read    BOOLEAN NOT NULL DEFAULT FALSE,              -- Прочитано
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Когда
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX (user_id, is_read)
);

-- =====================================================
-- 22. Тестовые данные
-- Пароли захешированы PBKDF2 (формат pbkdf2$итерации$соль$хэш, как в PasswordUtil):
--   Admin_Yuhnik / admin123, VoiceMaster / user123, Viewer_01 / guest123
-- =====================================================
INSERT INTO users (username, email, password_hash, role_type, bio, avatar, player_color) VALUES
('Admin_Yuhnik', 'admin@voicelab.by', 'pbkdf2$65536$2wCQ2kFF1ryj3FvF86m8/A==$hI9b+7IUetsnm6JFQvAgb59YTjuv5x+2JlIsCGbNOMs=', 'ADMIN',     NULL,                     'bolt',       '#4dd4e8'),
('VoiceMaster',  'actor1@mail.com',   'pbkdf2$65536$6pFT90aQPvcN/mAXtNMcAw==$nRgEKgIOBnsvIN3VlHf2JchEWt9SVTGGyr5kBx1ogv0=', 'MAIN_USER', 'Баритон. Люблю драматические сцены и злодеев', 'headphones', '#5b9dff'),
('Viewer_01',    'guest@mail.com',    'pbkdf2$65536$rIy2chUcZK2ihJLtsqw11A==$u8mV7yJE0idPynWOLHPzQD0olCdbaPiwDHSP5H8no+c=', 'GUEST',     'Пока смотрю, скоро начну озвучивать', 'star',       '#5ee6a8');

INSERT INTO rooms (title, description, privacy_type, owner_id, status, join_code) VALUES
('Озвучка Аниме (Серия 1)', 'Озвучка первой серии, 3 персонажа', 'PUBLIC',  2, 'ACTIVE',   'K7PX4M'),
('Дубляж трейлера фильма',  'Дубляж официального трейлера',      'PRIVATE', 2, 'FINISHED', 'R2WQ9D');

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

INSERT INTO exports (room_id, user_id, audio_url, file_format) VALUES
(2, 2, '/exports/room_2/trailer_dub.mp3', 'MP3'),
(2, 2, '/exports/room_2/trailer_dub.wav', 'WAV');

-- Паки: открытые фильмы Blender Studio (лицензия CC BY), реплики — свой пример разметки.
-- video_url — ID ролика YouTube; тайм-коды реплик — от начала фрагмента.
INSERT INTO packs (id, author_id, title, film, source_type, video_url, clip_start, clip_end, credit, status, created_at) VALUES
(1, 2, 'Грибы в лесу',          'Sprite Fright',     'YOUTUBE', '_cMxraX_5RE',  95, 165, 'Blender Studio, лицензия CC BY', 'PUBLISHED', NOW() - INTERVAL 2 DAY),
(2, 1, 'Пробуждение весны',     'Spring',            'YOUTUBE', 'WhWc3b3KhnY',  40, 110, 'Blender Studio, лицензия CC BY', 'PUBLISHED', NOW() - INTERVAL 12 DAY),
(3, 2, 'Операция «Цирюльня»',   'Agent 327',         'YOUTUBE', 'mN0zPOpADL4',  60, 150, 'Blender Studio, лицензия CC BY', 'PUBLISHED', NOW() - INTERVAL 4 DAY),
(4, 3, 'Кролик и три хулигана', 'Big Buck Bunny',    'YOUTUBE', 'aqz-KE-bpKQ', 120, 190, 'Blender Studio, лицензия CC BY', 'PUBLISHED', NOW() - INTERVAL 30 DAY),
(5, 1, 'Поиски дракона',        'Sintel',            'YOUTUBE', 'eRsGyueVLvQ', 180, 250, 'Blender Studio, лицензия CC BY', 'PUBLISHED', NOW() - INTERVAL 20 DAY),
(6, 2, 'Ты разбил мне сердце',  'Tears of Steel',    'YOUTUBE', 'R6MlUcmOul8',  25,  95, 'Blender Studio, лицензия CC BY', 'PUBLISHED', NOW() - INTERVAL 1 DAY),
(7, 1, 'Овца на краю света',    'Cosmos Laundromat', 'YOUTUBE', 'Y-rmzh0PI3c',  30, 100, 'Blender Studio, лицензия CC BY', 'PUBLISHED', NOW() - INTERVAL 45 DAY),
(8, 2, 'Утро перед парами',     'Coffee Run',        'YOUTUBE', 'PVGeM40dABA',   0,  60, 'Blender Studio, лицензия CC BY', 'PUBLISHED', NOW() - INTERVAL 6 DAY);

INSERT INTO pack_characters (id, pack_id, name, color, sort_order) VALUES
(1, 1, 'Руби', '#ff6fb1', 1), (2, 1, 'Филипп', '#5b9dff', 2), (3, 1, 'Венди', '#5ee6a8', 3),
(4, 2, 'Пастушка', '#ffd23f', 1), (5, 2, 'Пёс', '#ff9f43', 2),
(6, 3, 'Агент 327', '#5b9dff', 1), (7, 3, 'Парикмахер', '#ff7a6b', 2),
(8, 4, 'Рассказчик', '#d9b38c', 1), (9, 4, 'Белка', '#ff9f43', 2), (10, 4, 'Кролик', '#5ee6a8', 3),
(11, 5, 'Синтел', '#ff6fb1', 1), (12, 5, 'Старик', '#d9b38c', 2),
(13, 6, 'Селия', '#ff7a6b', 1), (14, 6, 'Том', '#5b9dff', 2), (15, 6, 'Капитан', '#4dd4e8', 3),
(16, 7, 'Франк', '#d9b38c', 1), (17, 7, 'Виктор', '#4dd4e8', 2),
(18, 8, 'Студентка', '#ffd23f', 1), (19, 8, 'Внутренний голос', '#4dd4e8', 2);

INSERT INTO pack_lines (pack_id, character_id, start_time, end_time, text, line_order) VALUES
(1, 1,   2.0,  5.4, 'Ну и где этот твой волшебный лес?', 1),
(1, 2,   6.0,  9.1, 'Терпение. Самое интересное — за тем холмом.', 2),
(1, 3,  10.2, 13.0, 'Здесь кто-то есть. Я слышала шорох.', 3),
(1, 1,  14.0, 16.8, 'Это просто белка. Расслабься.', 4),
(1, 2,  18.5, 22.0, 'Смотрите, какие грибы! Таких я ещё не видел.', 5),
(1, 3,  23.4, 26.0, 'Не трогай. Они на нас смотрят.', 6),
(2, 4,   3.0,  6.5, 'Вставай, лежебока, солнце уже над горой.', 1),
(2, 5,   7.2,  9.0, 'Ещё пять минуточек…', 2),
(2, 4,  10.0, 14.2, 'Если духи проснутся раньше нас, весны не будет.', 3),
(2, 5,  15.0, 17.6, 'Ладно-ладно, иду. Только не толкайся.', 4),
(3, 6,   2.5,  5.0, 'Стрижка покороче. И без вопросов.', 1),
(3, 7,   5.8,  8.6, 'Без вопросов у нас дороже, сеньор.', 2),
(3, 6,   9.5, 12.0, 'Тогда считайте, что я спросил про погоду.', 3),
(3, 7,  12.8, 16.0, 'Погода сегодня опасная. Особенно для агентов.', 4),
(3, 6,  17.0, 19.4, 'Я так и думал.', 5),
(4, 8,   1.0,  6.0, 'В лесу жил большой и очень добрый кролик.', 1),
(4, 9,   8.0, 10.0, 'Эй, ушастый! Лови!', 2),
(4, 10, 11.5, 13.0, 'Ай! Это ещё за что?', 3),
(5, 11,  2.0,  6.0, 'Я ищу дракона. Маленького, с крылом в шрамах.', 1),
(5, 12,  7.5, 11.0, 'Драконы не возвращаются туда, где их потеряли.', 2),
(5, 11, 12.0, 15.5, 'Этот вернётся. Я обещала ему.', 3),
(5, 12, 16.5, 20.0, 'Тогда иди на север, к ледяным горам.', 4),
(6, 13,  1.5,  4.0, 'Ты ушёл. Просто ушёл.', 1),
(6, 14,  5.0,  8.2, 'Я был молод и глуп. Я всё исправлю.', 2),
(6, 13,  9.0, 12.5, 'Поздно, Том. Теперь у меня есть армия.', 3),
(6, 15, 13.5, 16.0, 'Огонь по роботу! Сейчас!', 4),
(6, 14, 17.0, 20.0, 'Подождите! Дайте мне поговорить с ней!', 5),
(6, 13, 21.0, 24.0, 'Говори. У тебя одна минута.', 6),
(7, 16,  2.0,  5.5, 'Всё. С меня хватит этого острова.', 1),
(7, 17,  7.0, 10.5, 'Не торопись. Может, я предложу тебе другую жизнь?', 2),
(7, 16, 11.5, 13.5, 'Ты кто вообще такой?', 3),
(7, 17, 14.5, 18.0, 'Продавец. Галстуков. И вселенных.', 4),
(8, 18,  2.0,  5.0, 'Только не это. Кофе закончился.', 1),
(8, 19,  6.0,  9.5, 'Беги в кофейню. У тебя ровно три минуты.', 2);

-- Тестовые паки опубликованы: клипы под свободной лицензией CC BY
UPDATE packs SET rights_confirmed = TRUE, published_at = created_at WHERE status = 'PUBLISHED';

-- Жалобы для очереди модерации (день 20)
INSERT INTO pack_reports (pack_id, user_id, reason, comment) VALUES
(4, 2, 'COPYRIGHT', 'Не указано, откуда взят ролик'),
(2, 3, 'BROKEN',    'Реплики не совпадают с видео');

-- Лайки (1 — Admin_Yuhnik, 2 — VoiceMaster, 3 — Viewer_01); подписок пока нет
INSERT INTO pack_likes (user_id, pack_id) VALUES
(1, 6), (2, 6), (3, 6),
(1, 3), (3, 3),
(1, 1), (3, 1),
(2, 5), (3, 2), (2, 7);

-- =====================================================
-- 23. Отдельный пользователь MySQL для приложения (день 3)
-- Приложение подключается не под root: только к voicelab_db.
-- =====================================================
CREATE USER IF NOT EXISTS 'voicelab'@'localhost' IDENTIFIED BY 'voicelab123';
GRANT SELECT, INSERT, UPDATE, DELETE ON voicelab_db.* TO 'voicelab'@'localhost';
FLUSH PRIVILEGES;
