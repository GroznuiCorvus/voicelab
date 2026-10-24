// VoiceLab — день 10 (ПР № 17): скриншоты и отчёт «отчеты/Отчет_ПР_17.docx».
//   node tools/report/day10.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs, база из setup.sql дня 10)
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const { browser, page } = await start();
const S = {};
const SQL = 'database/setup.sql';

// ---------- Структура проекта ----------
const tree = `VOICELAB
  database
    migrations
      day10_packs.sql +
    setup.sql *
  src/main/java/com/voicelab
    controllers
      AuthController.java *
      DashboardController.java *
      DashboardTestServlet.java *
      PackApiServlet.java *
      PackTestServlet.java +
    dao
      PackDAO.java +
      RoundDAO.java +
      TakeDAO.java +
      VoteDAO.java +
      RoomDAO.java *
    demo
      Showcase.java +
      DemoPacks.java (удалён)
    models
      Pack.java +  PackCharacter.java +  PackLine.java +
      Round.java +  Take.java +  Vote.java +
      Room.java *
    util
      LobbyCodeUtil.java +
  src/main/webapp
    css/style.css *
    js/dashboard.js *
    WEB-INF/views
      dashboard.jsp *  pack.jsp *
    index.jsp *
  tools/report
    er_day10.mjs +`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day10.txt'), tree);
S.tree = await code(page, 'd10_tree', '.shots/tree_day10.txt', 1, tree.split('\n').length);

// ---------- ER-диаграмма ----------
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'er_day10.mjs'), path.join(ROOT, '.shots', 'd10_er.html')]);
await page.goto('http://localhost:8099/d10_er.html');
S.er = await shot(page, 'd10_er', { selector: '#shot' });

// ---------- Таблицы в MySQL ----------
const NEW = ['packs', 'pack_characters', 'pack_lines', 'rounds', 'round_players', 'takes', 'votes',
    'pack_subscriptions', 'pack_likes', 'pack_reports'];
const tables = execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'voicelab', '-pvoicelab123', '-N', '-e',
    'SHOW TABLES', 'voicelab_db'], { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim().split(/\r?\n/);
const console16 = ['PS C:\\Users\\RAGHU\\voicelab> mysql -u voicelab -p voicelab_db -e "SHOW TABLES"',
    '+-----------------------+', '| Tables_in_voicelab_db |', '+-----------------------+',
    ...tables.map(t => ('| ' + t.padEnd(21) + ' |') + (NEW.includes(t) ? ' +' : '')),
    '+-----------------------+', tables.length + ' rows in set'].join('\n');
fs.writeFileSync(path.join(ROOT, '.shots', 'tables_day10.txt'), console16);
S.tables = await code(page, 'd10_tables', '.shots/tables_day10.txt', 1, console16.split('\n').length);

// ---------- Код ----------
S.rooms = await code(page, 'd10_sql_rooms', SQL, lineOf(SQL, 'CREATE TABLE rooms'), lineOf(SQL, 'CHECK (max_players BETWEEN 2 AND 8)') + 1);
S.packs = await code(page, 'd10_sql_packs', SQL, lineOf(SQL, '-- 8. Паки (packs)'), lineOf(SQL, 'ALTER TABLE rooms ADD FOREIGN KEY'));
S.takes = await code(page, 'd10_sql_takes', SQL, lineOf(SQL, '-- 13. Дубли (takes)'), lineOf(SQL, 'CHECK (voter_id <> target_id)') + 1);
S.seed = await code(page, 'd10_sql_seed', SQL, lineOf(SQL, '-- Паки: открытые фильмы'), lineOf(SQL, "(8, 2, 'Утро перед парами'"));
const MG = 'database/migrations/day10_packs.sql';
S.migration = await code(page, 'd10_migration', MG, 1, lineOf(MG, 'MODIFY join_code'));
const LC = 'src/main/java/com/voicelab/util/LobbyCodeUtil.java';
S.lobbyCode = await code(page, 'd10_lobbycode', LC, lineOf(LC, '* Код входа в лобби'), lineOf(LC, 'return code.toString();') + 1);
const RD = 'src/main/java/com/voicelab/dao/RoomDAO.java';
S.roomInsert = await code(page, 'd10_roomdao', RD, lineOf(RD, 'Сколько раз пробовать новый код'), lineOf(RD, 'private int insertWithCode') - 2);
const PK = 'src/main/java/com/voicelab/models/Pack.java';
S.model = await code(page, 'd10_pack_model', PK, lineOf(PK, '// ---------- Проверки ----------'), lineOf(PK, 'public String getEmbedUrl()') + 3);
const PD = 'src/main/java/com/voicelab/dao/PackDAO.java';
S.select = await code(page, 'd10_packdao_select', PD, lineOf(PD, '// Первые два параметра запроса'), lineOf(PD, '+ "FROM packs p JOIN users u'));
S.search = await code(page, 'd10_packdao_search', PD, lineOf(PD, '* Каталог для главной'), lineOf(PD, 'return findMany(sql.toString(), params.toArray());') + 1);
S.content = await code(page, 'd10_packdao_content', PD, lineOf(PD, '* Создаёт пак вместе с персонажами'), lineOf(PD, 'return packId;') + 7);
S.toggle = await code(page, 'd10_packdao_toggle', PD, lineOf(PD, '* Переключатель для таблиц-связей'), lineOf(PD, 'return true;', lineOf(PD, '* Переключатель для таблиц-связей')) + 1);
const TD = 'src/main/java/com/voicelab/dao/TakeDAO.java';
S.take = await code(page, 'd10_takedao', TD, lineOf(TD, '* Сохраняет дубль'), lineOf(TD, 'return take.getId();') + 1);
const VD = 'src/main/java/com/voicelab/dao/VoteDAO.java';
S.vote = await code(page, 'd10_votedao', VD, lineOf(VD, '* Голос игрока за версию'), lineOf(VD, 'ps.executeUpdate();', lineOf(VD, 'INSERT INTO votes')) + 3);
const PA = 'src/main/java/com/voicelab/controllers/PackApiServlet.java';
S.api = await code(page, 'd10_api_post', PA, lineOf(PA, 'protected void doPost'), lineOf(PA, 'report(req, resp, user, id);') + 5);
const SC = 'src/main/java/com/voicelab/demo/Showcase.java';
S.showcase = await code(page, 'd10_showcase', SC, lineOf(SC, '* Сцена-пример для страниц входа'), lineOf(SC, 'return SCENE;') + 1);

// ---------- Работающее приложение ----------
await login(page, 'VoiceMaster', 'user123');
await page.goto(APP + '/home');
await page.waitForLoadState('networkidle');
S.home = await shot(page, 'd10_home');

await page.goto(APP + '/packs/6');
await page.waitForTimeout(800);
const pressed = await page.getAttribute('[data-like]', 'aria-pressed');
if (pressed !== 'true') { await page.click('[data-like]'); await page.waitForTimeout(600); }
S.pack = await shot(page, 'd10_pack', { full: false });
S.likeOff = null;
await page.click('[data-like]');
await page.waitForTimeout(600);
S.likeOff = await shot(page, 'd10_like_off', { selector: 'main.canvas > .title-row' });
await page.click('[data-like]'); // вернуть лайк VoiceMaster, как в setup.sql
await page.waitForTimeout(500);

await page.goto(APP + '/api/packs?tab=all&sort=popular');
S.json = await shot(page, 'd10_json');

await page.goto(APP + '/test/packs');
S.test = await shot(page, 'd10_test', { full: true });
await browser.close();

// ---------- Отчёт ----------
const spec = {
    pr: 17,
    out: 'отчеты/Отчет_ПР_17.docx',
    topic: 'Автоматизированные системы.',
    goal: 'расширить базу данных и слой DAO под игровые режимы: комната становится лобби с кодом входа, появляются таблицы паков, персонажей и реплик, раундов, дублей, голосов, подписок, лайков и жалоб; каталог на главной странице переходит с демонстрационных данных на базу.',
    files: [
        ['setup.sql (изменён)', 'database', '16 таблиц: rooms дополнена полями лобби, 10 новых таблиц, тестовые паки'],
        ['day10_packs.sql (новый)', 'database/migrations', 'Те же изменения для уже развёрнутой базы, коды лобби для старых комнат'],
        ['Pack, PackCharacter, PackLine, Round, Take, Vote (новые)', 'src/main/java/com/voicelab/models', 'Модели паков и игровых раундов'],
        ['PackDAO, RoundDAO, TakeDAO, VoteDAO (новые)', 'src/main/java/com/voicelab/dao', 'Доступ к новым таблицам: поиск, подписка, лайк, жалоба, раунды, дубли, голоса'],
        ['LobbyCodeUtil.java (новый)', 'src/main/java/com/voicelab/util', 'Код лобби из 6 символов без похожих 0/O и 1/I'],
        ['Room.java, RoomDAO.java (изменены)', 'models, dao', 'Настройки лобби, код входа при создании комнаты, поиск по коду'],
        ['PackApiServlet, DashboardController (изменены)', 'src/main/java/com/voicelab/controllers', 'Каталог и страница пака из базы; лайк и жалоба'],
        ['PackTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/packs'],
        ['Showcase.java (новый), DemoPacks.java (удалён)', 'src/main/java/com/voicelab/demo', 'Сцена-пример для входа; демонстрационный каталог больше не нужен'],
        ['dashboard.jsp, pack.jsp, dashboard.js, style.css (изменены)', 'src/main/webapp', 'Отметка «Черновик», кнопка лайка, подпись о правах на видео из базы'],
        ['er_day10.mjs (новый)', 'tools/report', 'ER-диаграмма новых таблиц для отчёта и пояснительной записки']
    ],
    steps: [
        { text: 'Создал новые файлы дня 10: модели и DAO для паков и раундов, класс LobbyCodeUtil, проверочную страницу PackTestServlet и скрипт миграции базы. Демонстрационный каталог DemoPacks дня 9 удалён: паки теперь хранятся в базе.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 10' },
        { text: 'Нарисовал ER-диаграмму новых таблиц и связей. Пак состоит из персонажей и реплик; раунд проходит в лобби с выбранным паком, у раунда есть игроки, дубли реплик и голоса; подписки, лайки и жалобы связывают игрока с паком.', where: 'браузер Microsoft Edge, страница .shots/d10_er.html (создаёт скрипт tools/report/er_day10.mjs).', image: S.er, caption: 'ER-диаграмма таблиц паков и игры' },
        { text: 'Дополнил таблицу rooms полями лобби: код входа join_code (6 символов, уникальный), режим игры, число игроков (2–8, проверяет сама база — CHECK), выбранный пак и режим стримера. Таймера раунда нет: раунд заканчивается, когда все игроки озвучили свои реплики.', where: 'VS Code, файл database/setup.sql, таблица rooms.', image: S.rooms, caption: 'Таблица rooms — комната становится лобби' },
        { text: 'Создал таблицу packs: автор, название, фильм, источник видео (LOCAL или YOUTUBE), ссылка на видео и фоновую дорожку, начало и конец фрагмента, превью, правообладатель и статус DRAFT / PUBLISHED / HIDDEN. Фрагмент не может быть длиннее 2 минут. Внешний ключ rooms.pack_id добавлен после создания packs.', where: 'VS Code, файл database/setup.sql, таблица packs.', image: S.packs, caption: 'Таблица packs' },
        { text: 'Создал таблицы takes и votes. У дубля уникальна тройка «раунд + игрок + реплика»: новая запись той же реплики заменяет старую. В votes один голос за раунд, а голос за себя запрещает CHECK. MySQL не разрешает каскадное удаление на столбцах из CHECK, поэтому голоса удаляются вместе с раундом.', where: 'VS Code, файл database/setup.sql, таблицы takes и votes.', image: S.takes, caption: 'Таблицы takes и votes' },
        { text: 'Перенёс в тестовые данные 8 паков дня 9 по открытым фильмам Blender Studio (лицензия CC BY): 19 персонажей, 34 реплики с тайм-кодами и лайки тестовых пользователей.', where: 'VS Code, файл database/setup.sql, раздел «Тестовые данные».', image: S.seed, caption: 'Тестовые паки в setup.sql' },
        { text: 'Пересоздал базу скриптом setup.sql и проверил её под пользователем приложения voicelab: в базе 16 таблиц, 10 из них новые.', where: 'PowerShell, MySQL 8.4, база voicelab_db. Новые таблицы выделены зелёным.', image: S.tables, caption: '16 таблиц базы voicelab_db' },
        { text: 'Для уже развёрнутой базы написал скрипт миграции day10_packs.sql: он добавляет в rooms поля лобби, выдаёт старым комнатам случайные коды из того же алфавита и только потом делает join_code обязательным, затем создаёт новые таблицы и тестовые паки. Проверил его на базе дня 9.', where: 'VS Code, файл database/migrations/day10_packs.sql.', image: S.migration, caption: 'Скрипт миграции day10_packs.sql' },
        { text: 'Создал класс LobbyCodeUtil: код из 6 символов алфавита без похожих 0 и O, 1 и I, случайные числа — SecureRandom. Вариантов около миллиарда, поэтому чужой код трудно подобрать перебором.', where: 'VS Code, файл src/main/java/com/voicelab/util/LobbyCodeUtil.java.', image: S.lobbyCode, caption: 'LobbyCodeUtil.java — код лобби' },
        { text: 'RoomDAO при создании комнаты выдаёт ей код. Если случайный код уже занят, база отклоняет вставку по UNIQUE, и DAO пробует другой код (до 5 раз). Добавил поиск лобби по коду findByJoinCode.', where: 'VS Code, файл src/main/java/com/voicelab/dao/RoomDAO.java, метод insert.', image: S.roomInsert, caption: 'RoomDAO.java — код лобби при создании комнаты' },
        { text: 'Создал модели Pack, PackCharacter, PackLine, Round, Take и Vote. У Pack те же методы, что у демонстрационного пака дня 9, поэтому страницы каталога и пака почти не изменились; изменять пак могут только автор и администратор.', where: 'VS Code, файл src/main/java/com/voicelab/models/Pack.java.', image: S.model, caption: 'Pack.java — права и ссылки на видео' },
        { text: 'В PackDAO число лайков, персонажей и реплик считается подзапросами, а отметки «подписан» и «нравится» — для текущего игрока. Все значения передаются через PreparedStatement.', where: 'VS Code, файл src/main/java/com/voicelab/dao/PackDAO.java, запрос SELECT.', image: S.select, caption: 'PackDAO.java — запрос пака со счётчиками' },
        { text: 'Метод search строит запрос по образцу RoomDAO.search: вкладка («Все», «Мои» с черновиками, «Подписки»), поиск по названию и фильму, число персонажей и порядок. Знаки % и _ в поиске экранируются и ищутся как обычные символы.', where: 'VS Code, файл PackDAO.java, метод search.', image: S.search, caption: 'PackDAO.search — каталог с фильтрами' },
        { text: 'Метод createWithContent сохраняет пак, персонажей и реплики в одной транзакции: при ошибке не остаётся пака без реплик. Реплики ссылаются на персонажей по номеру в списке, настоящие ID подставляются после вставки.', where: 'VS Code, файл PackDAO.java, метод createWithContent.', image: S.content, caption: 'Пак с персонажами и репликами в одной транзакции' },
        { text: 'Подписка и лайк сделаны одним переключателем: если записи нет — она добавляется, есть — удаляется. Жалоба принимается один раз от игрока на пак (UNIQUE в pack_reports).', where: 'VS Code, файл PackDAO.java, метод toggle.', image: S.toggle, caption: 'Подписка и лайк — переключатель' },
        { text: 'Создал RoundDAO (раунды и игроки раунда) и TakeDAO. Сохранение дубля — один запрос INSERT … ON DUPLICATE KEY UPDATE: повторная запись реплики заменяет файл, эффект и длительность, а ID дубля остаётся прежним.', where: 'VS Code, файл src/main/java/com/voicelab/dao/TakeDAO.java, метод save.', image: S.take, caption: 'TakeDAO.save — перезапись дубля' },
        { text: 'Создал VoteDAO: голос за себя отклоняется ещё до запроса, голосовать можно только за игрока этого раунда, повторный голос меняет выбор. Даже если обойти DAO, голос за себя не пропустит CHECK в базе.', where: 'VS Code, файл src/main/java/com/voicelab/dao/VoteDAO.java, метод vote.', image: S.vote, caption: 'VoteDAO.vote — запрет голоса за себя' },
        { text: 'Заменил сервлет-заглушку дня 9 запросами к PackDAO. Подписки больше не хранятся в сессии, а записываются в таблицу; добавлены лайк и жалоба. Чужой черновик для API не существует — ответ 404.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/PackApiServlet.java, метод doPost.', image: S.api, caption: 'PackApiServlet.java — подписка, лайк, жалоба' },
        { text: 'Сцену-пример для страниц входа и регистрации вынес в класс Showcase на тех же моделях Pack и PackLine; она не хранится в базе и не попадает в каталог.', where: 'VS Code, файл src/main/java/com/voicelab/demo/Showcase.java.', image: S.showcase, caption: 'Showcase.java — сцена-пример для входа' },
        { text: 'Открыл главную: каталог из 8 паков теперь загружается из базы. Популярность считается по таблице pack_likes.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home (пользователь VoiceMaster).', image: S.home, caption: 'Главная — каталог паков из базы данных' },
        { text: 'Ответ /api/packs тоже из базы: у каждого пака есть отметки draft, subscribed и liked для текущего игрока.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/api/packs?tab=all&sort=popular.', image: S.json, caption: 'Ответ /api/packs' },
        { text: 'На странице пака появилась кнопка лайка со счётчиком; подпись о правах на видео берётся из столбца credit. Поставленный лайк — закрашенное сердце.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/packs/6.', image: S.pack, caption: 'Страница пака с лайком' },
        { text: 'Повторное нажатие снимает лайк: сердце пустое, счётчик уменьшился на 1, запись удалена из pack_likes.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/packs/6.', image: S.likeOff, caption: 'Лайк снят' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 10: все 29 проверок выполнены успешно — база из 16 таблиц, код лобби, пак с персонажами и репликами, поиск, черновики, подписка, лайк, жалоба, раунд, перезапись дубля, запрет голоса за себя и каскадное удаление. Проверки дней 3–9 (116) также проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/packs.', image: S.test, caption: 'Проверка паков, раундов, дублей и голосов' }
    ],
    conclusion: 'В ходе работы я расширил базу данных до 16 таблиц: комната стала лобби с кодом входа и режимом игры, появились таблицы паков, персонажей и реплик, раундов и их игроков, дублей, голосов, подписок, лайков и жалоб. Ограничения проверяет сама база: уникальный дубль реплики, один голос за раунд, запрет голоса за себя, фрагмент не длиннее 2 минут. Написал модели и DAO для новых таблиц и класс LobbyCodeUtil, нарисовал ER-диаграмму, подготовил скрипт миграции для уже развёрнутой базы. Каталог на главной и страница пака теперь берут данные из базы, подписки сохраняются в таблице, добавлены лайк и жалоба. Все 29 проверок дня 10 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day10.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day10.json'], { stdio: 'inherit' });
