// VoiceLab — общее для сценариев защиты (день 25): браузер с поддельным микрофоном, вход, код подтверждения из журнала,
// игроки на ПК и телефоне, создание пака из своего видео, раунд в параллельном режиме и по ролям.
// Адрес — https://localhost:8443/VoiceLab (чистый Tomcat из deploy_clean.mjs); самоподписанный сертификат принимается.
// Другой сервер: VL_BASE=http://localhost:8080/VoiceLab VL_TOMCAT=C:\dev\tomcat9 node tools/demo/rehearsal.mjs 1
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
import { execFileSync, execSync } from 'node:child_process';

const require = createRequire(import.meta.url);
const npmRoot = execSync('npm root -g').toString().trim();
const { chromium, devices } = require(path.join(npmRoot, '@playwright', 'cli', 'node_modules', 'playwright'));

export const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..', '..');
export const BASE = process.env.VL_BASE || 'https://localhost:8443/VoiceLab';
export const ORIGIN = new URL(BASE).origin;
export const TOMCAT = process.env.VL_TOMCAT || 'C:\\dev\\voicelab-demo\\apache-tomcat-9.0.123';   // VL_TOMCAT — другой Tomcat (журнал с кодами подтверждения)
export const SHOTS = path.join(ROOT, '.shots');
export const SINTEL = 'C:/dev/samples/sintel_trailer-480p.mp4';
export const ELEPHANTS = 'C:/dev/samples/ed_1024_512kb.mp4';

export const errors = [];
let browser;

export async function launch() {
    browser = await chromium.launch({ channel: 'msedge', args: ['--use-fake-ui-for-media-stream', '--use-fake-device-for-media-stream'] });
    return browser;
}

/** Новый игрок: ПК (1440×900) или телефон (Pixel 7). Ошибки JavaScript собираются в errors. */
export async function player(who, { phone = false } = {}) {
    const ctx = await browser.newContext({
        ...(phone ? devices['Pixel 7'] : { viewport: { width: 1440, height: 900 } }),
        locale: 'ru-RU', ignoreHTTPSErrors: true
    });
    await ctx.grantPermissions(['microphone'], { origin: ORIGIN });
    const p = await ctx.newPage();
    p.on('pageerror', e => errors.push(who + ': ' + e.message));
    p.on('dialog', d => d.accept());
    p.who = who;
    p.trail = [];       // загрузки страниц и нажатия — для разбора сбоя
    const t0 = Date.now();
    p.on('framenavigated', f => { if (f === p.mainFrame()) p.trail.push(((Date.now() - t0) / 1000).toFixed(1) + ' с ' + new URL(f.url()).pathname); });
    return p;
}

export async function login(p, user, pass) {
    await p.goto(BASE + '/login');
    await p.fill('#login', user);
    await p.fill('#password', pass);
    await Promise.all([p.waitForNavigation(), p.click('button[type=submit]')]);
    if (/\/login/.test(p.url())) throw new Error('не удалось войти: ' + user);
}

/** Код подтверждения из журнала Tomcat: почта на стенде не настроена, письмо «уходит» в журнал. */
export function codeFor(email) {
    const dir = path.join(TOMCAT, 'logs');
    const files = fs.readdirSync(dir).filter(f => f.startsWith('catalina.') && f.endsWith('.log')).sort();
    let code = null;
    for (const f of files) {
        for (const m of fs.readFileSync(path.join(dir, f), 'utf8').matchAll(/Код для (\S+): (\d{6})/g)) if (m[1] === email) code = m[2];
    }
    if (!code) throw new Error('в журнале нет кода для ' + email);
    return code;
}

/** Регистрация с подтверждением кодом. */
export async function register(p, username, email, pass) {
    await p.goto(BASE + '/register');
    await p.fill('#username', username);
    await p.fill('#email', email);
    await p.fill('#password', pass);
    await p.fill('#confirm', pass);
    await Promise.all([p.waitForURL(/register\/verify/), p.click('form button[type=submit]')]);
    await p.waitForTimeout(300);
    await p.fill('#code', codeFor(email));
    await Promise.all([p.waitForNavigation(), p.click('form[action$="/register/verify"] button[type=submit]')]);
    if (/\/register/.test(p.url())) throw new Error('регистрация не завершилась: ' + (await p.textContent('.notice-error').catch(() => '')));
}

/** Пак из своего видео: мастер /packs/new, разметка JSON, публикация. Возвращает ID пака. */
export async function createPack(p, { file, start, end, title, film, credit, characters, lines, poster }) {
    await p.goto(BASE + '/packs/new');
    await p.setInputFiles('#videoFile', file);
    await p.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 60000 });
    await p.fill('#clipStart', String(start)); await p.locator('#clipStart').dispatchEvent('change');
    await p.fill('#clipEnd', String(end)); await p.locator('#clipEnd').dispatchEvent('change');
    await p.evaluate(t => { document.querySelector('[data-video]').currentTime = t; }, poster ?? (start + end) / 2);
    await p.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2, null, { timeout: 30000 });
    await p.fill('#title', title); await p.fill('#film', film); await p.fill('#credit', credit);
    await Promise.all([p.waitForNavigation({ timeout: 180000 }), p.click('[data-submit]')]);
    const id = p.url().match(/packs\/(?:edit\?id=)?(\d+)/)[1];
    const r = await p.evaluate(async ({ base, id, m }) => (await fetch(base + '/packs/markup?id=' + id, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(m) })).status,
        { base: new URL(BASE).pathname, id, m: { characters, lines } });
    if (r !== 200) throw new Error('разметка не сохранена: ' + r);
    await p.request.post(BASE + '/packs/publish', { form: { id, rights: 'on' }, maxRedirects: 0 });
    return id;
}

export const phase = p => p.getAttribute('[data-studio]', 'data-phase');
export const waitPhase = (p, ph, timeout = 40000) => p.waitForFunction(x => document.querySelector('[data-studio]').getAttribute('data-phase') === x, ph, { timeout });

/** Лобби пака: ведущий создаёт, остальные входят по коду. Возвращает код лобби. */
export async function openLobby(host, packId, others) {
    await host.goto(BASE + '/packs/' + packId);
    await Promise.all([host.waitForNavigation(), host.click('form[action$="/lobby/new"] button')]);
    const code = host.url().split('/').pop();
    for (const p of others) {
        await p.goto(BASE + '/home');
        await p.goto(BASE + '/lobby/' + code);
    }
    await host.waitForFunction(n => document.querySelectorAll('[data-players] li').length === n, others.length + 1, { timeout: 15000 });
    return code;
}

/** Все готовы → ведущий нажимает «Начать» → у всех студия. Возвращает ID раунда. */
export async function startRound(host, all) {
    for (const p of all) { await p.waitForSelector('[data-ready]:not([hidden])'); await p.click('[data-ready]'); }
    await host.waitForFunction(() => !document.querySelector('[data-start]').disabled, null, { timeout: 15000 });
    await Promise.all([...all.map(p => p.waitForURL(/studio/, { timeout: 30000 })), host.click('[data-start]')]);
    return host.url().split('/').pop();
}

/** Параллельный режим: игрок записывает все свои реплики (каждый дубль сразу проигрывается). */
export async function recordAll(p, effect) {
    await p.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 30000 });
    for (let i = 0; i < 12; i++) {
        const left = await p.evaluate(() => [...document.querySelectorAll('[data-my-lines] .tag')].filter(t => t.textContent === 'не записано').length);
        if (!left || await phase(p) !== 'RECORDING') break;
        await p.click('[data-record]');
        p.trail.push('нажата «Записать», реплик осталось ' + left);
        await p.waitForFunction(() => !document.querySelector('[data-review]').hidden || document.querySelector('[data-record-status]').classList.contains('is-error')
            || document.querySelector('[data-studio]').getAttribute('data-phase') !== 'RECORDING', null, { timeout: 60000 });
        if (await phase(p) !== 'RECORDING') break;
        const err = await p.evaluate(() => document.querySelector('[data-record-status]').classList.contains('is-error') ? document.querySelector('[data-record-status]').textContent : '');
        if (err) throw new Error(p.who + ': ' + err);
        if (effect && i === 0) {
            await p.selectOption('[data-effect]', effect);
            await p.waitForFunction(() => /сохранён/.test(document.querySelector('[data-effect-status]').textContent), null, { timeout: 8000 });
        }
        await p.waitForTimeout(1500);
        if (!(await p.isHidden('[data-next-line]'))) await p.click('[data-next-line]');
    }
}

/** Просмотр версий (ведущий листает) и голосование: каждый — за первую чужую версию. */
export async function reviewAndVote(host, all) {
    await Promise.all(all.map(p => p.waitForFunction(() => /REVIEW|VOTING/.test(document.querySelector('[data-studio]').getAttribute('data-phase')), null, { timeout: 60000 })));
    for (let i = 0; i < 8 && await phase(host) !== 'VOTING'; i++) {
        await host.click('[data-next-version]').catch(() => {});
        await host.waitForTimeout(1200);
    }
    for (const p of all) {
        await waitPhase(p, 'VOTING', 30000);
        const own = await p.$$eval('[data-vote-grid] .vote-card', c => c.findIndex(x => x.disabled));
        await p.click(`[data-vote-grid] .vote-card:nth-child(${(own === 0 ? 1 : 0) + 1})`);
    }
    await waitPhase(host, 'RESULTS', 30000);
}

/** «По ролям»: ход за ходом — у кого кнопка записи активна, тот записывает и передаёт ход. */
export async function playTurns(host, all) {
    for (const p of all) await p.waitForFunction(() => document.querySelector('[data-turn-queue] li'), null, { timeout: 30000 });
    for (let guard = 0; guard < 30; guard++) {
        if (await phase(host) !== 'RECORDING') break;
        let turn = null;
        for (const p of all) if (!(await p.isDisabled('[data-record]').catch(() => true))) { turn = p; break; }
        if (!turn) { await host.waitForTimeout(500); continue; }
        await turn.click('[data-record]');
        await turn.waitForFunction(() => !document.querySelector('[data-review]').hidden || document.querySelector('[data-record-status]').classList.contains('is-error'), null, { timeout: 60000 });
        const err = await turn.evaluate(() => document.querySelector('[data-record-status]').classList.contains('is-error') ? document.querySelector('[data-record-status]').textContent : '');
        if (err) throw new Error(turn.who + ': ' + err);
        await turn.waitForTimeout(1500);
        const before = await host.evaluate(() => document.querySelectorAll('[data-turn-queue] li.is-done, [data-turn-queue] li.is-skipped').length);
        await turn.click('[data-next-line]');
        await host.waitForFunction(b => document.querySelectorAll('[data-turn-queue] li.is-done, [data-turn-queue] li.is-skipped').length > b
            || document.querySelector('[data-studio]').getAttribute('data-phase') !== 'RECORDING', before, { timeout: 15000 });
    }
    await Promise.all(all.map(p => waitPhase(p, 'RESULTS', 90000)));
}

export async function shot(p, name, selector) {
    const file = path.join(SHOTS, name + '.png');
    if (selector) {
        await p.addStyleTag({ content: '.topbar { position: static !important; }' }).catch(() => {});
        await p.locator(selector).first().screenshot({ path: file });
    } else await p.screenshot({ path: file });
    return path.relative(ROOT, file).replace(/\\/g, '/');
}

export function sql(query) {
    return execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '--default-character-set=utf8mb4', '-N', '-e', query],
        { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim();
}
