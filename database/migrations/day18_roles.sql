-- =====================================================
-- День 18: режим «По ролям» — сохранённые общие озвучки (вкладка «Мои озвучки» на главной).
-- Роли раунда по-прежнему в round_players.character_id; очередь реплик ведёт сервер в памяти.
-- Для базы, развёрнутой раньше (данные сохраняются). На новом компьютере достаточно setup.sql.
-- Запускать в MySQL Workbench под root один раз.
-- =====================================================
USE voicelab_db;

CREATE TABLE IF NOT EXISTS saved_dubs (
    user_id  INT NOT NULL,                                  -- Кто сохранил
    round_id INT NOT NULL,                                  -- Раунд «По ролям» с общей озвучкой
    saved_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,   -- Когда сохранил
    PRIMARY KEY (user_id, round_id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (round_id) REFERENCES rounds(id) ON DELETE CASCADE
);
