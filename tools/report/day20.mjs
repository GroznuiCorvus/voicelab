// VoiceLab — день 20 (ПР № 27): скриншоты и отчёт «отчеты/Отчет_ПР_27.docx».
//   node tools/report/day20.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs)
// Три «браузера»: администратор, организатор VoiceMaster и гость Viewer_01. Приглашение в лобби через уведомление,
// блокировка гостя посреди лобби, модерация жалоб на паки, закрытие лобби, журнал действий.
// В конце база пересоздаётся из database/setup.sql — тестовые данные возвращаются к исходным.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const sql = q => execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-N', '-e', q], { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();

const { browser, page: A } = await start();
A.on('dialog', d => d.accept());
async function another(user, pass) {
    const c = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ru-RU' });
    const p = await c.newPage();
    p.on('dialog', d => d.accept());
    p.on('console', m => { if (m.type() === 'error') console.log('  [консоль ' + user + ']', m.text()); });
    await login(p, user, pass);
    return p;
}
const S = {};

// ---------- Структура проекта ----------
const tree = `VOICELAB
  database
    migrations/day20_admin.sql +
    setup.sql *
  src/main/java/com/voicelab
    controllers
      AdminController.java +
      AdminTestServlet.java +
      NotificationController.java +
      NotificationWebSocket.java +
      AuthController.java *
      ExportController.java *
      LobbyWebSocket.java *
    dao
      AdminLogDAO.java +
      NotificationDAO.java +
      PackDAO.java *
      UserDAO.java *
    lobby
      LobbyManager.java *
      LobbyState.java *
    models
      Notification.java +
      Pack.java *
      User.java *
    service/NotificationService.java +
    util/AccountGuard.java +
  src/main/webapp
    js
      admin.js +
      invite.js +
      notifications.js +
      lobby.js *
      ws-client.js *
    WEB-INF/views
      admin.jsp +
      common/header.jsp *
      common/footer.jsp *
      lobby.jsp *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day20.txt'), tree);
S.tree = await code(A, 'd20_tree', '.shots/tree_day20.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const SQ = 'database/setup.sql';
S.sql = await code(A, 'd20_sql', SQ, lineOf(SQ, '-- 20. Журнал действий администратора'), lineOf(SQ, 'INDEX (user_id, is_read)') + 1);
const AG = 'src/main/java/com/voicelab/util/AccountGuard.java';
S.guard = await code(A, 'd20_guard', AG, lineOf(AG, '* Пользователь из сессии с учётом решений'), lineOf(AG, 'private static void load()') - 2);
const AC = 'src/main/java/com/voicelab/controllers/AdminController.java';
S.block = await code(A, 'd20_block', AC, lineOf(AC, 'private String block('), lineOf(AC, 'private String unblock(') - 2);
const LM = 'src/main/java/com/voicelab/lobby/LobbyManager.java';
S.remove = await code(A, 'd20_remove', LM, lineOf(LM, '* Заблокированный пользователь уходит из всех лобби'), lineOf(LM, '* Принудительное закрытие лобби') - 2);
S.hide = await code(A, 'd20_hide', AC, lineOf(AC, 'private String hide('), lineOf(AC, 'private String restore(') - 2);
const NS = 'src/main/java/com/voicelab/service/NotificationService.java';
S.service = await code(A, 'd20_service', NS, lineOf(NS, '/** Сохранить и сразу доставить.'), lineOf(NS, '// ======================== Подключения') - 2);
const NJ = 'src/main/webapp/js/notifications.js';
S.bellJs = await code(A, 'd20_bell_js', NJ, lineOf(NJ, '// ===== Новые — сразу ====='), lineOf(NJ, "onStatus: function () { /* колокольчик") + 1);

// ---------- Пользователи: панель администратора ----------
await login(A, 'Admin_Yuhnik', 'admin123');
await A.goto(APP + '/admin');
S.users = await shot(A, 'd20_users');

// ---------- Лобби и приглашение ----------
const B = await another('VoiceMaster', 'user123');
const G = await another('Viewer_01', 'guest123');
await B.goto(APP + '/home');
await Promise.all([B.waitForNavigation(), B.click('form[action$="/lobby/new"] button')]);
const lobbyCode = B.url().split('/').pop();
await B.waitForSelector('[data-players] li');
await G.goto(APP + '/home');
await B.fill('[data-invite-q]', 'View');
await B.waitForSelector('[data-invite-list] li button');
await B.click('[data-invite-list] li button');
await B.waitForFunction(() => /отправлено/.test(document.querySelector('[data-invite-status]').textContent), null, { timeout: 10000 });
await B.locator('[data-invite]').scrollIntoViewIfNeeded();
S.invite = await shot(B, 'd20_invite', { selector: '[data-invite]' });
await G.waitForSelector('.toast', { timeout: 10000 });
S.toast = await shot(G, 'd20_toast');
const badge = await G.textContent('[data-bell-count]');
await G.click('[data-bell-toggle]');
await G.waitForSelector('.bell-list li');
S.bell = await shot(G, 'd20_bell', { selector: '.bell-panel' });
await Promise.all([G.waitForNavigation(), G.click('.bell-list li:first-child a')]);
await B.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 2, null, { timeout: 10000 });
const gUnread = await G.textContent('[data-bell-count]');

// ---------- Блокировка гостя посреди лобби ----------
await A.goto(APP + '/admin?tab=users&q=Viewer');
await A.click('[data-block]');
await A.selectOption('#block-days', '7');
await A.fill('#block-reason', 'Спам в чате лобби');
S.dialog = await shot(A, 'd20_dialog');
await Promise.all([A.waitForNavigation(), A.click('#block-dialog button[type=submit]')]);
S.blocked = await shot(A, 'd20_blocked');
await G.waitForURL(/login\?blocked/, { timeout: 10000 });
S.kickedOut = await shot(G, 'd20_kicked_out');
await G.fill('#login', 'Viewer_01'); await G.fill('#password', 'guest123');
await Promise.all([G.waitForNavigation(), G.click('button[type=submit]')]);
S.relogin = await shot(G, 'd20_relogin', { selector: '.notice-error' });
const reloginText = await G.textContent('.notice-error');
await B.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 1, null, { timeout: 10000 });
await B.locator('section[aria-labelledby=chat-title]').scrollIntoViewIfNeeded();
S.lobbyAfter = await shot(B, 'd20_lobby_after', { selector: 'section[aria-labelledby=chat-title]' });

// ---------- Паки и жалобы ----------
await A.goto(APP + '/admin?tab=packs');
S.queue = await shot(A, 'd20_queue');
// скрываем пак, на который пожаловался VoiceMaster: он сразу получит решение по жалобе
const reported = A.locator('.moderation-list .panel').filter({ has: A.locator('.report-list small', { hasText: 'VoiceMaster' }) });
const hideForm = reported.locator('form[action$="/admin/packs/hide"]');
const hiddenTitle = await reported.locator('h2 a').textContent();
await hideForm.locator('input[name=reason]').fill('Видео без указания правообладателя');
await Promise.all([A.waitForNavigation(), hideForm.locator('button').click()]);
const hideFlash = await A.textContent('.notice');
await B.waitForSelector('.toast', { timeout: 10000 });
S.reporterToast = await shot(B, 'd20_reporter_toast', { selector: '.toasts' });
const reporterText = await B.textContent('.toast');
await Promise.all([A.waitForNavigation(), A.click('form[action$="/admin/packs/reject"] button')]);
S.moderated = await shot(A, 'd20_moderated');
const searchHidden = await B.evaluate(async t => (await (await fetch('/VoiceLab/api/packs?q=' + encodeURIComponent(t))).json()).total, hiddenTitle.trim());

// ---------- Лобби: список и закрытие ----------
await A.goto(APP + '/admin?tab=lobbies');
S.lobbies = await shot(A, 'd20_lobbies');
await Promise.all([A.waitForNavigation(), A.click('form[action$="/admin/lobbies/close"] button')]);
await B.waitForURL(/lobbyClosed/, { timeout: 10000 });
S.closed = await shot(B, 'd20_closed', { selector: '.notice' });

// ---------- Разблокировка и журнал ----------
await A.goto(APP + '/admin?tab=users&blocked=1');
await Promise.all([A.waitForNavigation(), A.click('form[action$="/admin/users/unblock"] button')]);
await A.goto(APP + '/admin?tab=log');
S.log = await shot(A, 'd20_log');
const logRows = await A.$$eval('.admin-table tbody tr', r => r.length);

await A.goto(APP + '/test/admin');
S.test = await shot(A, 'd20_test', { full: true });
await browser.close();

// база — к исходному состоянию (жалобы, скрытый пак, журнал, уведомления)
// файл передаётся в mysql напрямую, байтами UTF-8 (через PowerShell без профиля кириллица превратилась бы в «?»)
execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '--default-character-set=utf8mb4'],
    { input: fs.readFileSync(path.join(ROOT, 'database', 'setup.sql')), stdio: ['pipe', 'ignore', 'ignore'] });
console.log('  ', lobbyCode, '| колокольчик:', badge, '→', gUnread, '|', reloginText.trim(), '|', hideFlash.trim(), '|', reporterText.trim(), '| найдено скрытого:', searchHidden, '| журнал:', logRows);

const spec = {
    pr: 27,
    out: 'отчеты/Отчет_ПР_27.docx',
    topic: 'Автоматизированные системы.',
    goal: 'дать администратору инструменты управления платформой — пользователи (роль, блокировка с причиной и сроком), модерация паков по жалобам, открытые лобби, журнал действий — и сделать уведомления игрокам: приглашение в лобби, решения модератора, лайки озвучек, с доставкой по WebSocket сразу и колокольчиком со счётчиком в шапке.',
    files: [
        ['AdminController.java, admin.jsp, admin.js (новые)', 'controllers, WEB-INF/views, js', 'Панель /admin: вкладки «Пользователи», «Паки и жалобы», «Лобби», «Журнал», окно блокировки'],
        ['AccountGuard.java (новый); AuthController, LobbyWebSocket (изменены)', 'util, controllers', 'Блокировка и новая роль действуют сразу во всех открытых сессиях; заблокированный не входит'],
        ['LobbyManager, LobbyState (изменены)', 'src/main/java/com/voicelab/lobby', 'Заблокированный уходит из всех лобби; список лобби и принудительное закрытие'],
        ['PackDAO, UserDAO, Pack, User (изменены); AdminLogDAO (новый)', 'dao, models', 'Очередь жалоб, скрытие и восстановление пака, поиск и блокировка пользователей, журнал'],
        ['NotificationService, NotificationDAO, Notification, NotificationWebSocket, NotificationController (новые)', 'service, dao, models, controllers', 'Уведомления: хранение, доставка по WebSocket, список и «прочитано», поиск игроков'],
        ['notifications.js, invite.js (новые); header.jsp, footer.jsp, lobby.jsp, lobby.js, ws-client.js (изменены)', 'src/main/webapp', 'Колокольчик и всплывающие сообщения, «Пригласить» в лобби, выход при блокировке и закрытии лобби'],
        ['setup.sql, migrations/day20_admin.sql', 'database', 'Таблицы admin_log и notifications, поля блокировки, причина скрытия пака, время разбора жалобы'],
        ['AdminTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/admin: 32 проверки']
    ],
    steps: [
        { text: 'Создал файлы дня 20: панель администратора, журнал, сервис и WebSocket уведомлений, проверку блокировок AccountGuard, скрипты колокольчика и приглашения; в базе — две новые таблицы.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 20' },
        { text: 'Журнал admin_log хранит кто, что, когда и над чем сделал (имя цели запоминается на момент действия). Уведомления notifications — кому, вид, текст, ссылка, прочитано ли. У пользователя появились поля blocked_until и block_reason, у пака — hidden_reason, у жалобы — resolved_at (для развёрнутой базы — migrations/day20_admin.sql). В базе 20 таблиц.', where: 'VS Code, файл database/setup.sql.', image: S.sql, caption: 'Таблицы admin_log и notifications' },
        { text: 'Раздел /admin с 5-го дня закрыт фильтром AuthFilter для всех, кроме администратора; в боковой панели у администратора появился пункт «Администрирование». Вкладка «Пользователи»: поиск по логину и email, фильтр по роли и «только заблокированные», смена роли прямо в таблице, кнопка «Заблокировать». Себе роль сменить и себя заблокировать нельзя.', where: 'браузер Microsoft Edge (Admin_Yuhnik), адрес http://localhost:8080/VoiceLab/admin.', image: S.users, caption: 'Вкладка «Пользователи»' },
        { text: 'VoiceMaster создал лобби ' + lobbyCode + ' и в новом блоке «Пригласить» нашёл гостя по началу логина. Поиск идёт без перезагрузки (GET /api/users/search), приглашение уходит по WebSocket лобби; одного игрока можно звать не чаще раза в 30 секунд.', where: 'второй браузер (VoiceMaster), лобби ' + lobbyCode + ', блок «Пригласить».', image: S.invite, caption: '«Пригласить» в лобби' },
        { text: 'У Viewer_01 приглашение появилось сразу, без обновления страницы: всплывающее сообщение внизу справа и счётчик ' + badge + ' на колокольчике в шапке. Уведомления приходят по WebSocket /ws/notifications, к которому подключена каждая страница вошедшего игрока.', where: 'третий браузер (Viewer_01), главная страница.', image: S.toast, caption: 'Уведомление пришло сразу' },
        { text: 'Под колокольчиком — последние уведомления; непрочитанные отмечены точкой, есть «Прочитать все». Нажатие на приглашение открыло лобби, и уведомление стало прочитанным (счётчик: ' + (gUnread || '0') + '). Отметить чужое уведомление нельзя — сервер меняет только свои.', where: 'третий браузер, панель уведомлений в шапке.', image: S.bell, caption: 'Колокольчик уведомлений' },
        { text: 'NotificationService сохраняет уведомление в базе и сразу рассылает его во все открытые вкладки получателя; кого нет на сайте, увидит его под колокольчиком при следующем входе.', where: 'VS Code, файл src/main/java/com/voicelab/service/NotificationService.java.', image: S.service, caption: 'Отправка уведомления' },
        { text: 'На странице уведомления принимает notifications.js: новое уведомление добавляется в список, обновляет счётчик и показывается всплывающим сообщением на 6 секунд. Текст выводится через textContent, поэтому HTML из него не выполнится.', where: 'VS Code, файл src/main/webapp/js/notifications.js.', image: S.bellJs, caption: 'Колокольчик на странице' },
        { text: 'Гость начал спамить в чате — администратор нажал «Заблокировать». В окне выбирается срок (1, 7, 30 дней или навсегда) и причина: без причины сервер блокировку не примет — её увидит пользователь.', where: 'браузер Microsoft Edge (Admin_Yuhnik), вкладка «Пользователи», окно блокировки.', image: S.dialog, caption: 'Окно блокировки' },
        { text: 'Блокировка в AdminController: срок и причина записываются в базу, затем пользователь сразу выходит из всех лобби и закрывается его WebSocket уведомлений; HTTP-сессии закрываются на ближайшем запросе. Действие записывается в журнал.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/AdminController.java, метод block.', image: S.block, caption: 'Блокировка на сервере' },
        { text: 'Пользователь лежит в HttpSession с момента входа, поэтому AuthController.currentUser на каждом запросе сверяет его с AccountGuard: заблокированного выпускает из сессии, новую роль подставляет без повторного входа. Так закрываются все сессии пользователя, даже восстановленные Tomcat после перезапуска.', where: 'VS Code, файл src/main/java/com/voicelab/util/AccountGuard.java.', image: S.guard, caption: 'Решения администратора — сразу' },
        { text: 'В лобби заблокированный убирается без проверки ведущего: место освобождается, его вкладки получают {"type":"blocked"} и закрываются с кодом 4403, остальным рассылается новый состав; в режиме «По ролям» его реплики прозвучат оригиналом.', where: 'VS Code, файл src/main/java/com/voicelab/lobby/LobbyManager.java, метод removeEverywhere.', image: S.remove, caption: 'Выход из всех лобби' },
        { text: 'Администратор увидел сообщение о результате: гость заблокирован на 7 дней и убран из лобби; в таблице — красная отметка со сроком и причиной.', where: 'браузер Microsoft Edge, вкладка «Пользователи».', image: S.blocked, caption: 'Пользователь заблокирован' },
        { text: 'У Viewer_01 страница лобби сразу ушла на вход с сообщением о блокировке — общий ws-client.js обрабатывает {"type":"blocked"} на любой странице.', where: 'третий браузер, адрес /login?blocked.', image: S.kickedOut, caption: 'Заблокированный вышел сразу' },
        { text: 'Войти снова нельзя, даже с верным паролем: «' + reloginText.trim() + '».', where: 'третий браузер, форма входа.', image: S.relogin, caption: 'Вход заблокирован' },
        { text: 'В лобби у ведущего гость пропал из списка игроков, в чате — запись о блокировке; игра в лобби продолжается.', where: 'второй браузер (VoiceMaster), лобби ' + lobbyCode + ', чат.', image: S.lobbyAfter, caption: 'Лобби после блокировки' },
        { text: 'Вкладка «Паки и жалобы»: паки с новыми жалобами (больше жалоб — выше) и скрытые паки. У жалобы видны причина («Авторские права», «Не работает»…), пояснение, кто и когда пожаловался; действия — «Скрыть пак» с причиной или «Отклонить жалобы».', where: 'браузер Microsoft Edge, адрес /admin?tab=packs.', image: S.queue, caption: 'Очередь жалоб' },
        { text: 'Скрытие пака: статус HIDDEN и причина, новые жалобы закрываются, автору уходит «пак скрыт модератором» с причиной, каждому пожаловавшемуся — решение по жалобе. Восстановление возвращает пак в каталог и тоже уведомляет автора; «Отклонить жалобы» сообщает пожаловавшимся, что нарушений нет.', where: 'VS Code, файл AdminController.java, метод hide.', image: S.hide, caption: 'Скрытие пака с уведомлениями' },
        { text: 'Администратор скрыл «' + hiddenTitle.trim() + '» — «' + hideFlash.trim() + '». VoiceMaster, который на него жаловался, сразу получил: «' + reporterText.trim() + '». Скрытый пак пропал из каталога (поиск по названию нашёл ' + searchHidden + ' паков) и не открывается другим, автор его видит.', where: 'второй браузер (VoiceMaster), всплывающее уведомление.', image: S.reporterToast, caption: 'Решение по жалобе пришло сразу' },
        { text: 'Жалобы на второй пак отклонены — он остался в каталоге. В очереди остался скрытый пак с причиной и кнопкой «Восстановить в каталоге».', where: 'браузер Microsoft Edge, вкладка «Паки и жалобы».', image: S.moderated, caption: 'Очередь после решений' },
        { text: 'Вкладка «Лобби»: открытые сейчас лобби — код, ведущий, пак и режим, игроки и сколько из них на связи, идёт ли раунд. «Закрыть» после подтверждения закрывает лобби у всех: комната получает статус FINISHED, идущий раунд завершается.', where: 'браузер Microsoft Edge, адрес /admin?tab=lobbies.', image: S.lobbies, caption: 'Открытые лобби' },
        { text: 'Лобби закрыто — страница VoiceMaster ушла на главную с сообщением; войти в закрытое лобби по коду больше нельзя.', where: 'второй браузер, главная страница.', image: S.closed, caption: 'Лобби закрыто администратором' },
        { text: 'Журнал действий: блокировка со сроком и причиной, скрытие пака, отклонение жалоб, закрытие лобби, разблокировка — всего ' + logRows + ' записей, новые сверху. Есть поиск по администратору и цели и фильтр по действию. Записи только добавляются — изменить их из приложения нельзя.', where: 'браузер Microsoft Edge, адрес /admin?tab=log.', image: S.log, caption: 'Журнал действий администратора' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 20 проверяет доступ к /admin, смену роли без повторного входа, блокировку (выход из лобби и уведомлений, старая сессия недействительна, вход запрещён, разблокировка), очередь жалоб, скрытие и восстановление пака с уведомлениями, отклонение жалоб, закрытие лобби, приглашение, отметки «прочитано» и журнал: все 32 проверки выполнены. Проверки дней 3–19 тоже проходят (в проверке дня 3 ожидание «панели /admin ещё нет» заменено на «панель открывается администратору»); всего на сервере 376 проверок.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/admin.', image: S.test, caption: 'Проверка администрирования и уведомлений' }
    ],
    conclusion: 'В ходе работы я сделал панель администратора и уведомления. Администратор ищет пользователей, меняет им роль и блокирует их с причиной и сроком; заблокированный сразу выходит из всех лобби и сессий и не может войти до конца срока, а новая роль действует без повторного входа. Жалобы на паки собираются в очередь: пак можно скрыть с причиной (он пропадает из каталога), восстановить или отклонить жалобы. Открытые лобби видны со списком игроков и состоянием раунда, их можно закрыть у всех сразу. Каждое действие администратора записывается в журнал. Игроки получают уведомления о приглашении в лобби, решениях модератора и лайках озвучек: уведомление сохраняется в базе, сразу приходит по WebSocket во все открытые вкладки и видно под колокольчиком со счётчиком непрочитанных. В лобби появилась кнопка «Пригласить» с поиском игрока по логину. Все 32 проверки дня 20 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day20.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day20.json'], { stdio: 'inherit' });
