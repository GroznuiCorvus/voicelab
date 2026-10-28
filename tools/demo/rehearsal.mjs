// VoiceLab — репетиция демонстрации на защите (день 25): весь сценарий от регистрации до админ-панели.
//   node tools/demo/rehearsal.mjs <номер>   (чистый Tomcat из deploy_clean.mjs и демо-набор из demo_set.mjs)
// Сценарий: регистрация с кодом → создание пака → лобби на 3 игроков (два ПК и телефон) → параллельный раунд
// с голосованием → режим «По ролям» → экспорт → админ-панель. Каждый этап засекается; любая ошибка или ошибка
// JavaScript на странице — сбой репетиции. После репетиции её пак, лобби и аккаунт удаляются, демо-набор не меняется.
import fs from 'node:fs';
import path from 'node:path';
import { launch, player, login, register, createPack, openLobby, startRound, recordAll, reviewAndVote, playTurns, waitPhase,
    shot, errors, sql, BASE, ORIGIN, SINTEL, SHOTS } from './common.mjs';

const N = process.argv[2] || '1';
const SHOT = process.argv.includes('--shots');
const stages = [];
const t0 = Date.now();
let last = t0;
function stage(name, detail) {
    const now = Date.now();
    stages.push({ name, detail, seconds: Math.round((now - last) / 100) / 10 });
    console.log(`✔ ${name} — ${((now - last) / 1000).toFixed(1)} с${detail ? ' · ' + detail : ''}`);
    last = now;
}
const S = {};
const snap = async (p, name, sel) => { if (SHOT) S[name] = await shot(p, 'd25_' + name, sel); };

const browser = await launch();
const user = 'Rehearsal' + N + '_' + Date.now().toString(36).slice(-4);
const email = user.toLowerCase() + '@voicelab.test';
let packId = null, code = null, failed = null;
const pages = [];
try {
    // ---------- 1. Регистрация с кодом ----------
    const A = await player(user);
    await register(A, user, email, 'demo2026');
    await snap(A, 'registered');
    stage('Регистрация с кодом из письма', user);

    // ---------- 2. Создание пака ----------
    packId = await createPack(A, { file: SINTEL, start: 0, end: 27, poster: 8, title: 'Репетиция ' + N, film: 'Sintel (трейлер)', credit: 'Blender Foundation, лицензия CC BY',
        characters: [{ name: 'Страж', color: '#5b9dff' }, { name: 'Синтел', color: '#ff6fb1' }],
        lines: [{ character: 0, start: 5.1, end: 7.6, text: 'Что привело тебя в земли стражей?' },
            { character: 1, start: 9.4, end: 11.4, text: 'Я ищу одного друга.' },
            { character: 0, start: 12.2, end: 14.2, text: 'Кого-то очень дорогого?' },
            { character: 1, start: 22.3, end: 26.0, text: 'Дракона. Маленького дракона.' }] });
    await A.goto(BASE + '/packs/' + packId);
    await snap(A, 'pack');
    stage('Пак из своего видео создан и опубликован', 'пак ' + packId);

    // ---------- 3. Лобби на троих: два ПК и телефон ----------
    const B = await player('VoiceMaster');
    await login(B, 'VoiceMaster', 'user123');
    const C = await player('DubQueen (телефон)', { phone: true });
    await login(C, 'DubQueen', 'user123');
    const all = [A, B, C];
    pages.push(...all);
    code = await openLobby(A, packId, [B, C]);
    await snap(C, 'lobby_phone');
    stage('Лобби на 3 игроков', 'код ' + code + ', DubQueen с телефона');

    // ---------- 4. Параллельный раунд с голосованием ----------
    const r1 = await startRound(A, all);
    await Promise.all([recordAll(A, 'ECHO'), recordAll(B, 'ROBOT'), recordAll(C, 'CHIPMUNK')]);
    await reviewAndVote(A, all);
    if (SHOT) { await A.locator('[data-next-round]').scrollIntoViewIfNeeded(); await A.waitForTimeout(1500); }
    await snap(A, 'results1');
    const score1 = sql(`SELECT GROUP_CONCAT(CONCAT(u.username,' ',rp.score) ORDER BY rp.score DESC SEPARATOR ', ') FROM voicelab_db.round_players rp JOIN voicelab_db.users u ON u.id=rp.user_id WHERE rp.round_id=${r1}`);
    stage('Параллельный раунд с голосованием', 'раунд ' + r1 + ': ' + score1);

    // ---------- 5. Режим «По ролям» ----------
    await A.waitForSelector('[data-next-round]:not([hidden])');
    await Promise.all([...all.map(p => p.waitForURL(/\/lobby\//, { timeout: 20000 })), A.click('[data-next-round]')]);
    await A.click('[data-settings] label:has(input[value=CHARACTER])');
    await B.waitForSelector('[data-roles]:not([hidden]) [data-role-list] li');
    await B.click('[data-role-list] li:nth-child(2) button');            // VoiceMaster берёт Синтел, Стража получит ведущий
    await A.waitForFunction(() => /VoiceMaster/.test(document.querySelector('[data-role-list] li:nth-child(2) .role-owner').textContent), null, { timeout: 10000 });
    await snap(A, 'roles', '[data-roles]');
    const r2 = await startRound(A, all);
    await playTurns(A, all);
    const cast = sql(`SELECT GROUP_CONCAT(CONCAT(u.username,' — ',IFNULL(c.name,'зритель')) SEPARATOR ', ') FROM voicelab_db.round_players rp JOIN voicelab_db.users u ON u.id=rp.user_id LEFT JOIN voicelab_db.pack_characters c ON c.id=rp.character_id WHERE rp.round_id=${r2}`);
    stage('Раунд «По ролям»', 'раунд ' + r2 + ': ' + cast);

    // ---------- 6. Экспорт ----------
    await A.waitForSelector('[data-finish-game]:not([hidden])');
    await Promise.all([A.waitForURL(/results/, { timeout: 30000 }), A.click('[data-finish-game]')]);
    await A.click('section[aria-labelledby=export-title] [data-format=MP3]');
    await A.waitForFunction(() => document.querySelectorAll('[data-export] [data-export-list] li').length === 1, null, { timeout: 120000 });
    const exp = (await A.textContent('[data-export-status]')).trim();
    await snap(A, 'export', 'section[aria-labelledby=export-title]');
    stage('Экспорт MP3', exp);

    // ---------- 7. Админ-панель ----------
    const D = await player('Admin_Yuhnik');
    await login(D, 'Admin_Yuhnik', 'admin123');
    await D.goto(BASE + '/admin?tab=users&q=' + encodeURIComponent(user));
    await D.waitForSelector('text=' + user);
    await D.click('[data-block]');
    await D.selectOption('#block-days', '1');
    await D.fill('#block-reason', 'Репетиция: проверка блокировки');
    await snap(D, 'admin_dialog');
    await Promise.all([D.waitForNavigation(), D.click('#block-dialog button[type=submit]')]);
    await A.waitForURL(/login\?blocked/, { timeout: 10000 });     // новый игрок вышел сразу, без перезагрузки
    await snap(D, 'admin');
    stage('Админ-панель', 'игрок ' + user + ' найден и заблокирован на 1 день — сразу вышел');
    if (errors.length) throw new Error('ошибки JavaScript: ' + errors.join('; '));
} catch (e) {
    failed = e.message.split('\n')[0];
    console.log('✘ сбой: ' + failed);
    for (const p of pages) {
        const st = await p.evaluate(() => { const q = s => document.querySelector(s); return [location.pathname, q('[data-studio]') && q('[data-studio]').getAttribute('data-phase'),
            q('[data-record-status]') && q('[data-record-status]').textContent.trim(), [...document.querySelectorAll('[data-my-lines] .tag')].map(t => t.textContent).join('/'),
            q('[data-review]') && !q('[data-review]').hidden ? 'review' : '',
            q('[data-mic-hint]') && q('[data-mic-hint]').textContent.trim(), q('[data-record]') && (q('[data-record]').disabled ? 'кнопка недоступна' : 'кнопка доступна')].join(' | '); }).catch(e => e.message);
        console.log('    ' + p.who + ': ' + st);
        console.log('      ' + (p.trail || []).slice(-8).join(' → '));
        await p.screenshot({ path: path.join(SHOTS, 'rehearsal_fail_' + pages.indexOf(p) + '.png') }).catch(() => {});
    }
}
await browser.close();

// ---------- Уборка: демо-набор остаётся как был ----------
const uid = sql(`SELECT id FROM voicelab_db.users WHERE username='${user}'`);
if (uid) {
    const B2 = await (async () => { await launch(); const p = await player('cleanup'); await login(p, 'Admin_Yuhnik', 'admin123'); return p; })();
    if (packId) await B2.request.post(BASE + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });
    await B2.context().browser().close();
    sql(`DELETE FROM voicelab_db.rooms WHERE owner_id=${uid}; DELETE FROM voicelab_db.notifications WHERE user_id=${uid}; DELETE FROM voicelab_db.users WHERE id=${uid}`);
}
const total = Math.round((Date.now() - t0) / 1000);
fs.writeFileSync(path.join(SHOTS, `rehearsal_${N}.json`), JSON.stringify({ n: N, user, stages, total, failed, errors, shots: S }, null, 2));
// журнал всех прогонов за подготовку — для сценария демонстрации
fs.appendFileSync(path.join(SHOTS, 'rehearsal_log.jsonl'), JSON.stringify({ at: new Date().toISOString(), n: N, total, failed }) + '\n');
console.log(`репетиция ${N}: ${failed ? 'СБОЙ' : 'без сбоев'}, этапов ${stages.length} из 7, ${total} с, ошибок JavaScript: ${errors.length}`);
process.exitCode = failed ? 1 : 0;
