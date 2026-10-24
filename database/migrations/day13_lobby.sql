-- =====================================================
-- День 13: лобби без таймера и числа раундов.
-- Раунд заканчивается, когда все игроки озвучили свои реплики; следующую сцену ведущий начинает из лобби.
-- Если в базе уже есть столбцы round_seconds (ранняя версия дня 10) или round_count (ранняя версия дня 13),
-- скрипт удаляет их вместе с их проверками CHECK. Для базы, развёрнутой по setup.sql, ничего не меняется.
-- Запускать в MySQL Workbench под root один раз.
-- =====================================================
USE voicelab_db;

DELIMITER //
DROP PROCEDURE IF EXISTS vl_drop_column //
-- Удаляет столбец таблицы rooms, если он есть; сначала — проверки CHECK с этим столбцом
-- (MySQL не даёт удалить столбец, на который ссылается CHECK)
CREATE PROCEDURE vl_drop_column(IN col VARCHAR(64))
BEGIN
    DECLARE chk VARCHAR(64);
    DECLARE done INT DEFAULT 0;
    DECLARE checks CURSOR FOR
        SELECT cc.CONSTRAINT_NAME FROM information_schema.CHECK_CONSTRAINTS cc
        JOIN information_schema.TABLE_CONSTRAINTS tc
          ON tc.CONSTRAINT_SCHEMA = cc.CONSTRAINT_SCHEMA AND tc.CONSTRAINT_NAME = cc.CONSTRAINT_NAME
        WHERE cc.CONSTRAINT_SCHEMA = DATABASE() AND tc.TABLE_NAME = 'rooms' AND cc.CHECK_CLAUSE LIKE CONCAT('%`', col, '`%');
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;
    OPEN checks;
    drop_checks: LOOP
        FETCH checks INTO chk;
        IF done THEN LEAVE drop_checks; END IF;
        SET @sql = CONCAT('ALTER TABLE rooms DROP CHECK `', chk, '`');
        PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;
    END LOOP;
    CLOSE checks;
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'rooms' AND COLUMN_NAME = col) THEN
        SET @sql = CONCAT('ALTER TABLE rooms DROP COLUMN `', col, '`');
        PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END //
DELIMITER ;

CALL vl_drop_column('round_seconds');
CALL vl_drop_column('round_count');
DROP PROCEDURE vl_drop_column;
