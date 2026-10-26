-- =====================================================
-- День 20: панель администратора, модерация и уведомления.
--   users         — блокировка: до какого времени и причина (NULL — не заблокирован);
--   packs         — причина скрытия пака модератором;
--   pack_reports  — когда жалобу разобрали;
--   admin_log     — журнал действий администратора;
--   notifications — уведомления игрокам (колокольчик в шапке).
-- Для базы, развёрнутой раньше (данные сохраняются). На новом компьютере достаточно setup.sql.
-- Запускать в MySQL Workbench под root один раз.
-- =====================================================
USE voicelab_db;

ALTER TABLE users
    ADD COLUMN blocked_until DATETIME NULL AFTER latency_ms,          -- Заблокирован до (9999-12-31 — навсегда)
    ADD COLUMN block_reason  VARCHAR(300) NULL AFTER blocked_until;   -- Причина блокировки

ALTER TABLE packs
    ADD COLUMN hidden_reason VARCHAR(300) NULL AFTER published_at;    -- Почему модератор скрыл пак

ALTER TABLE pack_reports
    ADD COLUMN resolved_at DATETIME NULL AFTER status;                -- Когда жалобу разобрали

CREATE TABLE IF NOT EXISTS admin_log (
    id          INT AUTO_INCREMENT PRIMARY KEY,                       -- ID записи
    admin_id    INT NOT NULL,                                         -- Кто сделал
    action      ENUM('BLOCK', 'UNBLOCK', 'ROLE', 'HIDE_PACK', 'RESTORE_PACK', 'REJECT_REPORTS', 'CLOSE_LOBBY') NOT NULL, -- Что сделал
    target_type ENUM('USER', 'PACK', 'LOBBY') NOT NULL,               -- Над чем
    target_id   INT NOT NULL,                                         -- ID пользователя, пака или комнаты
    target_name VARCHAR(100) NOT NULL,                                -- Логин, название пака или код лобби на момент действия
    details     VARCHAR(500) NULL,                                    -- Причина, срок, новая роль
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,          -- Когда
    FOREIGN KEY (admin_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX (created_at)
);

CREATE TABLE IF NOT EXISTS notifications (
    id         INT AUTO_INCREMENT PRIMARY KEY,                        -- ID уведомления
    user_id    INT NOT NULL,                                          -- Кому
    type       ENUM('INVITE', 'PACK_HIDDEN', 'PACK_RESTORED', 'EXPORT_LIKED', 'REPORT_RESOLVED') NOT NULL, -- Вид
    text       VARCHAR(300) NOT NULL,                                 -- Текст
    link       VARCHAR(300) NULL,                                     -- Куда ведёт (адрес внутри приложения)
    is_read    BOOLEAN NOT NULL DEFAULT FALSE,                        -- Прочитано
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,           -- Когда
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX (user_id, is_read)
);
