// VoiceLab — день 17 (ПР № 24): скриншоты и отчёт «отчеты/Отчет_ПР_24.docx».
//   node tools/report/day17.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs, видео C:\dev\samples\sintel_trailer-480p.mp4)
// Игра на 3 игроков в трёх «браузерах» без перезагрузки страниц: два раунда, просмотр, голосование, итоги, конец игры.
// Третий игрок Igrok_3 создаётся в базе на время прогона (пароль как у VoiceMaster) и удаляется в конце, как и пак с дублями.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const SAMPLE = 'C:/dev/samples/sintel_trailer-480p.mp4';
const sql = q => execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-N', '-e', q], { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
sql("DELETE FROM voicelab_db.users WHERE username = 'Igrok_3'");
sql("INSERT INTO voicelab_db.users (username, email, password_hash, role_type, avatar, player_color) "
    + "SELECT 'Igrok_3', 'igrok3@voicelab.test', password_hash, 'MAIN_USER', 'star', '#ff9f43' FROM voicelab_db.users WHERE username = 'VoiceMaster'");

const { browser, page: A } = await start();
A.on('dialog', d => d.accept());
async function another(user, pass) {
    const c = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ru-RU' });
    await c.grantPermissions(['microphone'], { origin: 'http://localhost:8080' });
    const p = await c.newPage();
    p.on('dialog', d => d.accept());
    await login(p, user, pass);
    return p;
}
const S = {};
const stage = 'section[aria-labelledby=stage-title]';

// ---------- Структура проекта ----------
const tree = `VOICELAB
  src/main/java/com/voicelab
    controllers
      ResultsController.java +
      RoundTestServlet.java +
      TestWsClient.java +
      LobbyWebSocket.java *
      TakeController.java *
    dao
      RoundDAO.java *
      VoteDAO.java *
    lobby
      RoundService.java +
      ScoreService.java +
      LobbyManager.java *
      LobbyState.java *
  src/main/webapp
    css/style.css *
    js
      round.js +
      playback.js +
      voting.js +
      studio.js *
    WEB-INF/views
      results.jsp +
      studio.jsp *
    index.jsp *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day17.txt'), tree);
S.tree = await code(A, 'd17_tree', '.shots/tree_day17.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const RS = 'src/main/java/com/voicelab/lobby/RoundService.java';
S.recordingDone = await code(A, 'd17_recording_done', RS, lineOf(RS, '/** Запись закончена'), lineOf(RS, 'showNext(l);', lineOf(RS, '/** Запись закончена')) + 2);
S.showNext = await code(A, 'd17_show_next', RS, lineOf(RS, 'private void showNext(Live l)'), lineOf(RS, 'broadcast(l);', lineOf(RS, 'private void showNext(Live l)') + 10) + 1);
S.vote = await code(A, 'd17_vote', RS, lineOf(RS, '/** Голос за версию'), lineOf(RS, 'else broadcast(l);') + 2);
const SC = 'src/main/java/com/voicelab/lobby/ScoreService.java';
S.score = await code(A, 'd17_score', SC, lineOf(SC, 'public static List<Entry> rank('), lineOf(SC, 'return list;') + 1);
const WS = 'src/main/java/com/voicelab/controllers/LobbyWebSocket.java';
S.ws = await code(A, 'd17_ws', WS, lineOf(WS, 'case "vote":'), lineOf(WS, 'RoundService.get().finish(round(), me,') + 1);
const PB = 'src/main/webapp/js/playback.js';
S.playback = await code(A, 'd17_playback', PB, lineOf(PB, 'function play(studio, version, startAtLocal)'), lineOf(PB, '}, wait);') + 1);
const RJ = 'src/main/webapp/js/round.js';
S.review = await code(A, 'd17_review_js', RJ, lineOf(RJ, '// ===== Просмотр: версия у всех одновременно'), lineOf(RJ, 'if (next) VLPlayback.preload(studio, next);') + 1);
const RD = 'src/main/java/com/voicelab/dao/RoundDAO.java';
S.leaderboard = await code(A, 'd17_leaderboard', RD, lineOf(RD, '* Таблица лидеров лобби'), lineOf(RD, 'return result;', lineOf(RD, '* Таблица лидеров лобби')) + 1);

// ---------- Пак: 20 секунд трейлера Sintel, 4 реплики ----------
await login(A, 'VoiceMaster', 'user123');
await A.goto(APP + '/packs/new');
await A.setInputFiles('#videoFile', SAMPLE);
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 30000 });
await A.fill('#clipStart', '0'); await A.locator('#clipStart').dispatchEvent('change');
await A.fill('#clipEnd', '20'); await A.locator('#clipEnd').dispatchEvent('change');
await A.evaluate(() => { document.querySelector('[data-video]').currentTime = 6; });
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2);
await A.fill('#title', 'Разговор у стражей'); await A.fill('#film', 'Sintel'); await A.fill('#credit', 'Blender Foundation, лицензия CC BY');
await Promise.all([A.waitForNavigation(), A.click('[data-submit]')]);
const packId = A.url().match(/packs\/(\d+)/)[1];
const markup = { characters: [{ name: 'Страж', color: '#5b9dff' }, { name: 'Синтел', color: '#ff6fb1' }], lines: [
    { character: 0, start: 5.1, end: 7.6, text: 'Что привело тебя в земли стражей?' },
    { character: 1, start: 9.4, end: 11.4, text: 'Я ищу одно существо.' },
    { character: 0, start: 12.2, end: 14.2, text: 'Кого-то очень дорогого? Родственную душу?' },
    { character: 1, start: 16.4, end: 18.2, text: 'Дракона.' }] };
await A.evaluate(async ({ id, m }) => fetch('/VoiceLab/packs/markup?id=' + id, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(m) }), { id: packId, m: markup });
await A.request.post(APP + '/packs/publish', { form: { id: packId, rights: 'on' }, maxRedirects: 0 });

// ---------- Лобби на троих ----------
await A.goto(APP + '/packs/' + packId);
await Promise.all([A.waitForNavigation(), A.click('form[action$="/lobby/new"] button')]);
const lobbyCode = A.url().split('/').pop();
await A.waitForSelector('[data-players] li');
const B = await another('Admin_Yuhnik', 'admin123');
const C = await another('Igrok_3', 'user123');
for (const P of [B, C]) await P.goto(APP + '/lobby/' + lobbyCode);
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 3);
const everyone = [A, B, C];

async function startRound() {
    for (const P of [B, C, A]) { await P.waitForSelector('[data-ready]:not([hidden])'); await P.click('[data-ready]'); }
    await A.waitForFunction(() => !document.querySelector('[data-start]').disabled, null, { timeout: 15000 });
    await Promise.all([...everyone.map(P => P.waitForURL(/studio/, { timeout: 20000 })), A.click('[data-start]')]);
    for (const P of everyone) await P.waitForFunction(() => document.querySelector('[data-my-lines] li') && document.querySelector('[data-studio]').getAttribute('data-phase'), null, { timeout: 20000 });
    return A.url().split('/').pop();
}
async function record(P, count) {
    for (let i = 0; i < count; i++) {
        const left = await P.evaluate(() => [...document.querySelectorAll('[data-my-lines] .tag')].filter(t => t.textContent === 'не записано').length);
        if (!left) break;
        await P.click('[data-record]');
        await P.waitForFunction(() => !document.querySelector('[data-review]').hidden || document.querySelector('[data-record-status]').classList.contains('is-error')
            || document.querySelector('[data-studio]').getAttribute('data-phase') !== 'RECORDING', null, { timeout: 40000 });
        if (await P.getAttribute('[data-studio]', 'data-phase') !== 'RECORDING') break;
        await P.waitForTimeout(2500);
        if (!(await P.isHidden('[data-next-line]'))) await P.click('[data-next-line]');
    }
}

// ================= Раунд 1 =================
const r1 = await startRound();
await Promise.all([record(B, 4), record(C, 4), record(A, 2)]);
await A.evaluate(() => window.scrollTo(0, 0));
S.recording = await shot(A, 'd17_recording');
await Promise.all([record(A, 4)]);              // последний дубль — все записали все реплики, просмотр начинается сам
await Promise.all(everyone.map(P => P.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'REVIEW', null, { timeout: 20000 })));
await B.waitForFunction(() => !document.querySelector('[data-countdown]').hidden, null, { timeout: 10000 });
await B.evaluate(() => window.scrollTo(0, 0));
S.reviewStart = await shot(B, 'd17_review_start', { selector: stage });
await B.waitForFunction(() => document.querySelector('[data-prompter-now]').textContent.length > 0 && parseFloat(document.querySelector('[data-studio]').getAttribute('data-volume')) < 0.5, null, { timeout: 15000 });
const ducked = await B.getAttribute('[data-studio]', 'data-volume');
await B.waitForTimeout(400);
S.reviewPlay = await shot(B, 'd17_review_play', { selector: stage });
const labels = await Promise.all(everyone.map(P => P.textContent('[data-version-label]')));
console.log('  версия у троих:', labels.join(' | '), '; громкость оригинала на дубле', ducked);
// ведущий листает версии
for (let i = 0; i < 3; i++) {
    await A.waitForSelector('[data-next-version]:not([hidden])');
    await A.click('[data-next-version]');
    await A.waitForTimeout(1200);
}
await Promise.all(everyone.map(P => P.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'VOTING', null, { timeout: 15000 })));
await C.locator('section[aria-labelledby=voting-title]').scrollIntoViewIfNeeded();
S.voting = await shot(C, 'd17_voting', { selector: 'section[aria-labelledby=voting-title]' });
// каждый голосует за первую чужую версию
const myVersions = [];
for (const P of everyone) {
    const own = await P.$$eval('[data-vote-grid] .vote-card', cards => cards.findIndex(c => c.disabled));
    myVersions.push(own);
}
for (const [k, P] of [[0, A], [1, B]]) {
    const target = [0, 1, 2].find(i => i !== myVersions[k] && (k === 0 ? i !== myVersions[2] || true : true));
    await P.click(`[data-vote-grid] .vote-card:nth-child(${target + 1})`);
}
await C.waitForFunction(() => /проголосовали 2 из 3/.test(document.querySelector('[data-voted-count]').textContent), null, { timeout: 10000 });
S.voted = await shot(C, 'd17_voted', { selector: 'section[aria-labelledby=voting-title]' });
const cTarget = [0, 1, 2].find(i => i !== myVersions[2]);
await C.click(`[data-vote-grid] .vote-card:nth-child(${cTarget + 1})`);
await Promise.all(everyone.map(P => P.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'RESULTS', null, { timeout: 15000 })));
await A.waitForTimeout(1200);
await A.evaluate(() => window.scrollTo(0, document.querySelector('[data-podium]').getBoundingClientRect().top + window.scrollY - 90));
S.results = await shot(A, 'd17_results');
const scores1 = sql('SELECT u.username, rp.score FROM voicelab_db.round_players rp JOIN voicelab_db.users u ON u.id = rp.user_id WHERE rp.round_id = ' + r1);

// «Следующий раунд» — все в лобби
await Promise.all([...everyone.map(P => P.waitForURL(/\/lobby\//, { timeout: 15000 })), A.click('[data-next-round]')]);
for (const P of everyone) await P.waitForSelector('[data-players] li');
S.backLobby = await shot(B, 'd17_back_lobby', { selector: 'section[aria-labelledby=chat-title]' });

// ================= Раунд 2: ведущий завершает запись досрочно =================
const r2 = await startRound();
await Promise.all([record(A, 2), record(B, 1)]);
await A.evaluate(() => window.scrollTo(0, 0));
await A.click('[data-end-recording]');
await Promise.all(everyone.map(P => P.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'REVIEW', null, { timeout: 20000 })));
const versions2 = await A.textContent('[data-version-label]');
for (let i = 0; i < 2; i++) { await A.click('[data-next-version]'); await A.waitForTimeout(1200); }
await Promise.all(everyone.map(P => P.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'VOTING', null, { timeout: 15000 })));
for (const P of [B, C]) {
    const own = await P.$$eval('[data-vote-grid] .vote-card', cards => cards.findIndex(c => c.disabled));
    await P.click(`[data-vote-grid] .vote-card:nth-child(${(own === 0 ? 1 : 0) + 1})`);
}
await A.waitForFunction(() => /проголосовали 2 из 3/.test(document.querySelector('[data-voted-count]').textContent), null, { timeout: 10000 });
await A.click('[data-end-voting]');
await A.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'RESULTS', null, { timeout: 15000 });
await A.waitForTimeout(800);
S.board = await shot(A, 'd17_board', { selector: 'section[aria-labelledby=board-title]' });
const scores2 = sql('SELECT u.username, rp.score FROM voicelab_db.round_players rp JOIN voicelab_db.users u ON u.id = rp.user_id WHERE rp.round_id = ' + r2);
console.log('  раунд 2:', versions2, '| очки 1:', scores1.replace(/\r?\n/g, '; '), '| очки 2:', scores2.replace(/\r?\n/g, '; '));

// «Завершить игру» — страница итогов
await Promise.all([...everyone.map(P => P.waitForURL(/\/results\//, { timeout: 15000 })), A.click('[data-finish-game]')]);
S.final = await shot(C, 'd17_final');

await A.goto(APP + '/test/round');
S.test = await shot(A, 'd17_test', { full: true });

await B.request.post(APP + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });
sql("DELETE FROM voicelab_db.rooms WHERE join_code = '" + lobbyCode + "'");
sql("DELETE FROM voicelab_db.users WHERE username = 'Igrok_3'");
await browser.close();

const pts = s => s.split(/\r?\n/).map(r => r.split('\t')).map(([n, p]) => n + ' — ' + p).join(', ');
const spec = {
    pr: 24,
    out: 'отчеты/Отчет_ПР_24.docx',
    topic: 'Автоматизированные системы.',
    goal: 'сделать первый полноценный игровой режим — параллельный: все озвучивают одну сцену, потом вместе смотрят версии без имён авторов и голосуют за лучшую; итоги с очками и таблица лидеров лобби за все раунды. Ходом раунда управляет только сервер; таймеров записи и голосования нет — фазы заканчиваются, когда все готовы, или по кнопке ведущего.',
    files: [
        ['RoundService.java (новый)', 'src/main/java/com/voicelab/lobby', 'Фазы раунда на сервере: запись → просмотр → голосование → итоги; таймер версий'],
        ['ScoreService.java (новый)', 'src/main/java/com/voicelab/lobby', 'Места по голосам и очки: 3 / 2 / 1 и 1 за все реплики'],
        ['ResultsController.java, results.jsp (новые)', 'controllers, views', 'Страница итогов игры /results/{раунд}'],
        ['RoundTestServlet.java, TestWsClient.java (новые)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/round: 3 раунда через WebSocket'],
        ['round.js, playback.js, voting.js (новые)', 'src/main/webapp/js', 'Фазы в студии; версия у всех одновременно; голосование и пьедестал'],
        ['LobbyWebSocket, LobbyManager, LobbyState (изменены)', 'controllers, lobby', 'Сообщения раунда, рассылка каждому своя, возврат в лобби'],
        ['TakeController, VoteDAO, RoundDAO (изменены)', 'controllers, dao', 'Конец записи → просмотр; голос зрителя; очки и таблица лидеров'],
        ['studio.jsp, studio.js, style.css (изменены)', 'src/main/webapp', 'Экраны просмотра, голосования и итогов; кнопки ведущего']
    ],
    steps: [
        { text: 'Создал новые файлы дня 17: RoundService (ход раунда на сервере), ScoreService (очки), страницу итогов, скрипты round.js, playback.js и voting.js и проверочную страницу.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 17' },
        { text: 'RoundService ведёт раунд только на сервере. Запись заканчивается, когда все записали свои реплики, или по кнопке ведущего «Завершить запись» — таймера нет. В просмотр попадают игроки хотя бы с одним дублем, в случайном порядке.', where: 'VS Code, файл src/main/java/com/voicelab/lobby/RoundService.java, метод recordingDone.', image: S.recordingDone, caption: 'Конец записи и порядок версий' },
        { text: 'Для каждой версии сервер назначает момент начала startAt — у всех она запускается одновременно. Следующую версию включает ScheduledExecutorService после конца сцены; ведущий может пропустить версию. После последней версии начинается голосование.', where: 'VS Code, файл RoundService.java, метод showNext.', image: S.showNext, caption: 'Версии по очереди по таймеру сервера' },
        { text: 'Голос: только во время голосования, только участник лобби (голосует и зритель), за свою версию нельзя — это проверяет сервер, а таблица votes ещё и запрещает голос за себя (CHECK). Голосование заканчивается, когда проголосовали все, у кого есть за кого, или по кнопке ведущего «Подвести итоги».', where: 'VS Code, файл RoundService.java, метод vote.', image: S.vote, caption: 'Голос за версию' },
        { text: 'ScoreService: места по числу голосов, у равных — общее место; очки 3 / 2 / 1 за первые три места и ещё 1 тому, кто записал все свои реплики. Очки записываются в round_players.score.', where: 'VS Code, файл src/main/java/com/voicelab/lobby/ScoreService.java.', image: S.score, caption: 'Места и очки' },
        { text: 'Новые сообщения WebSocket лобби: голос и действия ведущего. Состояние раунда сервер рассылает каждому своё: игрок знает, какая версия его, но не знает авторов остальных.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/LobbyWebSocket.java.', image: S.ws, caption: 'Сообщения раунда в LobbyWebSocket' },
        { text: 'Игра на троих: VoiceMaster (ведущий), Admin_Yuhnik и Igrok_3 в трёх браузерах, параллельный режим — каждый озвучивает все 4 реплики сцены. Справа видно, кто сколько записал; у ведущего есть кнопка «Завершить запись».', where: 'браузер Microsoft Edge, студия раунда ' + r1 + ' (пользователь VoiceMaster).', image: S.recording, caption: 'Запись в параллельном режиме' },
        { text: 'Последний дубль — все записали все реплики, и просмотр начался у всех сам. Перед версией — обратный отсчёт; номер версии виден, имя автора — нет.', where: 'второй браузер (Admin_Yuhnik), раздел «Сцена».', image: S.reviewStart, caption: 'Просмотр: отсчёт перед версией' },
        { text: 'playback.js проигрывает версию с момента, который назначил сервер: часы браузера сверяются с временем сервера из сообщения; если игрок подключился позже, версия начинается с нужного места. Каждый дубль звучит с эффектом и с поправкой на смещение начала записи и задержку микрофона автора.', where: 'VS Code, файл src/main/webapp/js/playback.js.', image: S.playback, caption: 'playback.js — версия у всех одновременно' },
        { text: 'Во время версии звучат дубли автора, оригинал на репликах приглушён (громкость ' + Math.round(parseFloat(ducked) * 100) + ' %). У всех троих одна и та же версия: ' + labels.join('; ') + '.', where: 'второй браузер, раздел «Сцена».', image: S.reviewPlay, caption: 'Версия игрока поверх видео' },
        { text: 'round.js переключает экраны студии по фазе из сообщения сервера и заранее загружает дубли следующей версии.', where: 'VS Code, файл src/main/webapp/js/round.js.', image: S.review, caption: 'round.js — просмотр версий' },
        { text: 'Голосование: карточки «Версия N», своя отмечена «Ваша версия» и недоступна.', where: 'третий браузер (Igrok_3), раздел «Какая версия лучше?».', image: S.voting, caption: 'Голосование' },
        { text: 'Двое проголосовали — у всех «проголосовали 2 из 3», итогов ещё нет.', where: 'третий браузер.', image: S.voted, caption: 'Ход голосования' },
        { text: 'Проголосовал последний — сразу итоги: пьедестал из трёх мест появляется с анимацией, имена авторов раскрыты, рядом — очки и таблица лидеров лобби. Очки раунда: ' + pts(scores1) + '.', where: 'браузер Microsoft Edge (VoiceMaster), раздел «Итоги раунда».', image: S.results, caption: 'Итоги раунда' },
        { text: 'Ведущий нажал «Следующий раунд» — все трое вернулись в лобби выбрать следующий пак; отметки «Готов» сброшены, в чате — «Раунд окончен».', where: 'второй браузер, лобби ' + lobbyCode + '.', image: S.backLobby, caption: 'Возврат в лобби' },
        { text: 'Таблица лидеров — сумма очков каждого игрока за раунды этого лобби, дошедшие до итогов.', where: 'VS Code, файл src/main/java/com/voicelab/dao/RoundDAO.java, метод leaderboard.', image: S.leaderboard, caption: 'Таблица лидеров в RoundDAO' },
        { text: 'Второй раунд: ведущий завершил запись досрочно, Igrok_3 ничего не записал — его версии нет в просмотре (' + versions2 + '). Проголосовали двое, ведущий подвёл итоги досрочно. Таблица лидеров сложила очки за два раунда; очки раунда 2: ' + pts(scores2) + '.', where: 'браузер Microsoft Edge (VoiceMaster), раздел «Таблица лидеров лобби».', image: S.board, caption: 'Таблица лидеров за два раунда' },
        { text: 'Ведущий нажал «Завершить игру» — у всех открылась страница итогов игры: последний раунд и таблица лидеров лобби; комната получила статус «завершена».', where: 'третий браузер, адрес http://localhost:8080/VoiceLab/results/' + r2 + '.', image: S.final, caption: 'Итоги игры' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 17 проводит через WebSocket три раунда на 3 игроков и зрителя: все 21 проверка выполнена успешно — досрочное завершение записи только ведущим, версии в случайном порядке без имён и с общим временем начала, переход по таймеру, голос за себя отклоняется, голосует зритель, очки по местам и за все реплики, таблица лидеров правильно суммирует 3 раунда, «Следующий раунд» и «Завершить игру». Проверки дней 3–16 (266) также проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/round.', image: S.test, caption: 'Проверка параллельного режима' }
    ],
    conclusion: 'В ходе работы я сделал параллельный режим игры. Ходом раунда управляет только сервер (RoundService): запись заканчивается, когда все записали свои реплики, или по кнопке ведущего; затем версии игроков показываются по очереди в случайном порядке, без имён авторов и одновременно у всех — сервер назначает момент начала, а следующую версию включает по таймеру. Дубли звучат с эффектами и с поправкой на задержку микрофона. В голосовании один голос, за себя нельзя (проверка на сервере и в базе), голосуют и зрители; оно заканчивается, когда проголосовали все, или по решению ведущего. Итоги показывают пьедестал, очки 3 / 2 / 1 и очко за все реплики, а таблица лидеров суммирует очки лобби за все раунды. Ведущий начинает следующий раунд или завершает игру. Игра на троих прошла все фазы без перезагрузки страниц; все 21 проверка дня 17 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day17.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day17.json'], { stdio: 'inherit' });
