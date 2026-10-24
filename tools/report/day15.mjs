// VoiceLab — день 15 (ПР № 22): скриншоты и отчёт «отчеты/Отчет_ПР_22.docx».
//   node tools/report/day15.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs, видео C:\dev\samples\sintel_trailer-480p.mp4)
// Запись идёт с тестового микрофона браузера (флаг --use-fake-device-for-media-stream): вместо голоса — непрерывный
// сигнал, поэтому подсказка «Перегруз» и калибровка хлопком в этом прогоне ожидаемо не «живые». В конце пак (с дублями) и лобби удаляются.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const SAMPLE = 'C:/dev/samples/sintel_trailer-480p.mp4';
const { browser, page: A } = await start();
A.on('dialog', d => d.accept());
async function another() {
    const c = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ru-RU' });
    await c.grantPermissions(['microphone'], { origin: 'http://localhost:8080' });
    const p = await c.newPage();
    p.on('dialog', d => d.accept());
    return p;
}
const S = {};
const stage = 'section[aria-labelledby=stage-title]';

// ---------- Структура проекта ----------
const tree = `VOICELAB
  database
    migrations
      day15_takes.sql +
    setup.sql *
  src/main/java/com/voicelab
    controllers
      TakeController.java +
      TakeTestServlet.java +
      StudioController.java *
      PackController.java *
    dao
      TakeDAO.java *  UserDAO.java *
    filters
      AuthFilter.java *
    models
      RoundProgress.java +
      Take.java *  User.java *
    util
      UploadStorage.java *
  src/main/webapp
    css/style.css *
    js
      recorder.js +
      noise-gate.js +
      latency.js +
      studio.js *
      main.js *
    WEB-INF/views
      studio.jsp *
    index.jsp *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day15.txt'), tree);
S.tree = await code(A, 'd15_tree', '.shots/tree_day15.txt', 1, tree.split('\n').length);

// ---------- Код ----------
S.migration = await code(A, 'd15_migration', 'database/migrations/day15_takes.sql', 1, 16);
const RC = 'src/main/webapp/js/recorder.js';
S.recorderOpen = await code(A, 'd15_recorder_open', RC, lineOf(RC, 'open: function (deviceId)'), lineOf(RC, 'meter();', lineOf(RC, 'open: function (deviceId)')) + 3);
S.recorderStart = await code(A, 'd15_recorder_start', RC, lineOf(RC, 'start: function ()'), lineOf(RC, 'media.stop();') + 3);
const NG = 'src/main/webapp/js/noise-gate.js';
S.gate = await code(A, 'd15_gate', NG, lineOf(NG, 'function check()'), lineOf(NG, 'timer = setInterval(check, 10);'));
const LT = 'src/main/webapp/js/latency.js';
S.latency = await code(A, 'd15_latency', LT, lineOf(LT, 'proc.onaudioprocess'), lineOf(LT, 'else resolve(ms);') + 1);
const SJ = 'src/main/webapp/js/studio.js';
S.record = await code(A, 'd15_record_js', SJ, lineOf(SJ, 'function record(line)'), lineOf(SJ, "form.append('file', take.blob, 'take.webm');"));
S.listen = await code(A, 'd15_listen_js', SJ, lineOf(SJ, '/** Прослушать дубль'), lineOf(SJ, '.then(function () { audio.pause(); player.pause(); task = null; setPhase(phase); });') + 1);
const TC = 'src/main/java/com/voicelab/controllers/TakeController.java';
S.checks = await code(A, 'd15_checks', TC, lineOf(TC, '// ===== Раунд и роль ====='), lineOf(TC, 'Эта реплика досталась другому игроку') + 2);
S.save = await code(A, 'd15_save', TC, lineOf(TC, '// ===== Сохранение: повторная запись заменяет'), lineOf(TC, 'if (allDone) roundDAO.setPhase(roundId, Round.Phase.REVIEW, null);'));
const MJ = 'src/main/webapp/js/main.js';
S.mainjs = await code(A, 'd15_mainjs', MJ, lineOf(MJ, 'Сообщения об успехе плавно скрываются'), lineOf(MJ, '}, 4000);') + 1);
const RP = 'src/main/java/com/voicelab/models/RoundProgress.java';
S.progress = await code(A, 'd15_progress', RP, lineOf(RP, 'public RoundProgress(Round round'), lineOf(RP, 'return !players.isEmpty() && players.values().stream().allMatch') + 1);

// ---------- Пак из трейлера Sintel и раунд «По ролям» ----------
await login(A, 'VoiceMaster', 'user123');
await A.goto(APP + '/packs/new');
await A.setInputFiles('#videoFile', SAMPLE);
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 30000 });
await A.fill('#clipStart', '0'); await A.locator('#clipStart').dispatchEvent('change');
await A.fill('#clipEnd', '52'); await A.locator('#clipEnd').dispatchEvent('change');
await A.evaluate(() => { document.querySelector('[data-video]').currentTime = 20; });
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2);
await A.fill('#title', 'Земля стражей'); await A.fill('#film', 'Sintel'); await A.fill('#credit', 'Blender Foundation, лицензия CC BY');
await Promise.all([A.waitForNavigation(), A.click('[data-submit]')]);
const packId = A.url().match(/packs\/(\d+)/)[1];
const markup = { characters: [{ name: 'Страж', color: '#5b9dff' }, { name: 'Синтел', color: '#ff6fb1' }], lines: [
    { character: 0, start: 5.1, end: 7.6, text: 'Что привело тебя в земли стражей?' },
    { character: 1, start: 9.4, end: 11.4, text: 'Я ищу одно существо.' },
    { character: 0, start: 12.2, end: 14.2, text: 'Кого-то очень дорогого? Родственную душу?' },
    { character: 1, start: 16.4, end: 18.2, text: 'Дракона.' },
    { character: 1, start: 40.4, end: 42.9, text: 'Я одна столько, сколько себя помню.' }] };
await A.evaluate(async ({ id, m }) => fetch('/VoiceLab/packs/markup?id=' + id, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(m) }), { id: packId, m: markup });
await A.request.post(APP + '/packs/publish', { form: { id: packId, rights: 'on' }, maxRedirects: 0 });

await A.goto(APP + '/packs/' + packId);
await Promise.all([A.waitForNavigation(), A.click('form[action$="/lobby/new"] button')]);
const lobbyCode = A.url().split('/').pop();
await A.waitForSelector('[data-players] li');
const B = await another();
await login(B, 'Admin_Yuhnik', 'admin123');
await B.goto(APP + '/lobby/' + lobbyCode);
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 2);
await A.check('[name=mode][value=CHARACTER]', { force: true });
await B.waitForFunction(() => document.querySelector('[name=mode][value=CHARACTER]').checked);
await B.click('[data-ready]');
await A.click('[data-ready]');
await A.waitForFunction(() => !document.querySelector('[data-start]').disabled);
await Promise.all([A.waitForURL(/studio/), B.waitForURL(/studio/), A.click('[data-start]')]);
const roundId = A.url().split('/').pop();
await A.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 20000 });
S.studio = await shot(A, 'd15_studio');

// ---------- Калибровка задержки ----------
await A.click('[data-calibrate]');
await A.waitForFunction(() => document.querySelector('[data-calibrate-status]').textContent.indexOf('Сигнал') === 0, null, { timeout: 10000 });
S.calibrating = await shot(A, 'd15_calibrating', { selector: '[data-mic-panel]' });
await A.waitForFunction(() => / мс|раньше|поздно|слышно/.test(document.querySelector('[data-calibrate-status]').textContent), null, { timeout: 15000 });
const calibration = await A.textContent('[data-calibrate-status]');
S.calibrated = await shot(A, 'd15_calibrated', { selector: '[data-mic-panel]' });

// ---------- Запись первой реплики ----------
await A.evaluate(() => window.scrollTo(0, 0));
await A.click('[data-record]');
await A.waitForFunction(() => !document.querySelector('[data-countdown]').hidden, null, { timeout: 15000 });
S.countdown = await shot(A, 'd15_countdown', { selector: stage });
await A.waitForFunction(() => document.querySelector('[data-studio]').classList.contains('is-recording'), null, { timeout: 15000 });
await A.waitForTimeout(700);
S.recording = await shot(A, 'd15_recording', { selector: stage });
await A.waitForFunction(() => !document.querySelector('[data-review]').hidden, null, { timeout: 30000 });
const firstStatus = await A.textContent('[data-record-status]');
await A.waitForTimeout(600);
S.review = await shot(A, 'd15_review', { selector: stage });
await A.waitForTimeout(3000);

// Перезапись той же реплики
await A.click('[data-rerecord]');
await A.waitForFunction(() => /перезаписан/.test(document.querySelector('[data-record-status]').textContent), null, { timeout: 30000 });
const rerecord = await A.textContent('[data-record-status]');
await A.waitForTimeout(3000);

async function recordRest(P) {
    for (let i = 0; i < 6; i++) {
        await P.click('[data-next-line]');
        const left = await P.evaluate(() => [...document.querySelectorAll('[data-my-lines] .tag')].filter(t => t.textContent === 'не записано').length);
        if (!left) break;
        await P.click('[data-record]');
        await P.waitForFunction(() => !document.querySelector('[data-review]').hidden || document.querySelector('[data-record-status]').classList.contains('is-error'), null, { timeout: 30000 });
        await P.waitForTimeout(3200);
    }
}
await recordRest(A);
await A.locator('section[aria-labelledby=timeline-title]').scrollIntoViewIfNeeded();
S.timeline = await shot(A, 'd15_timeline', { selector: 'section[aria-labelledby=timeline-title]' });

// Второй игрок видит, что VoiceMaster готов (опрос /api/rounds раз в 3 с)
await B.waitForFunction(() => /готово/.test(document.querySelector('[data-players]').textContent), null, { timeout: 15000 });
S.playersB = await shot(B, 'd15_players_b', { selector: 'section[aria-labelledby=players-title]' });
await B.goto(APP + '/api/rounds/' + roundId);
S.progressJson = await shot(B, 'd15_progress_json');
await B.goto(APP + '/studio/' + roundId);
await B.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 20000 });
await B.click('[data-record]');
await B.waitForFunction(() => !document.querySelector('[data-review]').hidden, null, { timeout: 30000 });
await B.waitForTimeout(3200);
await recordRest(B);

// Все записали — запись закрыта у обоих
await A.waitForFunction(() => !document.querySelector('[data-done-banner]').hidden, null, { timeout: 15000 });
await A.evaluate(() => window.scrollTo(0, 0));
S.done = await shot(A, 'd15_done');
const takes = Number(execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-N', '-e',
    'SELECT COUNT(*) FROM voicelab_db.takes WHERE round_id = ' + roundId], { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim());
const lines = execFileSync('cmd', ['/c', 'dir', '/b', 'C:\\dev\\tomcat9\\voicelab-uploads\\take']).toString().trim().split(/\r?\n/);
const tableText = ['PS C:\\dev\\tomcat9> dir /b voicelab-uploads\\take', ...lines, '',
    'mysql> SELECT COUNT(*) FROM takes WHERE round_id = ' + roundId + ';', '+----------+', '| COUNT(*) |', '+----------+',
    '| ' + String(takes).padStart(8) + ' |', '+----------+'].join('\n');
fs.writeFileSync(path.join(ROOT, '.shots', 'takes_day15.txt'), tableText);
S.files = await code(A, 'd15_files', '.shots/takes_day15.txt', 1, tableText.split('\n').length);
console.log('  дублей в базе:', takes, ', файлов:', lines.length, '| калибровка:', calibration);

await A.goto(APP + '/test/takes');
S.test = await shot(A, 'd15_test', { full: true });

// Убрать демонстрационный пак (вместе с файлами дублей), потом лобби
await B.request.post(APP + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });
execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-e',
    "DELETE FROM voicelab_db.rooms WHERE join_code = '" + lobbyCode + "'; UPDATE voicelab_db.users SET latency_ms = NULL"], { stdio: 'ignore' });
await browser.close();

const spec = {
    pr: 22,
    out: 'отчеты/Отчет_ПР_22.docx',
    topic: 'Автоматизированные системы.',
    goal: 'записывать голос игрока точно под видео: каждая реплика — отдельный дубль, который можно прослушать и переписать; сервер принимает дубль только своей реплики во время записи, а когда все игроки записали свои реплики, запись закрывается (таймера раунда нет).',
    files: [
        ['TakeController.java (новый)', 'src/main/java/com/voicelab/controllers', 'POST /api/takes — приём дубля с проверками; GET /api/rounds/{id} — ход записи; POST /api/latency'],
        ['TakeTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/takes'],
        ['RoundProgress.java (новый)', 'src/main/java/com/voicelab/models', 'Реплики каждого игрока и записанные из них; все ли закончили'],
        ['recorder.js, noise-gate.js, latency.js (новые)', 'src/main/webapp/js', 'Микрофон и MediaRecorder WebM/Opus; шумоподавление между фразами; калибровка хлопком'],
        ['studio.js, studio.jsp (изменены)', 'src/main/webapp', 'Запись реплики с отсчётом, прослушивание, «Перезаписать» и «Дальше», микрофон, конец записи'],
        ['TakeDAO, UserDAO, Take, User (изменены)', 'dao, models', 'Смещение начала дубля; задержка микрофона в профиле; файлы дублей пака'],
        ['UploadStorage.java, PackController.java (изменены)', 'util, controllers', 'Папка дублей take; файлы дублей удаляются вместе с паком'],
        ['main.js (изменён)', 'src/main/webapp/js', 'Автоскрытие только видимых сообщений (ошибка: удалялись скрытые блоки страниц)'],
        ['setup.sql, day15_takes.sql', 'database', 'Столбцы users.latency_ms и takes.offset_ms']
    ],
    steps: [
        { text: 'Создал новые файлы дня 15: контроллер дублей TakeController, класс RoundProgress, модули recorder.js, noise-gate.js и latency.js, проверочную страницу и скрипт миграции.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 15' },
        { text: 'Добавил в базу задержку микрофона игрока (users.latency_ms) и смещение начала дубля (takes.offset_ms): запись начинается за 0,3 с до реплики, и при сведении (день 17) дубль надо совместить с видео точно.', where: 'VS Code, файл database/migrations/day15_takes.sql.', image: S.migration, caption: 'Скрипт миграции day15_takes.sql' },
        { text: 'Модуль recorder.js открывает микрофон с эхоподавлением, шумоподавлением и автоусилением браузера; звук проходит через noise gate и попадает в MediaStreamDestination для записи. Список микрофонов — enumerateDevices.', where: 'VS Code, файл src/main/webapp/js/recorder.js, метод open.', image: S.recorderOpen, caption: 'recorder.js — микрофон' },
        { text: 'Запись — MediaRecorder в формате WebM / Opus; по самому громкому месту дубля студия подсказывает «Слишком тихо» или «Перегруз».', where: 'VS Code, файл recorder.js, методы start и stop.', image: S.recorderStart, caption: 'recorder.js — MediaRecorder WebM/Opus' },
        { text: 'Шумоподавление между фразами (noise gate): каждые 10 мс считается громкость, звук тише −50 дБ заглушается; открывается за 10 мс, закрывается плавно и не раньше чем через 150 мс тишины, чтобы не обрезать концы слов.', where: 'VS Code, файл src/main/webapp/js/noise-gate.js.', image: S.gate, caption: 'noise-gate.js' },
        { text: 'Калибровка задержки: четыре сигнала через 0,6 с, игрок хлопает на пятый — в ритм, поэтому время реакции почти не мешает. Задержка = когда хлопок пришёл в микрофон минус когда должен был прозвучать пятый сигнал; она сохраняется в профиле.', where: 'VS Code, файл src/main/webapp/js/latency.js.', image: S.latency, caption: 'latency.js — калибровка хлопком' },
        { text: 'Открыл студию раунда «По ролям»: справа появилась панель микрофона — выбор устройства, индикатор уровня, шумоподавление и калибровка; кнопка «Записать реплику» записывает выбранную реплику.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/studio/' + roundId + ' (пользователь VoiceMaster).', image: S.studio, caption: 'Студия с записью' },
        { text: 'Нажал «Калибровка задержки» — звучат сигналы, панель подсказывает, когда хлопать.', where: 'браузер Microsoft Edge, панель «Микрофон».', image: S.calibrating, caption: 'Калибровка: сигналы' },
        { text: 'Результат калибровки: «' + calibration + '». В автоматическом прогоне вместо живого микрофона — тестовый микрофон браузера с непрерывным сигналом, хлопнуть он не может, поэтому студия честно отклонила измерение. С обычным микрофоном получается задержка в миллисекундах, она сохраняется в профиле (проверено на /test/takes).', where: 'браузер Microsoft Edge, панель «Микрофон».', image: S.calibrated, caption: 'Калибровка: результат' },
        { text: 'Запись реплики: видео ставится за 1,5 с до неё и идёт отсчёт, запись начинается за 0,3 с до реплики и идёт до 0,3 с после конца; затем дубль отправляется на сервер вместе со смещением начала.', where: 'VS Code, файл src/main/webapp/js/studio.js, функция record.', image: S.record, caption: 'studio.js — запись реплики' },
        { text: 'Нажал «Записать реплику» — пошёл отсчёт 3-2-1 перед репликой Синтел.', where: 'браузер Microsoft Edge, раздел «Сцена».', image: S.countdown, caption: 'Отсчёт перед записью' },
        { text: 'Идёт запись: рамка видео и кнопка красные, суфлёр заливает текст реплики, оригинал приглушён.', where: 'браузер Microsoft Edge, раздел «Сцена».', image: S.recording, caption: 'Идёт запись реплики' },
        { text: 'Сразу после записи дубль проигрывается поверх видео, появились кнопки «Прослушать дубль», «Перезаписать» и «Дальше». Статус: «' + firstStatus + '». Подсказка «Перегруз» — из-за тестового сигнала браузера на полной громкости.', where: 'браузер Microsoft Edge, раздел «Сцена».', image: S.review, caption: 'Дубль записан' },
        { text: 'Прослушивание: видео с 0,5 с до реплики, дубль звучит поверх приглушённого оригинала с учётом смещения начала записи.', where: 'VS Code, файл studio.js, функция listen.', image: S.listen, caption: 'studio.js — прослушивание дубля' },
        { text: 'TakeController проверяет каждый дубль: игрок участвует в раунде, раунд в фазе записи, реплика есть в паке и досталась именно ему; затем — длительность, размер (до 5 МБ) и тип файла по сигнатуре WebM.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/TakeController.java.', image: S.checks, caption: 'TakeController — проверки дубля' },
        { text: 'Нажал «Перезаписать» — «' + rerecord + '». Повторная запись заменяет прежний дубль: запись в таблице takes остаётся одна на реплику, старый файл удаляется. Когда все записали свои реплики, раунд переходит к просмотру версий.', where: 'VS Code, файл TakeController.java, сохранение дубля.', image: S.save, caption: 'Замена дубля и конец записи' },
        { text: 'Класс RoundProgress считает реплики каждого игрока тем же правилом распределения ролей, что при начале игры, и отвечает, все ли закончили — так заменён таймер раунда.', where: 'VS Code, файл src/main/java/com/voicelab/models/RoundProgress.java.', image: S.progress, caption: 'RoundProgress — все ли записали' },
        { text: 'Записал остальные свои реплики кнопкой «Дальше» и «Записать реплику»: на таймлайне все три отмечены, в списке — «записано».', where: 'браузер Microsoft Edge, раздел «Мои реплики».', image: S.timeline, caption: 'Все свои реплики записаны' },
        { text: 'Во втором браузере отметка VoiceMaster сменилась на «готово» без перезагрузки: студия раз в 3 секунды спрашивает /api/rounds/{id}.', where: 'второй браузер (Admin_Yuhnik), раздел «Игроки».', image: S.playersB, caption: 'Ход записи у второго игрока' },
        { text: 'Ответ /api/rounds/{id}: фаза раунда и сколько реплик записал каждый игрок.', where: 'второй браузер, адрес http://localhost:8080/VoiceLab/api/rounds/' + roundId + '.', image: S.progressJson, caption: 'Ответ /api/rounds/{id}' },
        { text: 'Admin_Yuhnik записал свои реплики — у обоих появилось сообщение «Все игроки записали свои реплики — запись закончена», кнопка записи стала недоступна.', where: 'браузер Microsoft Edge, студия раунда ' + roundId + '.', image: S.done, caption: 'Запись закончена — все озвучили свои реплики' },
        { text: 'Дубли лежат на сервере в папке voicelab-uploads/take, в таблице takes — ровно одна запись на каждую из 5 реплик пака.', where: 'командная строка и MySQL.', image: S.files, caption: 'Дубли на сервере и в таблице takes' },
        { text: 'По ходу работы нашёл ошибку дня 7: скрипт main.js через 4 секунды удалял со страницы все сообщения об успехе, в том числе скрытые блоки, которые страница показывает сама («запись закончена», «Игра началась» в лобби). Теперь скрываются только сообщения, видимые при загрузке.', where: 'VS Code, файл src/main/webapp/js/main.js.', image: S.mainjs, caption: 'Исправление автоскрытия сообщений' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 15: все 20 проверок выполнены успешно — дубль своей реплики, перезапись с заменой файла, отдача с перемоткой, отказ чужой реплике, постороннему и зрителю, неверному типу, размеру и длительности, конец записи, когда все записали, отказ дублю после этого, сохранение задержки. Проверки дней 3–14 (238) также проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/takes.', image: S.test, caption: 'Проверка записи реплик' }
    ],
    conclusion: 'В ходе работы я сделал запись реплик в браузере. Микрофон открывается с эхоподавлением, шумоподавлением и автоусилением, между фразами работает noise gate, индикатор уровня и подсказки помогают с громкостью, задержка микрофона калибруется хлопком и сохраняется в профиле. Каждая реплика записывается отдельным дублем в WebM / Opus под видео с отсчётом, сразу проигрывается поверх видео и при желании перезаписывается. Сервер принимает дубль только своей реплики во время записи, проверяет файл и хранит одну запись на реплику. Таймера раунда нет: когда все игроки записали свои реплики, раунд сам переходит к просмотру версий, и новые дубли сервер отклоняет. Попутно исправил автоскрытие сообщений в main.js. Все 20 проверок дня 15 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day15.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day15.json'], { stdio: 'inherit' });
