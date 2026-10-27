// VoiceLab — дымовой прогон интерфейса после рефакторинга (день 23): все места, где скрипты перешли на api.js.
//   node tools/report/smoke23.mjs   (нужен запущенный Tomcat, видео C:\dev\samples\sintel_trailer-480p.mp4)
// Ошибки JavaScript на страницах (pageerror) считаются провалом. Пак и лобби в конце удаляются.
import { start, login, APP } from './shots.mjs';

const SAMPLE = 'C:/dev/samples/sintel_trailer-480p.mp4';
const { browser, page: A } = await start();
const results = [];
const errors = [];
const ok = (text, cond) => { results.push((cond ? '✔ ' : '✘ ') + text); };
function watch(P, who) {
    P.on('pageerror', e => errors.push(who + ': ' + e.message));
    P.on('dialog', d => d.accept());
}
watch(A, 'VoiceMaster');
async function another(user, pass) {
    const c = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ru-RU' });
    await c.grantPermissions(['microphone'], { origin: 'http://localhost:8080' });
    const p = await c.newPage();
    watch(p, user);
    await login(p, user, pass);
    return p;
}

// ---------- Каталог: лайк, подписка, поиск без перезагрузки ----------
await login(A, 'VoiceMaster', 'user123');
await A.goto(APP + '/packs/6');
const before = await A.textContent('[data-like-count]');
await A.click('[data-like]');
await A.waitForFunction(b => document.querySelector('[data-like-count]').textContent !== b, before, { timeout: 5000 });
const after = await A.textContent('[data-like-count]');
await A.click('[data-like]');
await A.waitForFunction(b => document.querySelector('[data-like-count]').textContent === b, before, { timeout: 5000 });
ok('Лайк пака: ' + before + ' → ' + after + ' → ' + before + ' (VLApi.post)', +after === +before + 1 || +after === +before - 1);
await A.click('[data-subscribe]');
await A.waitForFunction(() => document.querySelector('[data-subscribe]').getAttribute('aria-pressed') === 'true', null, { timeout: 5000 });
await A.click('[data-subscribe]');
await A.waitForFunction(() => document.querySelector('[data-subscribe]').getAttribute('aria-pressed') === 'false', null, { timeout: 5000 });
ok('Подписка на пак включается и выключается', true);
await A.goto(APP + '/home');
await A.fill('#catalog-q', 'Spring');
await A.waitForFunction(() => document.querySelector('[data-total]').textContent.includes('1'), null, { timeout: 5000 });
ok('Поиск в каталоге без перезагрузки (VLApi.get): ' + (await A.textContent('[data-total]')).trim(), true);
await A.click('[data-bell-toggle]');
await A.waitForFunction(() => !document.querySelector('[data-bell-panel]').hidden, null, { timeout: 5000 });
ok('Колокольчик открывается, список загружен', true);

// ---------- Пак из своего видео ----------
await A.goto(APP + '/packs/new');
await A.setInputFiles('#videoFile', SAMPLE);
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 30000 });
await A.fill('#clipStart', '0'); await A.locator('#clipStart').dispatchEvent('change');
await A.fill('#clipEnd', '12'); await A.locator('#clipEnd').dispatchEvent('change');
await A.evaluate(() => { document.querySelector('[data-video]').currentTime = 6; });
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2);
await A.fill('#title', 'Дымовой прогон'); await A.fill('#film', 'Sintel'); await A.fill('#credit', 'Blender Foundation, лицензия CC BY');
await Promise.all([A.waitForNavigation(), A.click('[data-submit]')]);
const packId = A.url().match(/packs\/(\d+)/)[1];
const markup = { characters: [{ name: 'Страж', color: '#5b9dff' }, { name: 'Синтел', color: '#ff6fb1' }], lines: [
    { character: 0, start: 5.1, end: 7.6, text: 'Что привело тебя сюда?' },
    { character: 1, start: 9.0, end: 11.0, text: 'Я ищу дракона.' }] };
await A.evaluate(async ({ id, m }) => fetch('/VoiceLab/packs/markup?id=' + id, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(m) }), { id: packId, m: markup });
await A.request.post(APP + '/packs/publish', { form: { id: packId, rights: 'on' }, maxRedirects: 0 });

// ---------- Лобби: приглашение, раунд ----------
await A.goto(APP + '/packs/' + packId);
await Promise.all([A.waitForNavigation(), A.click('form[action$="/lobby/new"] button')]);
const code = A.url().split('/').pop();
await A.fill('[data-invite-q]', 'Admin');
await A.waitForSelector('[data-invite-list] li', { timeout: 5000 });
ok('Поиск игрока для приглашения (VLApi.get): ' + (await A.textContent('[data-invite-list] li b')), true);
const B = await another('Admin_Yuhnik', 'admin123');
await B.goto(APP + '/lobby/' + code);
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 2, null, { timeout: 10000 });
for (const P of [B, A]) { await P.waitForSelector('[data-ready]:not([hidden])'); await P.click('[data-ready]'); }
await A.waitForFunction(() => !document.querySelector('[data-start]').disabled, null, { timeout: 10000 });
await Promise.all([A.waitForURL(/studio/, { timeout: 20000 }), B.waitForURL(/studio/, { timeout: 20000 }), A.click('[data-start]')]);
const roundId = A.url().split('/').pop();
for (const P of [A, B]) await P.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 20000 });

let effectText = '';
async function record(P) {
    for (let i = 0; i < 2; i++) {
        const left = await P.evaluate(() => [...document.querySelectorAll('[data-my-lines] .tag')].filter(t => t.textContent === 'не записано').length);
        if (!left) break;
        await P.click('[data-record]');
        await P.waitForFunction(() => !document.querySelector('[data-review]').hidden || document.querySelector('[data-record-status]').classList.contains('is-error')
            || document.querySelector('[data-studio]').getAttribute('data-phase') !== 'RECORDING', null, { timeout: 40000 });
        if (await P.getAttribute('[data-studio]', 'data-phase') !== 'RECORDING') break;
        if (i === 0) {
            // эффект после записи — без перезаписи (VLApi.post /api/takes/effect)
            await P.selectOption('[data-effect]', 'ECHO');
            await P.waitForFunction(() => /сохранён/.test(document.querySelector('[data-effect-status]').textContent), null, { timeout: 5000 });
            effectText = (await P.textContent('[data-effect-status]')).trim();
        }
        await P.waitForTimeout(2000);
        if (!(await P.isHidden('[data-next-line]'))) await P.click('[data-next-line]');
    }
}
await record(B);
const status = await B.textContent('[data-record-status]');
ok('Дубли записаны и приняты сервером (VLApi.post с FormData): «' + status.trim() + '»', /записан|перезаписан/i.test(status));
ok('Эффект сменён без перезаписи: «' + effectText + '»', /Эхо.*сохранён/.test(effectText));
await record(A);
await Promise.all([A, B].map(P => P.waitForFunction(() => /REVIEW|VOTING/.test(document.querySelector('[data-studio]').getAttribute('data-phase')), null, { timeout: 30000 })));
for (let i = 0; i < 3; i++) {
    if (await A.getAttribute('[data-studio]', 'data-phase') === 'VOTING') break;
    await A.click('[data-next-version]').catch(() => {});
    await A.waitForTimeout(1200);
}
await B.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'VOTING', null, { timeout: 20000 });
for (const P of [A, B]) {
    const own = await P.$$eval('[data-vote-grid] .vote-card', c => c.findIndex(x => x.disabled));
    await P.click(`[data-vote-grid] .vote-card:nth-child(${(own === 0 ? 1 : 0) + 1})`);
}
await A.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-phase') === 'RESULTS', null, { timeout: 20000 });
await A.waitForSelector('[data-finish-game]:not([hidden])');
await Promise.all([A.waitForURL(/results/, { timeout: 20000 }), A.click('[data-finish-game]')]);
ok('Раунд дошёл до итогов (опрос /api/rounds через VLApi.get)', true);

// ---------- Экспорт и страница просмотра ----------
await A.click('section[aria-labelledby=export-title] [data-format=WAV]');
await A.waitForFunction(() => document.querySelectorAll('[data-export] [data-export-list] li').length === 1, null, { timeout: 60000 });
ok('Экспорт WAV (сценарий пака через VLApi.get): ' + (await A.textContent('[data-export-status]')).trim(), true);
const replay = await A.getAttribute('[data-export-list] li a', 'href');
await A.goto('http://localhost:8080' + replay);
await A.click('[data-share]');
await A.waitForFunction(() => !document.querySelector('[data-share-row]').hidden, null, { timeout: 5000 });
await A.check('[data-public]');
await A.waitForFunction(() => /в галерее/.test(document.querySelector('[data-owner-status]').textContent), null, { timeout: 5000 });
ok('«Поделиться» и показ в галерее (VLApi.post)', true);
await B.goto('http://localhost:8080' + replay);
await B.click('[data-like]');
await B.waitForFunction(() => document.querySelector('[data-likes]').textContent === '1', null, { timeout: 5000 });
ok('Лайк озвучки вторым игроком', true);
await A.goto(APP + '/home');
await A.waitForFunction(() => document.querySelector('[data-bell-count]') && !document.querySelector('[data-bell-count]').hidden, null, { timeout: 5000 });
ok('Владельцу пришло уведомление о лайке (счётчик ' + (await A.textContent('[data-bell-count]')) + ')', true);
await A.click('[data-bell-toggle]');
await A.click('[data-bell-read]');
await A.waitForFunction(() => document.querySelector('[data-bell-count]').hidden, null, { timeout: 5000 });
ok('«Прочитать все» сбросило счётчик (VLApi.post с keepalive)', true);

// уборка: пак с файлами — администратором, лобби — из базы
await B.request.post(APP + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });
await A.request.post(APP + '/api/notifications/read');
await browser.close();
const { execFileSync } = await import('node:child_process');
execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-e', `DELETE FROM voicelab_db.rooms WHERE join_code = '${code}'; DELETE FROM voicelab_db.notifications WHERE type = 'EXPORT_LIKED'`], { stdio: 'ignore' });

results.forEach(r => console.log('  ' + r));
errors.forEach(e => console.log('  ✘ ошибка JS — ' + e));
console.log('итого: ' + results.filter(r => r.startsWith('✔')).length + ' из ' + results.length + ', ошибок JavaScript: ' + errors.length + ', раунд ' + roundId);
process.exitCode = results.some(r => r.startsWith('✘')) || errors.length ? 1 : 0;
