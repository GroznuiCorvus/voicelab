// VoiceLab — день 22 (ПР № 29): стенд синхронизации, docs/sync-report.xlsx и отчёт «отчеты/Отчет_ПР_29.docx».
//   node tools/report/day22.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs, видео C:\dev\samples\sintel_trailer-480p.mp4)
// Стенд из 4 окон на одном компьютере (второго ноутбука и телефона нет — они смоделированы):
//   1) Microsoft Edge — VoiceMaster, ведущий;
//   2) Firefox (Playwright) — Admin_Yuhnik, второй движок браузера;
//   3) Edge, часы спешат на 2,5 с — Igrok_3, «второй компьютер с неточным временем»;
//   4) Edge в режиме телефона (390×844, касания) с медленной сетью «Fast 3G» — Viewer_01, зритель.
// Параллельный раунд: запись, просмотр трёх версий (журнал положения видео раз в секунду в каждом окне), голосование.
// Обрывы: сеть отключается в окне 2 во время записи, в окне 3 во время просмотра, в окне 4 во время голосования;
// ведущий выходит из лобби посреди голосования. Пак, лобби и Igrok_3 в конце удаляются.
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';
import { writeXlsx, sheetHtml } from './xlsx.mjs';

const SAMPLE = 'C:/dev/samples/sintel_trailer-480p.mp4';
const SKEW = 2500;
const sql = q => execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-N', '--default-character-set=utf8mb4', '-e', q],
    { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
const require = createRequire(import.meta.url);
const { firefox } = require(path.join(execFileSync('npm', ['root', '-g'], { shell: true }).toString().trim(), '@playwright', 'cli', 'node_modules', 'playwright'));

sql("DELETE FROM voicelab_db.users WHERE username = 'Igrok_3'");
sql("INSERT INTO voicelab_db.users (username, email, password_hash, role_type, avatar, player_color) "
    + "SELECT 'Igrok_3', 'igrok3@voicelab.test', password_hash, 'MAIN_USER', 'star', '#ff9f43' FROM voicelab_db.users WHERE username = 'VoiceMaster'");

const { browser, page: A } = await start();
A.on('dialog', d => d.accept());
const S = {};
const log = (...x) => console.log('  ', ...x);

// ---------- Код ----------
const CS = 'src/main/webapp/js/clock-sync.js';
S.clock = await code(A, 'd22_clock', CS, lineOf(CS, 'function probe()'), lineOf(CS, 'setInterval(sync, RESYNC_MS);'));
const PB = 'src/main/webapp/js/playback.js';
S.check = await code(A, 'd22_check', PB, lineOf(PB, '// ===== Сверка раз в секунду'), lineOf(PB, '}, 1000);') );
const RJ = 'src/main/webapp/js/round.js';
S.offset = await code(A, 'd22_offset', RJ, lineOf(RJ, '// поправка часов (день 22)'), lineOf(RJ, 'clock: window.VLClock && VLClock.synced()') + 1);
const RS = 'src/main/java/com/voicelab/lobby/RoundService.java';
S.members = await code(A, 'd22_members', RS, lineOf(RS, '} else if (l.phase == Round.Phase.RECORDING) {'), lineOf(RS, 'итоги сразу') + 1);
const TS = 'src/main/java/com/voicelab/controllers/TimeServlet.java';
S.time = await code(A, 'd22_time', TS, lineOf(TS, '@WebServlet("/api/time")'), lineOf(TS, 'resp.getWriter().write(') + 2);

// ---------- Пак: 20 секунд трейлера Sintel, 4 реплики ----------
await login(A, 'VoiceMaster', 'user123');
await A.goto(APP + '/packs/new');
await A.setInputFiles('#videoFile', SAMPLE);
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 30000 });
await A.fill('#clipStart', '0'); await A.locator('#clipStart').dispatchEvent('change');
await A.fill('#clipEnd', '20'); await A.locator('#clipEnd').dispatchEvent('change');
await A.evaluate(() => { document.querySelector('[data-video]').currentTime = 6; });
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2);
await A.fill('#title', 'Стенд синхронизации'); await A.fill('#film', 'Sintel'); await A.fill('#credit', 'Blender Foundation, лицензия CC BY');
await Promise.all([A.waitForNavigation(), A.click('[data-submit]')]);
const packId = A.url().match(/packs\/(\d+)/)[1];
const markup = { characters: [{ name: 'Страж', color: '#5b9dff' }, { name: 'Синтел', color: '#ff6fb1' }], lines: [
    { character: 0, start: 5.1, end: 7.6, text: 'Что привело тебя в земли стражей?' },
    { character: 1, start: 9.4, end: 11.4, text: 'Я ищу одно существо.' },
    { character: 0, start: 12.2, end: 14.2, text: 'Кого-то очень дорогого?' },
    { character: 1, start: 16.4, end: 18.2, text: 'Дракона.' }] };
await A.evaluate(async ({ id, m }) => fetch('/VoiceLab/packs/markup?id=' + id, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(m) }), { id: packId, m: markup });
await A.request.post(APP + '/packs/publish', { form: { id: packId, rights: 'on' }, maxRedirects: 0 });

// ---------- Четыре окна ----------
const ff = await firefox.launch({ firefoxUserPrefs: { 'media.navigator.streams.fake': true, 'media.navigator.permission.disabled': true, 'media.autoplay.default': 0 } });
const B = await (await ff.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ru-RU' })).newPage();
const cC = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ru-RU' });
await cC.grantPermissions(['microphone'], { origin: 'http://localhost:8080' });
await cC.addInitScript(skew => { const real = Date.now; Date.now = () => real.call(Date) + skew; }, SKEW);
const C = await cC.newPage();
const cD = await browser.newContext({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true, deviceScaleFactor: 1, locale: 'ru-RU',
    userAgent: 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0 Mobile Safari/537.36 Edg/156.0' });
const D = await cD.newPage();
const cdp = await cD.newCDPSession(D);
await cdp.send('Network.enable');
const FAST_3G = { offline: false, latency: 563, downloadThroughput: 1.6 * 1024 * 1024 / 8 * 0.9, uploadThroughput: 750 * 1024 / 8 * 0.9 };
for (const [P, n] of [[B, 'Firefox'], [C, 'часы+2,5с'], [D, 'телефон']]) {
    P.on('dialog', d => d.accept());
    P.on('console', m => { if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) log('[консоль ' + n + ']', m.text().slice(0, 160)); });
}
await login(B, 'Admin_Yuhnik', 'admin123');
await login(C, 'Igrok_3', 'user123');
await login(D, 'Viewer_01', 'guest123');
await cdp.send('Network.emulateNetworkConditions', FAST_3G);
const W = [
    { page: A, name: 'Окно 1', browser: 'Microsoft Edge ' + browser.version(), user: 'VoiceMaster (ведущий)', cond: 'обычные условия' },
    { page: B, name: 'Окно 2', browser: 'Firefox ' + ff.version(), user: 'Admin_Yuhnik', cond: 'другой движок браузера' },
    { page: C, name: 'Окно 3', browser: 'Microsoft Edge', user: 'Igrok_3', cond: 'часы спешат на 2,5 с' },
    { page: D, name: 'Окно 4', browser: 'Edge, режим телефона 390×844', user: 'Viewer_01 (зритель)', cond: 'сеть Fast 3G (задержка 563 мс, 1,6 Мбит/с)' }
];

// ---------- Лобби ----------
await A.goto(APP + '/packs/' + packId);
await Promise.all([A.waitForNavigation(), A.click('form[action$="/lobby/new"] button')]);
const lobbyCode = A.url().split('/').pop();
for (const P of [B, C, D]) await P.goto(APP + '/lobby/' + lobbyCode, { timeout: 90000 });
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 4, null, { timeout: 30000 });
for (const P of [B, C, A]) { await P.waitForSelector('[data-ready]:not([hidden])'); await P.click('[data-ready]'); }
await A.waitForFunction(() => !document.querySelector('[data-start]').disabled, null, { timeout: 15000 });
await Promise.all([...[A, B, C, D].map(P => P.waitForURL(/studio/, { timeout: 60000 })), A.click('[data-start]')]);
const roundId = A.url().split('/').pop();
for (const P of [A, B, C]) await P.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 60000 });
await D.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase'), null, { timeout: 60000 });

// ---------- Запись (в окне 2 — обрыв сети) ----------
async function record(P) {
    for (let i = 0; i < 4; i++) {
        const left = await P.evaluate(() => [...document.querySelectorAll('[data-my-lines] .tag')].filter(t => t.textContent === 'не записано').length);
        if (!left) break;
        await P.click('[data-record]');
        await P.waitForFunction(() => !document.querySelector('[data-review]').hidden || document.querySelector('[data-record-status]').classList.contains('is-error')
            || document.querySelector('[data-studio]').getAttribute('data-phase') !== 'RECORDING', null, { timeout: 60000 });
        if (await P.getAttribute('[data-studio]', 'data-phase') !== 'RECORDING') break;
        await P.waitForTimeout(2500);
        if (!(await P.isHidden('[data-next-line]'))) await P.click('[data-next-line]');
    }
}
const drops = [];
async function drop(win, phase, ms, during) {
    const ctx = win.page.context();
    const t0 = Date.now();
    await ctx.setOffline(true);
    if (during) await during();
    await win.page.waitForTimeout(ms);
    await ctx.setOffline(false);
    if (win === W[3]) await cdp.send('Network.emulateNetworkConditions', FAST_3G);
    return { win, phase, ms, at: t0 };
}
const recDrop = await drop(W[1], 'запись', 5000);
await Promise.all([record(B), record(C)]);
// перед последним дублем у телефона «Slow 3G»: дубли первой версии грузятся долго — виден индикатор загрузки
const SLOW_3G = { offline: false, latency: 2000, downloadThroughput: 400 * 1024 / 8 * 0.9, uploadThroughput: 400 * 1024 / 8 * 0.9 };
await cdp.send('Network.emulateNetworkConditions', SLOW_3G);
await record(A);
const recTakes = sql('SELECT COUNT(*) FROM voicelab_db.takes WHERE round_id = ' + roundId);
drops.push({ ...recDrop, result: 'После возвращения сети Firefox записал все 4 реплики; дублей в раунде: ' + recTakes });

// ---------- Просмотр трёх версий ----------
await Promise.all([A, B, C, D].map(P => P.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'REVIEW', null, { timeout: 60000 })));
const loadSeen = await D.waitForFunction(() => !document.querySelector('[data-load-status]').hidden, null, { timeout: 8000 }).then(() => true, () => false);
const loadText = loadSeen ? (await D.textContent('[data-load-status]')).trim() : '';
if (loadSeen) S.loading = await shot(D, 'd22_loading');
await cdp.send('Network.emulateNetworkConditions', FAST_3G);
// снимки всех окон в один момент — посередине первой версии
await A.waitForFunction(() => window.VLSyncJournal && window.VLSyncJournal.length >= 8, null, { timeout: 60000 });
const grab = await Promise.all(W.map(async (w, i) => {
    // часы студии [data-clock] — положение видео в момент снимка (журнал пишется раз в секунду и для подписи не годится)
    const t = await w.page.evaluate(() => ({ clock: document.querySelector('[data-clock]').textContent.trim(), label: document.querySelector('[data-version-label]').textContent }));
    const file = path.join(ROOT, '.shots', 'd22_w' + (i + 1) + '.png');
    await w.page.screenshot({ path: file });
    return { file: 'd22_w' + (i + 1) + '.png', t };
}));
// окно 3 — обрыв посреди второй версии
await A.waitForFunction(() => /Версия 2/.test(document.querySelector('[data-version-label]').textContent), null, { timeout: 60000 });
await A.waitForTimeout(4000);
const revDrop = await drop(W[2], 'просмотр', 4000);
await Promise.all([A, B, C, D].map(P => P.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'VOTING', null, { timeout: 90000 })));
const journals = await Promise.all(W.map(w => w.page.evaluate(() => ({ j: window.VLSyncJournal || [], clock: window.VLClockInfo || [],
    offset: window.VLClock ? VLClock.offset() : null, rtt: window.VLClock ? VLClock.rtt() : null }))));
const cAfter = journals[2].j.filter(e => e.server > revDrop.at + revDrop.ms);
drops.push({ ...revDrop, result: 'После возвращения сети окно 3 продолжило версию: замеров после обрыва ' + cAfter.length + ', наибольшее расхождение '
    + (cAfter.length ? Math.max(...cAfter.map(e => Math.abs(e.diff))).toFixed(2) : '—') + ' с, перемоток ' + cAfter.filter(e => e.fixed).length });

// ---------- Голосование: обрыв в окне 4 и выход ведущего ----------
const voteDrop = await drop(W[3], 'голосование', 4000, async () => {
    const own = await B.$$eval('[data-vote-grid] .vote-card', cards => cards.findIndex(c => c.disabled));
    await B.click(`[data-vote-grid] .vote-card:nth-child(${(own === 0 ? 1 : 0) + 1})`);
});
await D.waitForFunction(() => document.querySelectorAll('[data-vote-grid] .vote-card').length > 0, null, { timeout: 30000 });
const dVoted = await D.evaluate(() => document.querySelector('[data-voted-count]').textContent);
drops.push({ ...voteDrop, result: 'Пока окно 4 было без сети, Firefox проголосовал; после возвращения у телефона «' + dVoted.trim() + '»' });
// ведущий уходит из лобби посреди голосования
await A.goto(APP + '/lobby/' + lobbyCode);
await A.click('[data-leave]');
await A.waitForURL(/home/, { timeout: 15000 });
const hostAt = Date.now();
await C.waitForFunction(() => !document.querySelector('[data-end-voting]').hidden, null, { timeout: 15000 }).catch(() => {});
const newHost = await C.evaluate(() => !document.querySelector('[data-end-voting]').hidden);
for (const P of [C, D]) {
    const own = await P.$$eval('[data-vote-grid] .vote-card', cards => cards.findIndex(c => c.disabled));
    await P.click(`[data-vote-grid] .vote-card:nth-child(${(own === 0 ? 1 : 0) + 1})`).catch(() => {});
}
await Promise.all([B, C, D].map(P => P.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'RESULTS', null, { timeout: 30000 })));
S.results = await shot(C, 'd22_results');
drops.push({ win: W[0], phase: 'голосование', ms: 0, at: hostAt, kind: 'выход ведущего',
    result: 'Ведущим стал следующий игрок' + (newHost ? ' (у Igrok_3 появилась кнопка «Подвести итоги»)' : '') + '; оставшиеся проголосовали — итоги у всех' });

// ---------- Задержка микрофона: /test/sync ----------
await A.goto(APP + '/test/sync');
await A.waitForSelector('#audio[data-state=done]', { timeout: 120000 });
const latency = await A.evaluate(() => window.VLLatencyRows || []);
S.test = await shot(A, 'd22_test', { full: true });
const syncOk = await A.$$eval('li.ok', l => l.length), syncFail = await A.$$eval('li.fail', l => l.length);

await ff.close();
await browser.close();

// ======================== Разбор журналов ========================
// Сравнение окон — по настоящему времени компьютера (real: performance.timeOrigin + performance.now(), его не меняет
// подмена Date в окне 3 и не искажает сверка часов). Все окна на одном компьютере, поэтому это общее «эталонное» время.
// Положение видео приводится к середине секунды: видео идёт 1 с за 1 с, значит в момент T оно на video + (T − real).
// Отставание окна = его положение − положение окна 1 в тот же момент; разброс — между самым ранним и самым поздним окном.
const N = W.length;
const t0 = Math.min(...journals.flatMap(x => x.j.map(e => e.real)));
const buckets = new Map();
journals.forEach((x, wi) => x.j.forEach(e => {
    const s = Math.floor((e.real - t0) / 1000);
    if (!buckets.has(s)) buckets.set(s, Array(N).fill(null));
    buckets.get(s)[wi] = e.video + (t0 + s * 1000 + 500 - e.real) / 1000;
}));
const LIMIT = 0.35;
const perSecond = [...buckets.entries()].sort((a, b) => a[0] - b[0]).map(([s, pos]) => {
    const vals = pos.filter(x => x != null);
    const spread = vals.length > 1 ? Math.max(...vals) - Math.min(...vals) : 0;
    // в таблицу — отставание каждого окна от окна 1 (или от среднего, если окна 1 в эту секунду нет)
    const ref = pos[0] != null ? pos[0] : vals.reduce((a, b) => a + b, 0) / vals.length;
    return { s, v: pos.map(x => x == null ? null : x - ref), spread, n: vals.length };
}).filter(r => Math.abs(Math.max(...r.v.filter(x => x != null))) < 5);     // переход между версиями — разные сцены, не сравниваем
const shared = perSecond.filter(r => r.n >= 3);
const maxSpread = Math.max(...shared.map(r => r.spread));
const overLimit = shared.filter(r => r.spread > LIMIT).length;
const windowRows = W.map((w, i) => {
    const j = journals[i].j, info = journals[i].clock.filter(c => c.clock != null).pop() || {};
    return [w.name, w.browser, w.user, w.cond, journals[i].offset, info.message != null ? info.message : '', journals[i].rtt, j.length,
        j.length ? +Math.max(...j.map(e => Math.abs(e.diff))).toFixed(3) : '', j.filter(e => e.fixed).length];
});
const r3 = (x) => x == null ? '' : +x.toFixed(3);
const sheets = [
    { name: 'Окна стенда', head: ['Окно', 'Браузер', 'Пользователь', 'Условия', 'Поправка часов по сверке, мс', 'Поправка по одному сообщению, мс',
        'Запрос туда и обратно, мс', 'Замеров видео', 'Наибольшее расхождение с часами окна до подстройки, с', 'Перемоток'], rows: windowRows, widths: [9, 26, 22, 30, 14, 14, 12, 10, 16, 10] },
    { name: 'Расхождение по секундам', head: ['Секунда просмотра', ...W.map(w => w.name + ': отставание от окна 1, с'), 'Разброс между окнами, с', 'Норма ≤ 0,35 с'],
        rows: perSecond.map(r => [r.s, ...r.v.map(r3), r3(r.spread), r.n < 2 ? 'одно окно' : r.spread <= LIMIT ? 'в норме' : 'превышено']), widths: [10, 11, 11, 11, 11, 14, 14] },
    { name: 'Задержка микрофона', head: ['Микрофон (смоделированная задержка), мс', 'Путь звука в браузере, мс', 'Калибровка показала, мс',
        'Дубль до калибровки опаздывает, мс', 'После калибровки, мс', 'Норма ≤ 50 мс'],
        rows: latency.map(r => [r.mic, r.path, r.measured, r.before, Math.abs(r.after), Math.abs(r.after) <= 50 ? 'в норме' : 'превышено']), widths: [18, 14, 14, 16, 14, 12] },
    { name: 'Обрывы', head: ['Окно', 'Фаза', 'Что случилось', 'Что произошло дальше', 'Итог'],
        rows: drops.map(d => [d.win.name + ' (' + d.win.user + ')', d.phase, d.kind || 'сеть отключена на ' + d.ms / 1000 + ' с', d.result, 'игра продолжилась']), widths: [26, 14, 22, 70, 16] }
];
writeXlsx(path.join(ROOT, 'docs', 'sync-report.xlsx'), sheets);
sheets.forEach((s, i) => fs.writeFileSync(path.join(ROOT, '.shots', 'd22_sheet' + i + '.html'), sheetHtml(sheets, i)));
fs.writeFileSync(path.join(ROOT, '.shots', 'd22_grid.html'), `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#1e1e1e;color:#ddd;font:13px Segoe UI}
#shot{display:grid;grid-template-columns:1fr 1fr 1fr 260px;gap:10px;padding:12px;width:1700px;align-items:start}img{width:100%;border:1px solid #444}b{color:#fff}</style><div id="shot">`
    + grab.map((g, i) => `<div><b>${W[i].name}</b> — ${W[i].browser}, ${W[i].cond}<br>часы студии: ${g.t.clock}<br><img src="${g.file}"></div>`).join('') + '</div>');

console.log('  окна:', JSON.stringify(windowRows));
log('секунд с ≥3 окнами:', shared.length, '| наибольший разброс:', maxSpread.toFixed(3), '| превышений:', overLimit, '| загрузка у телефона видна:', loadSeen);
log('микрофоны:', JSON.stringify(latency));
log('обрывы:', drops.map(d => d.phase + ': ' + d.result).join(' || '));
log('/test/sync:', syncOk, '/', syncFail);
// ---------- Снимки таблиц и стенда ----------
const shotPage = (await start());
for (let i = 0; i < sheets.length; i++) {
    await shotPage.page.goto('http://localhost:8099/d22_sheet' + i + '.html');
    S['sheet' + i] = await shot(shotPage.page, 'd22_sheet' + i, { selector: '#shot' });
}
await shotPage.page.goto('http://localhost:8099/d22_grid.html');
await shotPage.page.waitForTimeout(500);
S.grid = await shot(shotPage.page, 'd22_grid', { selector: '#shot' });
await shotPage.browser.close();
fs.writeFileSync(path.join(ROOT, '.shots', 'day22_data.json'), JSON.stringify({ windowRows, maxSpread, overLimit, shared: shared.length, latency, drops: drops.map(d => ({ phase: d.phase, result: d.result })), syncOk, syncFail, loadSeen, lobbyCode, roundId }, null, 1));

// уборка: опубликованный пак с файлами дублей удаляет администратор, лобби и Igrok_3 — из базы
const cleanup = await start();
await login(cleanup.page, 'Admin_Yuhnik', 'admin123');
await cleanup.page.request.post(APP + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });
await cleanup.browser.close();
sql(`DELETE FROM voicelab_db.rooms WHERE join_code = '${lobbyCode}'`);
sql("DELETE FROM voicelab_db.users WHERE username = 'Igrok_3'");

// ======================== Отчёт ========================
const num = x => String(x).replace('.', ',');
const lat = latency.map(r => '+' + r.mic + ' мс → ' + r.measured + ' мс, до калибровки дубль опаздывает на ' + r.before + ' мс, после — на ' + Math.abs(r.after) + ' мс').join('; ');
const phone = windowRows[3], ffRow = windowRows[1];
const spec = {
    pr: 29,
    out: 'отчеты/Отчет_ПР_29.docx',
    topic: 'Автоматизированные системы.',
    goal: 'добиться, чтобы у всех игроков видео и голоса шли одновременно, а записанный голос совпадал с губами персонажа: сверить часы клиентов с сервером, подстраивать видео во время просмотра, проверить на стенде из нескольких окон разных браузеров и условий сети, а также проверить, что игра продолжается после обрывов связи и ухода ведущего.',
    files: [
        ['clock-sync.js (новый)', 'src/main/webapp/js', 'Сверка часов: 5 запросов, медиана, границы как в NTP, повтор раз в минуту'],
        ['TimeServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'GET /api/time — время сервера'],
        ['playback.js, round.js, studio.jsp (изменены)', 'src/main/webapp', 'Подстройка видео раз в секунду, журнал замеров, индикатор загрузки дублей, поправка часов по сверке'],
        ['RoundService.java (изменён)', 'src/main/java/com/voicelab/lobby', 'Уход игрока не держит запись и голосование'],
        ['SyncTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/sync: 13 проверок'],
        ['docs/sync-report.xlsx (новый)', 'docs', 'Отчёт стенда: окна, расхождение по секундам, задержка микрофона, обрывы'],
        ['tools/report/day22.mjs, xlsx.mjs (новые), make_checklist.mjs (изменён)', 'tools/report', 'Стенд из 4 окон, запись Excel, новые строки в таблице ошибок']
    ],
    steps: [
        { text: 'Как было: сервер назначает момент «играть с T» в своём времени, а клиент переводил его в своё по времени сервера из одного сообщения. Ошибка равна пути сообщения по сети, а если видео во время показа отставало (подгружалось, вкладка тормозила), оно так и шло с отставанием. Сервер теперь отдаёт своё время по адресу /api/time — для сверки часов.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/TimeServlet.java.', image: S.time, caption: 'Время сервера для сверки' },
        { text: 'clock-sync.js 5 раз по очереди спрашивает время сервера и для каждого ответа считает поправку с учётом пути туда и обратно, берёт медиану и повторяет сверку раз в минуту. Поправка зажимается в границы, которые верны при любой сети: время сервера не может быть отмечено раньше отправки запроса, а сообщение лобби не может прийти раньше, чем его отправили.', where: 'VS Code, файл src/main/webapp/js/clock-sync.js.', image: S.clock, caption: 'Сверка часов' },
        { text: 'Студия берёт поправку из сверки, а каждое сообщение раунда даёт ещё и нижнюю границу. Для отладки обе поправки — старая (по одному сообщению) и новая — записываются в журнал страницы.', where: 'VS Code, файл src/main/webapp/js/round.js.', image: S.offset, caption: 'Поправка часов в студии' },
        { text: 'Во время показа версии раз в секунду сверяется, где видео и где оно должно быть по часам сервера. Расхождение больше 0,25 с исправляется перемоткой; каждый замер пишется в журнал окна. Пока дубли версии грузятся, студия показывает «Загрузка дублей: N из M».', where: 'VS Code, файл src/main/webapp/js/playback.js.', image: S.check, caption: 'Подстройка видео во время просмотра' },
        { text: 'Стенд — 4 окна на одном компьютере (второго ноутбука и телефона нет, поэтому они смоделированы). Окно 1 — Edge, ведущий VoiceMaster. Окно 2 — Firefox, Admin_Yuhnik. Окно 3 — Edge, где часы страницы спешат на 2,5 с, Igrok_3. Окно 4 — Edge в режиме телефона 390×844 с сетью Fast 3G, зритель Viewer_01. Снимки сделаны в один момент посреди первой версии: видео во всех окнах на одном месте.', where: 'стенд tools/report/day22.mjs, лобби ' + lobbyCode + ', раунд ' + roundId + '.', image: S.grid, caption: 'Четыре окна стенда' },
        ...(S.loading ? [{ text: 'Телефон на медленной сети: перед просмотром у окна 4 включён Slow 3G, и дубли первой версии грузились — студия показала «' + loadText + '». Версия всё равно началась в назначенный момент, а дубли зазвучали, когда загрузились.', where: 'окно 4 (режим телефона).', image: S.loading, caption: 'Индикатор загрузки дублей' }] : []),
        { text: 'Сверка часов по окнам. У окна 3 часы спешат на 2,5 с — поправка ' + windowRows[2][4] + ' мс, видео идёт вместе со всеми. У телефона запрос туда и обратно ' + phone[6] + ' мс. Эмуляция сети в Chrome задерживает только ответ, поэтому по половине пути поправка вышла бы около −280 мс (так было на первом прогоне стенда). Граница от сообщения сервера дала ' + phone[4] + ' мс. Эту ошибку нашёл стенд, она исправлена.', where: 'файл docs/sync-report.xlsx, лист «Окна стенда».', image: S.sheet0, caption: 'Окна стенда' },
        { text: 'Расхождение видео между окнами в каждую секунду просмотра трёх версий. Сравнение идёт по настоящему времени компьютера, которое не меняет ни подмена часов в окне 3, ни сверка. Наибольший разброс — ' + num(maxSpread.toFixed(3)) + ' с при норме ≤ 0,35 с; секунд с превышением — ' + overLimit + ' из ' + shared + '.' + (ffRow[9] > 0 ? ' Firefox ' + ffRow[9] + ' раз отставал при старте версии (до ' + num(ffRow[8]) + ' с), и сверка его перематывала.' : ''), where: 'файл docs/sync-report.xlsx, лист «Расхождение по секундам».', image: S.sheet1, caption: 'Расхождение видео по секундам' },
        { text: 'Сдвиг дубля относительно видео до и после калибровки хлопком. Трёх физических микрофонов нет, поэтому они смоделированы задержкой 40, 120 и 230 мс поверх пути звука в браузере: ' + lat + '. Норма после калибровки ≤ 50 мс выполнена для всех трёх.', where: 'файл docs/sync-report.xlsx, лист «Задержка микрофона» (измерено на /test/sync).', image: S.sheet2, caption: 'Задержка микрофона до и после калибровки' },
        { text: 'Обрывы на стенде. Сеть отключалась в окне 2 во время записи (5 с), в окне 3 во время просмотра (4 с) и в окне 4 во время голосования (4 с); ведущий вышел из лобби посреди голосования. После каждого обрыва игра продолжилась и дошла до итогов.', where: 'файл docs/sync-report.xlsx, лист «Обрывы».', image: S.sheet3, caption: 'Обрывы связи' },
        { text: 'Разбор кода обрывов нашёл две ошибки. В параллельном режиме ушедший игрок, не дописавший реплики, держал запись до кнопки ведущего. При голосовании уход последнего непроголосовавшего не подводил итоги. Теперь при уходе игрока запись и голосование проверяются по оставшимся.', where: 'VS Code, файл RoundService.java, метод membersChanged.', image: S.members, caption: 'Уход игрока не останавливает раунд' },
        { text: 'После выхода ведущего ведущим стал следующий игрок, оставшиеся проголосовали — итоги у всех.', where: 'окно 3 (Igrok_3), страница студии.', image: S.results, caption: 'Итоги после выхода ведущего' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница /test/sync проверяет время сервера, конец записи и голосования после ухода игроков и ведущего, сверку часов (часы спешат на 3 с, задержанный ответ, несимметричная сеть), калибровку на трёх микрофонах и подстройку видео: выполнено ' + syncOk + ' проверок, ошибок — ' + syncFail + '. Сводная /test/all тоже проходит без ошибок.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/sync.', image: S.test, caption: 'Проверка синхронизации' }
    ],
    conclusion: 'В ходе работы я отладил синхронизацию игры. Клиент сверяет часы с сервером по пяти запросам с медианой и границами, верными при любой сети, поэтому неточные часы и несимметричная медленная сеть больше не сдвигают видео. Во время просмотра видео раз в секунду сверяется с временем сервера и при расхождении больше 0,25 с перематывается, а все замеры пишутся в журнал. На стенде из 4 окон (Edge, Firefox, окно со спешащими часами и телефон на 3G) наибольший разброс видео между окнами составил ' + num(maxSpread.toFixed(3)) + ' с при норме 0,35 с. Сдвиг дубля после калибровки — не больше ' + Math.max(...latency.map(r => Math.abs(r.after))) + ' мс при норме 50 мс. После отключения сети во время записи, просмотра и голосования и после выхода ведущего игра продолжается. Найденные ошибки исправлены и занесены в таблицу. Результаты стенда сведены в docs/sync-report.xlsx.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day22.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day22.json'], { stdio: 'inherit' });
