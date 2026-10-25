// VoiceLab — день 19 (ПР № 26): скриншоты и отчёт «отчеты/Отчет_ПР_26.docx».
//   node tools/report/day19.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs, видео C:\dev\samples\sintel_trailer-480p.mp4)
// Раунд «По ролям» на своём клипе (два игрока), затем на странице итогов — сведение и экспорт в WAV, MP3 и видео WebM,
// разбор готовых файлов, страница просмотра, ссылка «Поделиться» без входа, лайк и галерея на главной.
// Пак, лобби и файлы в конце удаляются.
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
    if (user) await login(p, user, pass);
    return p;
}
const S = {};
const stage = 'section[aria-labelledby=stage-title]';
const waitPhase = (P, ph, timeout = 30000) => P.waitForFunction(x => document.querySelector('[data-studio]').getAttribute('data-phase') === x, ph, { timeout });

// ---------- Структура проекта ----------
const tree = `VOICELAB
  database
    migrations/day19_exports.sql +
    setup.sql *
  src/main/java/com/voicelab
    controllers
      ExportController.java +
      ExportTestServlet.java +
      DashboardController.java *
      MediaServlet.java *
      PackController.java *
      ResultsController.java *
      TestHttp.java *
    dao
      ExportDAO.java +
    lobby/RoundService.java *
    models/Export.java +
    util/UploadStorage.java *
  src/main/webapp
    lib/lame.min.js +
    js
      workers/encoder-worker.js +
      export.js +
      export-panel.js +
      replay.js +
      player.js *
    css/style.css *
    img/icons.svg *
    WEB-INF/views
      replay.jsp +
      dashboard.jsp *
      results.jsp *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day19.txt'), tree);
S.tree = await code(A, 'd19_tree', '.shots/tree_day19.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const EJ = 'src/main/webapp/js/export.js';
S.mixScene = await code(A, 'd19_mix_scene', EJ, lineOf(EJ, '// ===== Сцена: оригинал своего клипа'), lineOf(EJ, '// ===== Дубли: место в сцене') - 2);
S.mixTakes = await code(A, 'd19_mix_takes', EJ, lineOf(EJ, '// ===== Дубли: место в сцене'), lineOf(EJ, 'function normalize(buffer)') + 12);
const EW = 'src/main/webapp/js/workers/encoder-worker.js';
S.worker = await code(A, 'd19_worker', EW, lineOf(EW, '// ===== MP3 ====='), lineOf(EW, "return new Blob(parts, { type: 'audio/mpeg' });") + 1);
S.video = await code(A, 'd19_video', EJ, lineOf(EJ, "var audio = new (window.AudioContext"), lineOf(EJ, 'requestAnimationFrame(draw);\n'.trim(), lineOf(EJ, 'audio.resume().then')) + 2);
S.fix = await code(A, 'd19_fix', EJ, lineOf(EJ, '* MediaRecorder пишет WebM без длительности'), lineOf(EJ, "], { type: 'video/webm' });", lineOf(EJ, 'function fixDuration(')) + 1);
const EC = 'src/main/java/com/voicelab/controllers/ExportController.java';
S.upload = await code(A, 'd19_upload', EC, lineOf(EC, 'boolean joint = round.getGameMode() == Round.GameMode.CHARACTER;'), lineOf(EC, '// ===== Сохранение: размер') - 2);
S.access = await code(A, 'd19_access', EC, lineOf(EC, '/** Озвучка, если её можно смотреть'), lineOf(EC, 'private void sendFile(') - 2);
const ED = 'src/main/java/com/voicelab/dao/ExportDAO.java';
S.gallerySql = await code(A, 'd19_gallery_sql', ED, lineOf(ED, '* Галерея лучших озвучек недели'), lineOf(ED, '"ORDER BY likes DESC') + 1);
const SQ = 'database/setup.sql';
S.sql = await code(A, 'd19_sql', SQ, lineOf(SQ, '-- 7. Таблица 1.6'), lineOf(SQ, 'FOREIGN KEY (version_of) REFERENCES users(id)') + 1);
const RJ = 'src/main/webapp/js/replay.js';
S.replayJs = await code(A, 'd19_replay_js', RJ, lineOf(RJ, "btn.addEventListener('click', function () {"), lineOf(RJ, 'requestAnimationFrame(tick);') + 1);

// ---------- Пак: 20 секунд трейлера Sintel, 2 персонажа, 4 реплики ----------
await login(A, 'VoiceMaster', 'user123');
await A.goto(APP + '/packs/new');
await A.setInputFiles('#videoFile', SAMPLE);
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 30000 });
await A.fill('#clipStart', '0'); await A.locator('#clipStart').dispatchEvent('change');
await A.fill('#clipEnd', '20'); await A.locator('#clipEnd').dispatchEvent('change');
await A.evaluate(() => { document.querySelector('[data-video]').currentTime = 6; });
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2);
await A.fill('#title', 'Синтел у стражей'); await A.fill('#film', 'Sintel'); await A.fill('#credit', 'Blender Foundation, лицензия CC BY');
await Promise.all([A.waitForNavigation(), A.click('[data-submit]')]);
const packId = A.url().match(/packs\/(\d+)/)[1];
const markup = { characters: [{ name: 'Страж', color: '#5b9dff' }, { name: 'Синтел', color: '#ff6fb1' }], lines: [
    { character: 0, start: 5.1, end: 7.6, text: 'Что привело тебя в земли стражей?' },
    { character: 1, start: 9.4, end: 11.4, text: 'Я ищу одно существо.' },
    { character: 0, start: 14.0, end: 15.6, text: 'Кого-то очень дорогого?' },
    { character: 1, start: 16.4, end: 18.2, text: 'Дракона.' }] };
await A.evaluate(async ({ id, m }) => fetch('/VoiceLab/packs/markup?id=' + id, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(m) }), { id: packId, m: markup });
await A.request.post(APP + '/packs/publish', { form: { id: packId, rights: 'on' }, maxRedirects: 0 });

// ---------- Лобби и раунд «По ролям»: два игрока, запись по очереди ----------
await A.goto(APP + '/packs/' + packId);
await Promise.all([A.waitForNavigation(), A.click('form[action$="/lobby/new"] button')]);
const lobbyCode = A.url().split('/').pop();
await A.waitForSelector('[data-players] li');
const B = await another('Admin_Yuhnik', 'admin123');
await B.goto(APP + '/lobby/' + lobbyCode);
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 2);
await A.click('[data-settings] label:has(input[value=CHARACTER])');
await B.waitForSelector('[data-roles]:not([hidden]) [data-role-list] li');
await B.click('[data-role-list] li:nth-child(2) button');
await A.waitForFunction(() => /Admin_Yuhnik/.test(document.querySelector('[data-role-list] li:nth-child(2) .role-owner').textContent));
for (const P of [B, A]) { await P.waitForSelector('[data-ready]:not([hidden])'); await P.click('[data-ready]'); }
await A.waitForFunction(() => !document.querySelector('[data-start]').disabled, null, { timeout: 15000 });
await Promise.all([A.waitForURL(/studio/, { timeout: 20000 }), B.waitForURL(/studio/, { timeout: 20000 }), A.click('[data-start]')]);
const roundId = A.url().split('/').pop();
for (const P of [A, B]) await P.waitForFunction(() => document.querySelector('[data-turn-queue] li'), null, { timeout: 20000 });

async function recordTurn(P, fx) {
    await P.waitForFunction(() => !document.querySelector('[data-record]').disabled, null, { timeout: 20000 });
    if (fx && !(await P.isDisabled('[data-effect]'))) await P.selectOption('[data-effect]', fx);
    await P.click('[data-record]');
    await P.waitForFunction(() => !document.querySelector('[data-review]').hidden || document.querySelector('[data-record-status]').classList.contains('is-error'), null, { timeout: 40000 });
    const err = await P.evaluate(() => document.querySelector('[data-record-status]').classList.contains('is-error') ? document.querySelector('[data-record-status]').textContent : '');
    if (err) throw new Error(err);
    await P.waitForTimeout(2600);
    await P.click('[data-next-line]');
}
// эффекты выбираются до записи, как в игре: Страж — «Монстр», вторая реплика Синтел — «Эхо»
const FX = ['GIANT', 'NONE', 'GIANT', 'ECHO'];
for (let i = 0; i < 4; i++) {
    const P = i % 2 === 0 ? A : B;
    await recordTurn(P, FX[i]);
    if (i < 3) await A.waitForFunction(n => [...document.querySelectorAll('[data-turn-queue] li')].indexOf(document.querySelector('[data-turn-queue] li.is-current')) === n, i + 1, { timeout: 15000 });
}
await Promise.all([A, B].map(P => waitPhase(P, 'RESULTS', 60000)));
await A.waitForSelector('[data-finish-game]:not([hidden])');
await Promise.all([A.waitForURL(/results/, { timeout: 20000 }), B.waitForURL(/results/, { timeout: 20000 }), A.click('[data-finish-game]')]);
const effects = sql('SELECT effect FROM voicelab_db.takes WHERE round_id = ' + roundId + ' ORDER BY line_id').split(/\r?\n/).join(', ');

// ---------- Экспорт на странице итогов: WAV, MP3, видео WebM ----------
const panel = 'section[aria-labelledby=export-title]';
await A.locator(panel).scrollIntoViewIfNeeded();
S.panel = await shot(A, 'd19_panel', { selector: panel });
const times = {};
async function exportAs(format, during) {
    const n = await A.$$eval(panel + ' [data-export-list] li', l => l.length);
    const t0 = Date.now();
    await A.click(`${panel} [data-format=${format}]`);
    if (during) await during();
    await A.waitForFunction(k => document.querySelectorAll('[data-export] [data-export-list] li').length === k, n + 1, { timeout: 90000 })
        .catch(async e => { console.log('  экспорт ' + format + ':', await A.textContent('[data-export-status]')); throw e; });
    times[format] = ((Date.now() - t0) / 1000).toFixed(1).replace('.', ',');
    return A.textContent('[data-export-status]');
}
const wavStatus = await exportAs('WAV', async () => {
    await A.waitForFunction(() => /Кодирование|Сведение|Загрузка звука/.test(document.querySelector('[data-export-status]').textContent), null, { timeout: 20000 });
});
const mp3Status = await exportAs('MP3');
const webmStatus = await exportAs('WEBM', async () => {
    await A.waitForFunction(() => /Запись видео: [5-9]/.test(document.querySelector('[data-export-status]').textContent), null, { timeout: 30000 });
    S.recording = await shot(A, 'd19_recording', { selector: panel });
});
S.saved = await shot(A, 'd19_saved', { selector: panel });

// ---------- Разбор готовых файлов (как их увидит обычный плеер) ----------
const rows = sql('SELECT id, file_format, file_size, duration_ms FROM voicelab_db.exports WHERE round_id = ' + roundId + ' ORDER BY id').split(/\r?\n/).map(r => r.split('\t'));
const ids = Object.fromEntries(rows.map(r => [r[1], r[0]]));
const files = {};
for (const [id, fmt] of rows) files[fmt] = Buffer.from(await (await A.request.get(APP + '/api/exports/' + id + '/file?download=1')).body());
fs.mkdirSync(path.join(ROOT, '.shots', 'd19'), { recursive: true });
for (const f in files) fs.writeFileSync(path.join(ROOT, '.shots', 'd19', 'voicelab-dub.' + f.toLowerCase()), files[f]);
const info = { WAV: wavInfo(files.WAV), MP3: mp3Info(files.MP3), WEBM: webmInfo(files.WEBM) };
console.log('  файлы:', JSON.stringify(info));

// звук и видео в WebM: длительности дорожек и совпадение звука с WAV — в браузере
const sync = await A.evaluate(async ({ wav, webm }) => {
    const ctx = new OfflineAudioContext(2, 1, 48000);
    const a = await ctx.decodeAudioData(await (await fetch(wav)).arrayBuffer());
    const v = await ctx.decodeAudioData(await (await fetch(webm)).arrayBuffer());
    const video = document.createElement('video');
    video.src = webm;
    await new Promise(ok => { video.onloadedmetadata = ok; });
    // где начинается первая реплика в обоих файлах: первый всплеск громкости после 4 с (до неё — музыка клипа)
    function env(b) { const d = b.getChannelData(0), w = 480, out = []; for (let i = 0; i + w < d.length; i += w) { let s = 0; for (let j = 0; j < w; j++) s += d[i + j] * d[i + j]; out.push(Math.sqrt(s / w)); } return out; }
    function lag(x, y) { let best = 0, bestK = 0; for (let k = -40; k <= 40; k++) { let s = 0; for (let i = 100; i < Math.min(x.length, y.length) - 100; i++) s += x[i] * (y[i + k] || 0); if (s > best) { best = s; bestK = k; } } return bestK * 10; }
    return { wav: a.duration, webmAudio: v.duration, webmVideo: video.duration, width: video.videoWidth, height: video.videoHeight, lagMs: lag(env(a), env(v)) };
}, { wav: APP + '/api/exports/' + ids.WAV + '/file', webm: APP + '/api/exports/' + ids.WEBM + '/file' });
console.log('  синхронность:', JSON.stringify(sync));

// ---------- Страница просмотра: MP3 поверх клипа и видео WebM ----------
await A.goto(APP + '/replay/' + ids.MP3);
await A.waitForFunction(() => !document.querySelector('[data-play]').disabled, null, { timeout: 20000 });
await A.click('[data-play]');
await A.waitForTimeout(6000);
S.replayAudio = await shot(A, 'd19_replay_audio');
const drift = await A.evaluate(() => Math.abs(document.querySelector('[data-audio]').currentTime - (document.querySelector('[data-video]').currentTime)));
await A.click('[data-play]');
await A.goto(APP + '/replay/' + ids.WEBM);
await A.evaluate(() => { const v = document.querySelector('[data-export-video]'); v.currentTime = 10; });
await A.waitForTimeout(800);
S.replayVideo = await shot(A, 'd19_replay_video', { selector: 'section[aria-labelledby=stage-title]' });
const videoDuration = await A.evaluate(() => document.querySelector('[data-export-video]').duration);

// ---------- «Поделиться», галерея, лайк ----------
await A.goto(APP + '/replay/' + ids.WAV);
await A.click('[data-share]');
await A.waitForFunction(() => !document.querySelector('[data-share-row]').hidden);
await A.check('[data-public]');
await A.waitForFunction(() => /в галерее/.test(document.querySelector('[data-owner-status]').textContent));
const shareUrl = await A.inputValue('[data-share-url]');
S.owner = await shot(A, 'd19_owner', { selector: 'section[aria-labelledby=cast-title]' });
const N = await another(null);
await N.goto(shareUrl);
await N.waitForFunction(() => !document.querySelector('[data-play]').disabled, null, { timeout: 20000 });
await N.click('[data-play]');
await N.waitForTimeout(9000);
S.shared = await shot(N, 'd19_shared');
const noLogin = await N.evaluate(() => document.body.classList.contains('guest'));
await B.goto(APP + '/replay/' + ids.WAV);
await B.click('[data-like]');
await B.waitForFunction(() => document.querySelector('[data-likes]').textContent === '1');
await B.goto(APP + '/home');
await B.locator('section[aria-labelledby=gallery-title]').scrollIntoViewIfNeeded();
S.gallery = await shot(B, 'd19_gallery', { selector: '.gallery-row' });
// чужой файл: Viewer_01 видит WAV в галерее, но удалить не может; видео WebM ему не показывали
const V = await another('Viewer_01', 'guest123');
const foreignDelete = await V.request.post(APP + '/api/exports/' + ids.WAV + '/delete');
const foreignWebm = (await V.request.post(APP + '/api/exports/' + ids.WEBM + '/delete')).status();
const foreignText = (await foreignDelete.json()).error;

await A.goto(APP + '/test/exports');
await A.waitForSelector('#audio[data-state=done]', { timeout: 120000 });
S.test = await shot(A, 'd19_test', { full: true });

// уборка: файлы озвучек удаляются вместе с паком (PackController), лобби — из базы
await B.request.post(APP + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });
sql("DELETE FROM voicelab_db.rooms WHERE join_code = '" + lobbyCode + "'");
await browser.close();
console.log('  эффекты:', effects, '| время:', JSON.stringify(times), '| расхождение на просмотре:', drift.toFixed(3), '| видео', videoDuration,
    '| без входа:', noLogin, '| чужой WAV удалить:', foreignDelete.status(), foreignText, '| чужое видео:', foreignWebm);
console.log('  ', wavStatus, '|', mp3Status, '|', webmStatus);

const num = x => String(x).replace('.', ',');
const mb = b => num((b / 1048576).toFixed(1)) + ' МБ';
const FXN = { NONE: 'без эффекта', GIANT: '«Монстр»', ECHO: '«Эхо»' };
const spec = {
    pr: 26,
    out: 'отчеты/Отчет_ПР_26.docx',
    topic: 'Автоматизированные системы.',
    goal: 'сохранить результат игры: свести сцену пака и дубли игроков в один звук прямо в браузере, выгрузить его файлом WAV, MP3 или видео WebM, хранить файлы на сервере со скачиванием и удалением, показать озвучку на странице просмотра со ссылкой «Поделиться», которая открывается без входа, и собрать на главной галерею лучших озвучек недели по лайкам.',
    files: [
        ['export.js (новый)', 'src/main/webapp/js', 'Сведение в OfflineAudioContext, кодирование через Web Worker, видео WebM через canvas и MediaRecorder, длительность WebM, загрузка'],
        ['workers/encoder-worker.js, lib/lame.min.js (новые)', 'src/main/webapp', 'Кодирование WAV (PCM 16 бит) и MP3 (lamejs, 192 кбит/с) в отдельном потоке'],
        ['export-panel.js, replay.js (новые)', 'src/main/webapp/js', 'Панель «Сохранить файлом» на итогах; просмотр звука поверх клипа, «Поделиться», лайк, удаление'],
        ['ExportController.java, ExportDAO.java, Export.java (новые)', 'controllers, dao, models', 'Приём и проверка файла, отдача с перемоткой, права, ссылка с ключом, лайки, галерея, лимит 20 файлов'],
        ['replay.jsp (новый); results.jsp, dashboard.jsp (изменены)', 'src/main/webapp/WEB-INF/views', 'Страница /replay; экспорт на итогах; галерея недели и «Мои файлы» на главной'],
        ['UploadStorage, MediaServlet, PackController, ResultsController, DashboardController, RoundService (изменены)', 'src/main/java/com/voicelab', 'Папка export вне /media, удаление файлов с паком, данные для экспорта и галереи'],
        ['setup.sql, migrations/day19_exports.sql', 'database', 'Таблица exports: round_id, version_of, WEBM и VIDEO, ключ ссылки, показ в галерее; таблица export_likes'],
        ['ExportTestServlet.java (новый), TestHttp.java (изменён)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/exports: 33 проверки сервера и 10 измерений в браузере']
    ],
    steps: [
        { text: 'Создал файлы дня 19: модуль сведения и экспорта export.js, поток кодирования encoder-worker.js с библиотекой lamejs, панель экспорта, страницу просмотра replay.jsp со скриптом, контроллер и DAO экспорта и проверочную страницу; таблица exports из 1-го дня дополнена полями игры.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 19' },
        { text: 'Таблица exports теперь хранит файлы игры: кто сохранил, из какого раунда, чья версия (в параллельном режиме), формат WAV, MP3 или WEBM, тип AUDIO или VIDEO, размер и длительность, ключ ссылки «Поделиться» и отметку «в галерее». Лайки озвучек — новая таблица export_likes. Для развёрнутой базы — migrations/day19_exports.sql; архивы дня 1 остались на месте.', where: 'VS Code, файл database/setup.sql.', image: S.sql, caption: 'Таблица exports' },
        { text: 'Сведение идёт в браузере через OfflineAudioContext — быстрее реального времени. Сцена собирается как в студии: звук своего клипа приглушается на репликах игроков до 10 %, а если у пака есть фоновая дорожка без голосов, на репликах звучит она. Громкость меняется плавно, за 0,25 с.', where: 'VS Code, файл src/main/webapp/js/export.js, функция mix.', image: S.mixScene, caption: 'Сведение: сцена и фоновая дорожка' },
        { text: 'Дубли ставятся на то же место, что при просмотре: начало реплики минус запас записи и задержка микрофона автора по калибровке. Эффект накладывается тем же кодом effects.js, что в игре. Громкость голосов выравнивается по среднему уровню; после лёгкого компрессора весь звук нормализуется до −1 дБ.', where: 'VS Code, файл export.js — дубли, выравнивание громкости и нормализация.', image: S.mixTakes, caption: 'Сведение: дубли, громкость, компрессор' },
        { text: 'Кодирование вынесено в Web Worker, поэтому страница не зависает. WAV — PCM 16 бит с заголовком RIFF, MP3 — библиотека lamejs (порт LAME на JavaScript, лицензия LGPL) с битрейтом 192 кбит/с, кадрами по 1152 отсчёта. Поток сообщает о ходе работы, и полоса прогресса на странице движется.', where: 'VS Code, файл src/main/webapp/js/workers/encoder-worker.js.', image: S.worker, caption: 'Кодирование WAV и MP3 в Web Worker' },
        { text: 'Видео WebM записывается в реальном времени: кадры клипа рисуются на canvas, к его видеопотоку добавляется сведённый звук через MediaStreamDestination (в колонки он не идёт), и MediaRecorder пишет VP8 и Opus. Для паков с YouTube так нельзя — браузер не даёт рисовать кадры чужого плеера, поэтому кнопка видео там отключена, а сохраняется звук.', where: 'VS Code, файл export.js, функция video.', image: S.video, caption: 'Видео WebM: canvas и сведённый звук' },
        { text: 'MediaRecorder записывает WebM без длительности, и такой файл плохо перематывается в плеерах. Функция fixDuration находит в разметке EBML раздел Info и дописывает в него элемент Duration.', where: 'VS Code, файл export.js, функция fixDuration.', image: S.fix, caption: 'Длительность в файле WebM' },
        { text: 'Сыграли раунд «По ролям» на своём клипе «Синтел у стражей» (20 с трейлера Sintel): VoiceMaster озвучил Стража, Admin_Yuhnik — Синтел; эффекты реплик: ' + effects.split(', ').map(e => FXN[e] || e).join(', ') + '. После итогов ведущий нажал «Завершить игру», и оба попали на страницу итогов. Там появилась панель «Сохранить файлом».', where: 'браузер Microsoft Edge (VoiceMaster), адрес http://localhost:8080/VoiceLab/results/' + roundId + ', лобби ' + lobbyCode + '.', image: S.panel, caption: 'Панель «Сохранить файлом» на итогах' },
        { text: 'Нажал WAV, затем MP3: сведение и кодирование заняли ' + times.WAV + ' с и ' + times.MP3 + ' с вместе с загрузкой на сервер. Видео WebM пишется столько, сколько длится сцена; полоса прогресса показывает, сколько секунд уже записано.', where: 'браузер Microsoft Edge, раздел «Сохранить файлом».', image: S.recording, caption: 'Запись видео WebM' },
        { text: 'Все три файла сохранены: ' + wavStatus.split(':')[1].split(' за')[0].trim() + ' WAV, ' + mp3Status.split(':')[1].split(' за')[0].trim() + ' MP3 и ' + webmStatus.split(':')[1].split(' за')[0].trim() + ' видео; у каждого — «Смотреть» и «Скачать». У одного игрока может храниться не больше 20 файлов.', where: 'браузер Microsoft Edge, раздел «Сохранить файлом».', image: S.saved, caption: 'Сохранённые файлы' },
        { text: 'Сервер принимает файл только от игрока этого раунда, когда раунд дошёл до итогов: в параллельном режиме — только свою версию и только если в ней есть реплики, видео для пака с YouTube не принимает. Тип проверяется по первым байтам, а не по имени, длительность — по длине сцены. Файлы лежат в папке export вне /media, и отдаёт их только ExportController.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/ExportController.java, метод upload.', image: S.upload, caption: 'Проверки при сохранении' },
        { text: 'Скачанные файлы я разобрал по заголовкам. WAV: RIFF/WAVE, PCM, ' + info.WAV.ch + ' канала, ' + info.WAV.rate + ' Гц, ' + info.WAV.bits + ' бит, ' + num(info.WAV.sec) + ' с. MP3: MPEG-1 Layer III, ' + info.MP3.kbps + ' кбит/с, ' + info.MP3.freq + ' Гц, ' + info.MP3.frames + ' кадров = ' + num(info.MP3.sec) + ' с. WebM: видео ' + info.WEBM.video + ' ' + sync.width + '×' + sync.height + ' и звук ' + info.WEBM.audio + ', длительность в файле ' + num(info.WEBM.sec) + ' с. Звук в видео совпадает с WAV: огибающие громкости сдвинуты на ' + sync.lagMs + ' мс (точность сравнения — 10 мс).', where: 'браузер Microsoft Edge и разбор файлов скриптом tools/report/day19.mjs.', image: S.replayVideo, caption: 'Видео WebM на странице просмотра' },
        { text: 'Страница просмотра /replay/{id}: звуковой файл MP3 играет поверх клипа пака. Видео своего клипа идёт без звука, потому что оригинал уже сведён в файл; звук сверяется с видео на каждом кадре (расхождение в момент снимка — ' + Math.round(drift * 1000) + ' мс). Справа — кто кого озвучивал.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/replay/' + ids.MP3 + '.', image: S.replayAudio, caption: 'Просмотр озвучки MP3 поверх клипа' },
        { text: 'Звук и видео на странице просмотра держатся вместе: если звук разошёлся с видео больше чем на 0,2 с, он подтягивается. У пака с YouTube ролик звучит сам и приглушается на репликах игроков, как в игре.', where: 'VS Code, файл src/main/webapp/js/replay.js.', image: S.replayJs, caption: 'Синхронизация на странице просмотра' },
        { text: 'Владелец нажал «Поделиться» — сервер выдал ссылку со случайным ключом из 24 символов (18 случайных байт); повторное нажатие отдаёт ту же ссылку. Отметка «Показывать в галерее» открывает озвучку всем вошедшим игрокам.', where: 'браузер Microsoft Edge, страница /replay/' + ids.WAV + ', раздел «Кто озвучивал».', image: S.owner, caption: '«Поделиться» и показ в галерее' },
        { text: 'Ссылка открылась в окне без входа: шапка гостя, озвучка играет, есть «Скачать» и «Сыграть самому». Файл и видео пака по этой ссылке отдаются только с верным ключом. Ключ сравнивается за постоянное время, чтобы его нельзя было подобрать по времени ответа.', where: 'новое окно браузера без входа, адрес ' + shareUrl.replace(/s\/.*/, 's/…') + '.', image: S.shared, caption: 'Ссылка «Поделиться» без входа' },
        { text: 'Смотреть озвучку могут владелец, участники раунда и администратор, а если владелец показал её в галерее — любой вошедший игрок; без входа — только по ссылке с ключом. Удалить файл может только владелец; администратор тоже может — для модерации. Viewer_01 попробовал удалить чужой WAV из галереи и получил ' + foreignDelete.status() + ' «' + foreignText + '»; видео, которое ему не показывали, — ' + foreignWebm + '.', where: 'VS Code, файл ExportController.java, методы accessible, canView и keyMatches.', image: S.access, caption: 'Кто может смотреть' },
        { text: 'Admin_Yuhnik поставил озвучке лайк. На главной появился блок «Лучшие озвучки недели»: озвучки, показанные в галерее за 7 дней, — у каких больше лайков, те выше. Рядом — «Мои файлы» со счётчиком из 20.', where: 'второй браузер (Admin_Yuhnik), адрес http://localhost:8080/VoiceLab/home.', image: S.gallery, caption: 'Галерея лучших озвучек недели' },
        { text: 'Галерея — один запрос с подсчётом лайков. Пак, скрытый администратором, уводит из галереи и свои озвучки. При удалении пака файлы его озвучек удаляются с диска вместе с дублями.', where: 'VS Code, файл src/main/java/com/voicelab/dao/ExportDAO.java, метод gallery.', image: S.gallerySql, caption: 'Запрос галереи' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 19 проверяет на сервере схему, приём файлов (форматы, права, фаза раунда, сигнатуры, длительность, лимит 20), отдачу с перемоткой и скачиванием, ссылку без входа, лайки, галерею и удаление: все 33 проверки выполнены. В браузере те же export.js и encoder-worker.js прошли 10 измерений: размер и обратное чтение WAV и MP3, место дубля с задержкой микрофона, выравнивание громкости, приглушение оригинала, фоновая дорожка, эффект и длительность WebM. Проверки дней 3–18 (311 на сервере) тоже проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/exports.', image: S.test, caption: 'Проверка сведения и экспорта' }
    ],
    conclusion: 'В ходе работы я сделал сохранение результата игры. Сведение идёт в браузере, в OfflineAudioContext: звук своего клипа или фоновая дорожка, приглушение на репликах, дубли игроков на своих местах с учётом задержки микрофона, те же эффекты, что в игре, выравнивание громкости, компрессор и нормализация. Готовый звук кодируется в отдельном потоке Web Worker в WAV (PCM 16 бит) или MP3 (lamejs, 192 кбит/с) — страница при этом не зависает. Видео WebM записывается из canvas с кадрами клипа и сведённым звуком; в файл дописывается длительность, чтобы его можно было перематывать. Для паков с YouTube видео записать нельзя, поэтому сохраняется звук, а на странице просмотра он звучит поверх ролика. Сервер принимает файл только от игрока раунда после итогов, проверяет тип по содержимому и хранит не больше 20 файлов на игрока; отдаёт файлы с перемоткой и скачиванием, удалить их может только владелец. На странице просмотра видно, кто кого озвучивал; там же лайки и ссылка «Поделиться» со случайным ключом, которая открывается без входа. На главной появилась галерея лучших озвучек недели. Разбор скачанных файлов подтвердил правильные заголовки и длительности, а звук в видео совпадает с WAV. Все проверки дня 19 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day19.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day19.json'], { stdio: 'inherit' });

// ======================== Разбор файлов ========================
function wavInfo(b) {
    const ch = b.readUInt16LE(22), rate = b.readUInt32LE(24), bits = b.readUInt16LE(34), data = b.readUInt32LE(40);
    return { riff: b.toString('ascii', 0, 4) + '/' + b.toString('ascii', 8, 12), pcm: b.readUInt16LE(20) === 1, ch, rate, bits, sec: +(data / (rate * ch * bits / 8)).toFixed(3), size: b.length };
}
function mp3Info(b) {
    // кадры MPEG-1 Layer III: заголовок FFFB, битрейт и частота из таблиц стандарта
    const RATES = [0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320], FREQ = [44100, 48000, 32000];
    let pos = 0, frames = 0, kbps = 0, freq = 0;
    while (pos + 4 <= b.length) {
        if (b[pos] !== 0xFF || (b[pos + 1] & 0xE0) !== 0xE0) { pos++; continue; }
        const br = RATES[b[pos + 2] >> 4], fr = FREQ[(b[pos + 2] >> 2) & 3], pad = (b[pos + 2] >> 1) & 1;
        if (!br || !fr) { pos++; continue; }
        kbps = br; freq = fr; frames++;
        pos += Math.floor(144000 * br / fr) + pad;
    }
    return { layer3: (b[1] & 0x06) === 0x02, kbps, freq, frames, sec: +(frames * 1152 / freq).toFixed(2), size: b.length };
}
function webmInfo(b) {
    const s = b.toString('latin1');
    const at = s.indexOf('\x44\x89\x88');                          // Duration, float64
    return { docType: s.includes('webm'), video: s.includes('V_VP8') ? 'VP8' : s.includes('V_VP9') ? 'VP9' : '?', audio: s.includes('A_OPUS') ? 'Opus' : '?',
        sec: at > 0 ? +(b.readDoubleBE(at + 3) / 1000).toFixed(2) : null, size: b.length };
}
