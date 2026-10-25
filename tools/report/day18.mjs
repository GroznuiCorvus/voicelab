// VoiceLab — день 18 (ПР № 25): скриншоты и отчёт «отчеты/Отчет_ПР_25.docx».
//   node tools/report/day18.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs, видео C:\dev\samples\sintel_trailer-480p.mp4)
// Режим «По ролям» в трёх «браузерах»: два игрока и зритель. Сцена на трёх персонажей — третья роль без игрока звучит
// оригиналом; запись по очереди, пропуск реплики ведущим, общий просмотр с реакциями, «Сохранить в мои озвучки».
// Пак с дублями и лобби в конце удаляются.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const SAMPLE = 'C:/dev/samples/sintel_trailer-480p.mp4';
const sql = q => execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-N', '-e', q], { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();

const { browser, page: A } = await start();
A.on('dialog', d => d.accept());
async function another(user, pass) {
    const c = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ru-RU' });
    await c.grantPermissions(['microphone'], { origin: 'http://localhost:8080' });
    const p = await c.newPage();
    p.on('dialog', d => d.accept());
    p.on('console', m => { if (m.type() === 'error') console.log('  [консоль ' + user + ']', m.text()); });
    await login(p, user, pass);
    return p;
}
const S = {};
const stage = 'section[aria-labelledby=stage-title]';
const waitPhase = (P, ph, timeout = 30000) => P.waitForFunction(x => document.querySelector('[data-studio]').getAttribute('data-phase') === x, ph, { timeout });

// ---------- Структура проекта ----------
const tree = `VOICELAB
  database
    migrations/day18_roles.sql +
    setup.sql *
  src/main/java/com/voicelab
    controllers
      DubController.java +
      RoleTestServlet.java +
      LobbyWebSocket.java *
      ResultsController.java *
      TakeController.java *
    dao
      DubDAO.java +
    lobby
      RoleAssignmentService.java +
      LobbyManager.java *
      LobbyState.java *
      RoundService.java *
    models
      Pack.java *
      Round.java *
      RoundProgress.java *
  src/main/webapp
    img/icons.svg *
    js
      roles.js +
      turns.js +
      dub-replay.js +
      lobby.js *
      playback.js *
      round.js *
      studio.js *
    WEB-INF/views
      lobby.jsp *
      results.jsp *
      studio.jsp *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day18.txt'), tree);
S.tree = await code(A, 'd18_tree', '.shots/tree_day18.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const RA = 'src/main/java/com/voicelab/lobby/RoleAssignmentService.java';
S.claim = await code(A, 'd18_claim', RA, lineOf(RA, '/** Игрок берёт свободного персонажа; прежняя'), lineOf(RA, 'void fillFree(') + 7);
const LM = 'src/main/java/com/voicelab/lobby/LobbyManager.java';
S.start = await code(A, 'd18_start', LM, lineOf(LM, '* Начало игры (день 14)') - 1, lineOf(LM, 'return roundId;') + 2);
const RS = 'src/main/java/com/voicelab/lobby/RoundService.java';
S.checkTurn = await code(A, 'd18_check_turn', RS, lineOf(RS, '* Можно ли игроку записать'), lineOf(RS, 'if (l.owner.get(cur) != userId)') + 2);
S.passTurn = await code(A, 'd18_pass_turn', RS, lineOf(RS, '/** Игрок хода передаёт ход дальше'), lineOf(RS, 'private void requireTurn(') - 1);
const TC = 'src/main/java/com/voicelab/controllers/TakeController.java';
S.takeCheck = await code(A, 'd18_take_check', TC, lineOf(TC, 'RoundService.get().checkTurn(') - 1, lineOf(TC, 'RoundService.get().checkTurn(') + 4);
const TJ = 'src/main/webapp/js/turns.js';
S.follow = await code(A, 'd18_follow', TJ, lineOf(TJ, '/** Запись партнёра: видео с того же места'), lineOf(TJ, 'function stopSegment()') - 2);
S.react = await code(A, 'd18_react', RS, lineOf(RS, '/** Реакция зрителя или игрока'), lineOf(RS, 'LobbyManager.get().broadcastEach(l.code, u -> json);') + 2);
const SQ = 'database/setup.sql';
S.sql = await code(A, 'd18_sql', SQ, lineOf(SQ, '-- 18. Сохранённые озвучки'), lineOf(SQ, '-- 18. Сохранённые озвучки') + 8);

// ---------- Пак: 20 секунд трейлера Sintel, 3 персонажа, 5 реплик ----------
await login(A, 'VoiceMaster', 'user123');
await A.goto(APP + '/packs/new');
await A.setInputFiles('#videoFile', SAMPLE);
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 30000 });
await A.fill('#clipStart', '0'); await A.locator('#clipStart').dispatchEvent('change');
await A.fill('#clipEnd', '20'); await A.locator('#clipEnd').dispatchEvent('change');
await A.evaluate(() => { document.querySelector('[data-video]').currentTime = 6; });
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2);
await A.fill('#title', 'Дракон у стражей'); await A.fill('#film', 'Sintel'); await A.fill('#credit', 'Blender Foundation, лицензия CC BY');
await Promise.all([A.waitForNavigation(), A.click('[data-submit]')]);
const packId = A.url().match(/packs\/(\d+)/)[1];
const markup = { characters: [{ name: 'Страж', color: '#5b9dff' }, { name: 'Синтел', color: '#ff6fb1' }, { name: 'Дракон', color: '#ff9f43' }], lines: [
    { character: 0, start: 5.1, end: 7.6, text: 'Что привело тебя в земли стражей?' },
    { character: 1, start: 9.4, end: 11.4, text: 'Я ищу одно существо.' },
    { character: 2, start: 12.0, end: 13.4, text: 'Р-р-р!' },
    { character: 0, start: 14.0, end: 15.6, text: 'Кого-то очень дорогого?' },
    { character: 1, start: 16.4, end: 18.2, text: 'Дракона.' }] };
await A.evaluate(async ({ id, m }) => fetch('/VoiceLab/packs/markup?id=' + id, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(m) }), { id: packId, m: markup });
await A.request.post(APP + '/packs/publish', { form: { id: packId, rights: 'on' }, maxRedirects: 0 });

// ---------- Лобби: два игрока и зритель, роли ----------
await A.goto(APP + '/packs/' + packId);
await Promise.all([A.waitForNavigation(), A.click('form[action$="/lobby/new"] button')]);
const lobbyCode = A.url().split('/').pop();
await A.waitForSelector('[data-players] li');
const B = await another('Admin_Yuhnik', 'admin123');
const G = await another('Viewer_01', 'guest123');
for (const P of [B, G]) await P.goto(APP + '/lobby/' + lobbyCode);
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 3);
const everyone = [A, B, G];

await A.click('[data-settings] label:has(input[value=CHARACTER])');
await B.waitForSelector('[data-roles]:not([hidden]) [data-role-list] li');
await B.click('[data-role-list] li:nth-child(2) button');                          // Admin_Yuhnik берёт Синтел
await A.waitForFunction(() => /Admin_Yuhnik/.test(document.querySelector('[data-role-list] li:nth-child(2) .role-owner').textContent));
await B.locator('[data-roles]').scrollIntoViewIfNeeded();
S.rolesPlayer = await shot(B, 'd18_roles_player', { selector: '[data-roles]' });
const vmId = await A.getAttribute('[data-lobby]', 'data-me');
await A.selectOption('[data-role-list] li:nth-child(1) select', vmId);             // ведущий берёт Стража себе
await B.waitForFunction(() => /VoiceMaster/.test(document.querySelector('[data-role-list] li:nth-child(1) .role-owner').textContent));
await A.locator('[data-roles]').scrollIntoViewIfNeeded();
S.rolesHost = await shot(A, 'd18_roles_host', { selector: '[data-roles]' });
S.lobbyPlayers = await shot(A, 'd18_lobby_players', { selector: 'section[aria-labelledby=players-title]' });

for (const P of [B, A]) { await P.waitForSelector('[data-ready]:not([hidden])'); await P.click('[data-ready]'); }
await A.waitForFunction(() => !document.querySelector('[data-start]').disabled, null, { timeout: 15000 });
await Promise.all([...everyone.map(P => P.waitForURL(/studio/, { timeout: 20000 })), A.click('[data-start]')]);
const roundId = A.url().split('/').pop();
for (const P of everyone) await P.waitForFunction(() => document.querySelector('[data-turn-queue] li'), null, { timeout: 20000 });

// ---------- Запись по очереди ----------
async function recordTurn(P) {
    await P.waitForFunction(() => !document.querySelector('[data-record]').disabled, null, { timeout: 20000 });
    await P.click('[data-record]');
    try {
        await P.waitForFunction(() => !document.querySelector('[data-review]').hidden || document.querySelector('[data-record-status]').classList.contains('is-error'), null, { timeout: 40000 });
    } catch (e) {
        console.log('  запись не закончилась:', await P.evaluate(() => [document.querySelector('[data-record-status]').textContent,
            document.querySelector('[data-turn-status]').textContent, document.querySelector('[data-studio]').className].join(' | ')));
        throw e;
    }
    const err = await P.evaluate(() => document.querySelector('[data-record-status]').classList.contains('is-error') ? document.querySelector('[data-record-status]').textContent : '');
    if (err) throw new Error(err);
}
async function pass(P, nextIndex) {
    await P.waitForTimeout(2600);                    // дубль проигрывается сразу после записи
    await P.click('[data-next-line]');
    if (nextIndex != null) await A.waitForFunction(i => document.querySelectorAll('[data-turn-queue] li.is-current').length === 1
        && [...document.querySelectorAll('[data-turn-queue] li')].indexOf(document.querySelector('[data-turn-queue] li.is-current')) === i, nextIndex, { timeout: 15000 });
}

await B.evaluate(() => window.scrollTo(0, 0));
S.waitTurn = await shot(B, 'd18_wait_turn');
await A.waitForFunction(() => !document.querySelector('[data-record]').disabled, null, { timeout: 20000 });
const bRecDisabled = await B.isDisabled('[data-record]');
await A.click('[data-record]');
// пока VoiceMaster записывает, у Admin_Yuhnik видео идёт вместе с ним
await B.waitForFunction(() => /записывает/.test(document.querySelector('[data-turn-status]').textContent), null, { timeout: 10000 });
// видео у второго игрока ушло вперёд вместе с записывающим (часы студии больше 4 с)
await B.waitForFunction(() => parseFloat(document.querySelector('[data-clock]').textContent.split(':')[1]) > 4.2
    && /записывает/.test(document.querySelector('[data-turn-status]').textContent), null, { timeout: 10000 });
const followClock = await B.textContent('[data-clock]');
S.follow1 = await shot(B, 'd18_follow_live', { selector: stage });
await A.waitForFunction(() => !document.querySelector('[data-review]').hidden, null, { timeout: 40000 });
await A.evaluate(() => window.scrollTo(0, 0));
S.recorded = await shot(A, 'd18_recorded', { selector: stage });
await pass(A, 1);
await recordTurn(B);
await pass(B, 2);
// ход снова у ведущего — он пропускает реплику Стража, она прозвучит оригиналом
await A.waitForSelector('[data-skip-line]:not([hidden])');
await A.click('[data-skip-line]');
await A.waitForFunction(() => document.querySelectorAll('[data-turn-queue] li.is-skipped').length === 1, null, { timeout: 10000 });
await B.waitForFunction(() => !document.querySelector('[data-record]').disabled, null, { timeout: 10000 });
await G.locator('section[aria-labelledby=queue-title]').scrollIntoViewIfNeeded();
S.queue = await shot(G, 'd18_queue', { selector: 'section[aria-labelledby=queue-title]' });
const queueText = await G.textContent('[data-queue-meta]');
await recordTurn(B);
await pass(B, null);

// ---------- Совместный просмотр с реакциями ----------
await Promise.all(everyone.map(P => waitPhase(P, 'REVIEW')));
const label = await G.textContent('[data-version-label]');
await G.waitForFunction(() => document.querySelector('[data-countdown]').hidden && document.querySelector('[data-prompter-now]').textContent.length > 0, null, { timeout: 15000 });
await G.locator('[data-reactions]').scrollIntoViewIfNeeded();
for (const [P, kind] of [[G, 'laugh'], [B, 'fire'], [G, 'clap'], [A, 'heart']]) {
    await P.click(`[data-reactions] [data-kind=${kind}]`);
    await P.waitForTimeout(450);
}
await G.waitForFunction(() => document.querySelectorAll('[data-reaction-layer] .reaction-pop').length >= 3, null, { timeout: 5000 });
await G.evaluate(() => window.scrollTo(0, 0));
S.reactions = await shot(G, 'd18_reactions', { selector: stage });
// просмотр заканчивается сам — сразу итоги, голосования нет
await Promise.all(everyone.map(P => waitPhase(P, 'RESULTS', 40000)));
await A.waitForTimeout(600);
await A.click('[data-save-dub]');
await A.waitForFunction(() => document.querySelector('[data-save-dub]').getAttribute('aria-pressed') === 'true', null, { timeout: 10000 });
await A.locator('section[aria-labelledby=dub-title]').scrollIntoViewIfNeeded();
S.results = await shot(A, 'd18_results', { selector: 'section[aria-labelledby=dub-title]' });
const scores = sql('SELECT u.username, rp.score FROM voicelab_db.round_players rp JOIN voicelab_db.users u ON u.id = rp.user_id WHERE rp.round_id = ' + roundId);

// ---------- «Мои озвучки» и страница итогов ----------
await A.goto(APP + '/home?tab=dubs');
await A.waitForSelector('.pack-card');
S.dubs = await shot(A, 'd18_dubs');
await Promise.all([A.waitForNavigation(), A.click('.pack-card')]);
await A.waitForFunction(() => !document.querySelector('[data-replay]').disabled, null, { timeout: 20000 });
await A.click('[data-replay]');
await A.waitForTimeout(6500);
S.replay = await shot(A, 'd18_replay');

await A.goto(APP + '/test/roles');
S.test = await shot(A, 'd18_test', { full: true });

await B.request.post(APP + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });   // опубликованный пак удаляет администратор
sql("DELETE FROM voicelab_db.rooms WHERE join_code = '" + lobbyCode + "'");
await browser.close();
console.log('  ', label, '|', queueText, '| запись у второго игрока была закрыта:', bRecDisabled, '| очки:', scores.replace(/\r?\n/g, '; '));

const pts = s => s.split(/\r?\n/).map(r => r.split('\t')).map(([n, p]) => n + ' — ' + p).join(', ');
const spec = {
    pr: 25,
    out: 'отчеты/Отчет_ПР_25.docx',
    topic: 'Автоматизированные системы.',
    goal: 'сделать второй игровой режим — «По ролям»: игроки разбирают персонажей в лобби, озвучивают их по очереди, как в диалоге, и вместе получается одна сцена; затем общий просмотр с реакциями без голосования и сохранение озвучки в «Мои озвучки». Очередь реплик ведёт сервер; таймера на реплику нет (как и в остальных фазах с 13-го дня) — ход передаёт сам игрок, а застрявшую реплику пропускает ведущий.',
    files: [
        ['RoleAssignmentService.java (новый)', 'src/main/java/com/voicelab/lobby', 'Роли лобби: взять, отказаться, переназначить, «Случайно», раздача свободных при начале'],
        ['RoundService.java (изменён)', 'src/main/java/com/voicelab/lobby', 'Очередь реплик, ход, пропуск, выход игрока, общий просмотр, реакции, итоги без голосования'],
        ['LobbyState, LobbyManager, LobbyWebSocket (изменены)', 'lobby, controllers', 'Роли в состоянии лобби, роли раунда из лобби, новые сообщения'],
        ['DubController.java, DubDAO.java (новые); saved_dubs', 'controllers, dao, database', '«Сохранить в мои озвучки» и вкладка «Мои озвучки»'],
        ['TakeController, RoundProgress, Round (изменены)', 'controllers, models', 'Дубль — только реплика текущего хода; роли из round_players'],
        ['roles.js, turns.js, dub-replay.js (новые)', 'src/main/webapp/js', 'Панель ролей; очередь и совместная запись; пересмотр озвучки'],
        ['lobby.jsp, studio.jsp, results.jsp, studio.js, round.js, playback.js', 'src/main/webapp', 'Разметка режима, точки расширения студии, задержка у каждого дубля'],
        ['RoleTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/roles: 26 проверок через WebSocket']
    ],
    steps: [
        { text: 'Создал файлы дня 18: сервис ролей лобби, сохранённые озвучки (таблица, DAO, контроллер), скрипты roles.js, turns.js и dub-replay.js и проверочную страницу; очередь реплик добавлена в RoundService.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 18' },
        { text: 'RoleAssignmentService хранит роли лобби: персонаж → игрок. Игрок берёт свободного персонажа сам — кто первый; взяв другого, освобождает прежнего. Ведущий переназначает роль или нажимает «Случайно». Кто не выбрал, при начале игры получает свободную роль; кому не хватило — смотрит раунд зрителем.', where: 'VS Code, файл src/main/java/com/voicelab/lobby/RoleAssignmentService.java.', image: S.claim, caption: 'Выбор и раздача ролей' },
        { text: 'При начале игры в режиме «По ролям» в round_players записываются только игроки с ролью и их персонажи. Прежнее правило «игроков не больше персонажей» снято: лишние игроки — зрители, а персонажи без игрока звучат оригиналом.', where: 'VS Code, файл src/main/java/com/voicelab/lobby/LobbyManager.java, метод start.', image: S.start, caption: 'Роли раунда из лобби' },
        { text: 'Ведущий VoiceMaster создал лобби с паком «Дракон у стражей» (три персонажа) и выбрал режим «По ролям» — появилась панель ролей. Admin_Yuhnik взял Синтел; у игрока — кнопки «Взять роль» и «Отказаться». Подсказка предупреждает, что лишний персонаж прозвучит оригиналом.', where: 'второй браузер (Admin_Yuhnik), лобби ' + lobbyCode + ', раздел «Роли».', image: S.rolesPlayer, caption: 'Роли глазами игрока' },
        { text: 'Ведущий видит у каждой роли список игроков и может отдать её любому или сделать свободной; есть кнопка «Случайно». Стража ведущий взял себе, Дракон остался без игрока.', where: 'браузер Microsoft Edge (VoiceMaster), раздел «Роли».', image: S.rolesHost, caption: 'Роли глазами ведущего' },
        { text: 'В списке игроков рядом с отметкой «готов» видно, кто какого персонажа озвучивает; Viewer_01 — гость, он смотрит зрителем.', where: 'браузер Microsoft Edge, раздел «Игроки».', image: S.lobbyPlayers, caption: 'Игроки и их роли' },
        { text: 'Записать можно только реплику текущего хода: сервер проверяет её до сохранения дубля. Свою прошлую реплику после передачи хода не переписать, чужую — тем более.', where: 'VS Code, файл RoundService.java, метод checkTurn.', image: S.checkTurn, caption: 'Проверка очереди на сервере' },
        { text: 'TakeController вызывает проверку очереди перед сохранением файла: не в свой ход — ответ 409 с причиной.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/TakeController.java.', image: S.takeCheck, caption: 'Дубль только в свой ход' },
        { text: 'Студия «По ролям»: сверху — чей ход («Страж — VoiceMaster, реплика 1 из 4»), у Admin_Yuhnik кнопка записи закрыта, пока не его очередь; ниже — очередь реплик по порядку диалога.', where: 'второй браузер (Admin_Yuhnik), студия раунда ' + roundId + '.', image: S.waitTurn, caption: 'Ожидание своей очереди' },
        { text: 'Когда игрок хода начинает запись, сервер рассылает момент начала, и у остальных видео идёт с того же места вместе с ним — с уже записанными репликами партнёров; оригинал на текущей реплике приглушён.', where: 'VS Code, файл src/main/webapp/js/turns.js, функции follow и play.', image: S.follow, caption: 'Смотреть вместе с записывающим' },
        { text: 'VoiceMaster записывает реплику Стража — у Admin_Yuhnik в это же время идёт то же видео (' + followClock.split(' ')[0] + ') и суфлёр: «VoiceMaster записывает — смотрите вместе».', where: 'второй браузер, раздел «Сцена».', image: S.follow1, caption: 'Запись партнёра у второго игрока' },
        { text: 'Дубль записан: его можно прослушать и переписать, пока не нажата кнопка «Дальше». Партнёр сразу слышит новый дубль.', where: 'браузер Microsoft Edge (VoiceMaster), раздел «Сцена».', image: S.recorded, caption: 'Свой дубль до передачи хода' },
        { text: '«Дальше» передаёт ход; ведущий может пропустить застрявшую реплику — она прозвучит оригиналом. Если игрок выйдет посреди записи, его оставшиеся реплики пропускаются сами, и раунд идёт дальше. Когда очередь пройдена, начинается общий просмотр.', where: 'VS Code, файл RoundService.java, методы passTurn, skipLine, membersChanged и advance.', image: S.passTurn, caption: 'Ход, пропуск и выход игрока' },
        { text: 'Очередь глазами зрителя: записанные реплики, пропущенная ведущим (оригинал) и текущая. Реплики Дракона в очереди нет — у него нет игрока, он звучит оригиналом (' + queueText + ').', where: 'третий браузер (Viewer_01, зритель), раздел «Очередь реплик».', image: S.queue, caption: 'Очередь реплик' },
        { text: 'Последняя реплика записана — у всех начался совместный просмотр одной общей озвучки («' + label + '»). Реакции — значками (по правилам дизайна без эмодзи): они всплывают над видео у всех с ником автора.', where: 'третий браузер (Viewer_01), раздел «Сцена».', image: S.reactions, caption: 'Общий просмотр с реакциями' },
        { text: 'Реакцию сервер принимает только во время просмотра и итогов и только от участника лобби, не чаще раза в 0,4 с; всем рассылается {"type":"reaction"}, счётчик идёт в итоги.', where: 'VS Code, файл RoundService.java, метод react.', image: S.react, caption: 'Реакции на сервере' },
        { text: 'Просмотр закончился — сразу итоги, без голосования: кто кого озвучивал, сколько реплик, Дракон — оригинальный голос, счётчик реакций. VoiceMaster нажал «Сохранить в мои озвучки». Очки: ' + pts(scores) + ' (очко получает тот, кто озвучил все реплики своего персонажа; у VoiceMaster одну пропустил ведущий).', where: 'браузер Microsoft Edge, раздел «Общая озвучка».', image: S.results, caption: 'Итоги «По ролям»' },
        { text: 'Сохранённые озвучки — таблица saved_dubs (для развёрнутой базы — migrations/day18_roles.sql).', where: 'VS Code, файл database/setup.sql.', image: S.sql, caption: 'Таблица saved_dubs' },
        { text: 'Озвучка появилась во вкладке «Мои озвучки» на главной; карточка ведёт к итогам раунда.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home?tab=dubs.', image: S.dubs, caption: 'Вкладка «Мои озвучки»' },
        { text: 'Страница итогов раунда «По ролям»: общую озвучку можно пересмотреть — сцена и дубли обоих игроков поверх приглушённого оригинала, каждый со своей задержкой микрофона; рядом — кто кого озвучивал и таблица лидеров лобби.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/results/' + roundId + '.', image: S.replay, caption: 'Пересмотр общей озвучки' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 18 через WebSocket проходит выбор ролей, раунд «три персонажа — два игрока» с записью по очереди, переписыванием, пропуском, выходом игрока, реакциями, итогами без голосования и сохранением, и раунд «три игрока — два персонажа»: все 26 проверок выполнены успешно. Проверки дней 3–17 (285) также проходят; тесты дней 14 и 15 обновлены под новые правила ролей.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/roles.', image: S.test, caption: 'Проверка режима «По ролям»' }
    ],
    conclusion: 'В ходе работы я сделал режим «По ролям». В лобби игроки сами разбирают персонажей пака, ведущий может переназначить роли или раздать их случайно; если игроков больше, чем персонажей, лишние смотрят раунд зрителями, если меньше — свободные персонажи звучат оригинальным голосом. Запись идёт по очереди диалога: сервер ведёт очередь реплик и принимает дубль только от игрока, чей персонаж сейчас говорит; остальные смотрят видео вместе с ним и сразу слышат записанные реплики партнёров. Свою реплику можно переписать, пока ход не передан. Таймера на реплику нет, как и в других фазах игры: ход передаёт сам игрок, застрявшую реплику пропускает ведущий, а реплики вышедшего игрока пропускаются автоматически — раунд не останавливается. Итог — одна общая озвучка, совместный просмотр с реакциями без голосования и кнопка «Сохранить в мои озвучки», после которой озвучка появляется на главной во вкладке «Мои озвучки» и её можно пересмотреть. Все 26 проверок дня 18 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day18.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day18.json'], { stdio: 'inherit' });
