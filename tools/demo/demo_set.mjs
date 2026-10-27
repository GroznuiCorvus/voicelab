// VoiceLab — демонстрационный набор для защиты (день 25): 4 аккаунта, 3 пака из своих видео, готовая озвучка в галерее.
//   node tools/demo/deploy_clean.mjs && node tools/demo/demo_set.mjs
// Паки собраны из локальных файлов (не YouTube), чтобы показ не зависел от интернета. Видео — открытые фильмы
// Blender Foundation (CC BY): трейлер Sintel и Elephants Dream; тайм-коды реплик — по участкам речи, найденным
// тем же автопоиском, что и в редакторе. Готовая озвучка — на случай, если на защите не заработает микрофон.
import fs from 'node:fs';
import path from 'node:path';
import { launch, player, login, register, createPack, openLobby, startRound, recordAll, reviewAndVote, waitPhase,
    errors, sql, BASE, ORIGIN, SINTEL, ELEPHANTS, SHOTS } from './common.mjs';

export const ACCOUNTS = [
    { user: 'Admin_Yuhnik', pass: 'admin123', role: 'администратор', note: 'админ-панель, жалобы, блокировка' },
    { user: 'VoiceMaster', pass: 'user123', role: 'игрок (MAIN_USER)', note: 'ведущий лобби, автор пака «Страж ворот»' },
    { user: 'DubQueen', pass: 'user123', role: 'игрок (MAIN_USER)', note: 'зарегистрирована с кодом; автор паков Elephants Dream' },
    { user: 'Viewer_01', pass: 'guest123', role: 'гость (GUEST)', note: 'зритель: смотрит и голосует, не записывает' }
];
const CC = 'Blender Foundation, лицензия CC BY';
export const PACKS = [
    { author: 'VoiceMaster', file: SINTEL, start: 0, end: 27, poster: 8, title: 'Страж ворот', film: 'Sintel (трейлер)', credit: CC,
        characters: [{ name: 'Страж', color: '#5b9dff' }, { name: 'Синтел', color: '#ff6fb1' }],
        lines: [
            { character: 0, start: 5.1, end: 7.6, text: 'Что привело тебя в земли стражей?' },
            { character: 1, start: 9.4, end: 11.4, text: 'Я ищу одного друга.' },
            { character: 0, start: 12.2, end: 14.2, text: 'Кого-то очень дорогого?' },
            { character: 0, start: 16.4, end: 19.6, text: 'Родную душу, которую ты потеряла?' },
            { character: 1, start: 22.3, end: 26.0, text: 'Дракона. Маленького дракона.' }] },
    { author: 'DubQueen', file: ELEPHANTS, start: 158, end: 190, poster: 170, title: 'Совершенно безопасно', film: 'Elephants Dream', credit: CC,
        characters: [{ name: 'Пруг', color: '#ffd23f' }, { name: 'Эмо', color: '#5ee6a8' }],
        lines: [
            { character: 0, start: 1.6, end: 2.5, text: 'Эмо, не отставай.' },
            { character: 1, start: 8.5, end: 9.3, text: 'Куда мы идём?' },
            { character: 0, start: 10.6, end: 11.7, text: 'Тише. Слушай.' },
            { character: 0, start: 13.5, end: 14.5, text: 'Слева — машины.' },
            { character: 0, start: 16.8, end: 18.8, text: 'Справа — головорезы.' },
            { character: 1, start: 21.1, end: 24.6, text: 'А это точно не опасно?' },
            { character: 0, start: 25.4, end: 26.7, text: 'Всё безопасно.' },
            { character: 0, start: 29.2, end: 30.4, text: 'Совершенно безопасно.' }] },
    { author: 'DubQueen', file: ELEPHANTS, start: 245, end: 275, poster: 255, title: 'Дверь, за которой ничего нет', film: 'Elephants Dream', credit: CC,
        characters: [{ name: 'Эмо', color: '#5ee6a8' }, { name: 'Пруг', color: '#ffd23f' }],
        lines: [
            { character: 0, start: 0.8, end: 1.8, text: 'Постой!' },
            { character: 1, start: 4.3, end: 6.5, text: 'Ничего не трогай.' },
            { character: 0, start: 7.2, end: 12.5, text: 'Я только хотел посмотреть, что там за дверью.' },
            { character: 1, start: 13.1, end: 17.2, text: 'За этой дверью ничего нет. Совсем ничего.' },
            { character: 0, start: 17.8, end: 20.2, text: 'Тогда зачем её запирать?' },
            { character: 1, start: 22.0, end: 23.5, text: 'Чтобы ты спрашивал.' },
            { character: 0, start: 25.9, end: 28.0, text: 'Очень смешно.' }] }
];

const isMain = process.argv[1] && path.resolve(process.argv[1]) === path.resolve(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1'));
if (isMain) {
    const t0 = Date.now();
    const browser = await launch();
    const VM = await player('VoiceMaster');
    await login(VM, 'VoiceMaster', 'user123');
    const DQ = await player('DubQueen');
    if (sql("SELECT COUNT(*) FROM voicelab_db.users WHERE username='DubQueen'") === '0') {
        await register(DQ, 'DubQueen', 'dubqueen@voicelab.test', 'user123');
    } else await login(DQ, 'DubQueen', 'user123');
    await DQ.goto(BASE + '/profile');
    await DQ.fill('#bio', 'Озвучиваю за всех героев сразу. Люблю эффект «Робот».').catch(() => {});
    await DQ.click('form:has(#bio) button[type=submit]').catch(() => {});
    console.log('✔ аккаунты: ' + sql("SELECT GROUP_CONCAT(CONCAT(username,' (',role_type,')') ORDER BY id SEPARATOR ', ') FROM voicelab_db.users"));

    const ids = [];
    for (const pk of PACKS) {
        const P = pk.author === 'VoiceMaster' ? VM : DQ;
        const id = await createPack(P, pk);
        ids.push(id);
        console.log(`✔ пак ${id} «${pk.title}» (${pk.film}, ${pk.start}–${pk.end} с, реплик ${pk.lines.length})`);
    }

    // ---------- Готовая озвучка: раунд на троих, экспорт видео, галерея ----------
    const AD = await player('Admin_Yuhnik');
    await login(AD, 'Admin_Yuhnik', 'admin123');
    const all = [VM, DQ, AD];
    const code = await openLobby(VM, ids[1], [DQ, AD]);
    const roundId = await startRound(VM, all);
    await Promise.all([recordAll(VM, 'ROBOT'), recordAll(DQ, 'CHIPMUNK'), recordAll(AD, 'GIANT')]);
    await reviewAndVote(VM, all);
    await VM.waitForSelector('[data-finish-game]:not([hidden])');
    await Promise.all([VM.waitForURL(/results/, { timeout: 30000 }), VM.click('[data-finish-game]')]);
    console.log('✔ раунд ' + roundId + ' (лобби ' + code + ') сыгран: ' + sql(`SELECT GROUP_CONCAT(CONCAT(u.username,' — ',rp.score) ORDER BY rp.score DESC SEPARATOR ', ') FROM voicelab_db.round_players rp JOIN voicelab_db.users u ON u.id=rp.user_id WHERE rp.round_id=${roundId}`));
    await VM.click('section[aria-labelledby=export-title] [data-format=WEBM]');
    await VM.waitForFunction(() => document.querySelectorAll('[data-export] [data-export-list] li').length === 1, null, { timeout: 240000 });
    const replay = await VM.getAttribute('[data-export-list] li a', 'href');
    await VM.goto(ORIGIN + replay);
    await VM.click('[data-share]');
    await VM.waitForFunction(() => !document.querySelector('[data-share-row]').hidden, null, { timeout: 8000 });
    await VM.check('[data-public]');
    await VM.waitForFunction(() => /в галерее/.test(document.querySelector('[data-owner-status]').textContent), null, { timeout: 8000 });
    for (const P of [DQ, AD]) {
        await P.goto(ORIGIN + replay);
        await P.click('[data-like]');
        await P.waitForTimeout(500);
    }
    const exp = sql('SELECT CONCAT(id, \' \', file_format, \' \', ROUND(file_size/1024), \' КБ, лайков: \', (SELECT COUNT(*) FROM voicelab_db.export_likes l WHERE l.export_id=e.id)) FROM voicelab_db.exports e WHERE is_public=1 ORDER BY id DESC LIMIT 1');
    console.log('✔ готовая озвучка в галерее: экспорт ' + exp + ', ' + replay);
    await VM.goto(BASE + '/home');
    await VM.locator('section[aria-labelledby=gallery-title]').scrollIntoViewIfNeeded();
    await VM.locator('section[aria-labelledby=gallery-title]').screenshot({ path: path.join(SHOTS, 'd25_gallery.png') });
    // уведомления о лайках прочитаны — к защите колокольчик пустой
    await VM.request.post(BASE + '/api/notifications/read');
    await browser.close();

    fs.writeFileSync(path.join(SHOTS, 'demo_set.json'), JSON.stringify({ ids, roundId, replay, export: exp, accounts: ACCOUNTS.map(a => a.user), seconds: Math.round((Date.now() - t0) / 1000) }, null, 2));
    errors.forEach(e => console.log('  ✘ ошибка JS — ' + e));
    console.log(`готово за ${Math.round((Date.now() - t0) / 1000)} с, ошибок JavaScript: ${errors.length}`);
    process.exitCode = errors.length ? 1 : 0;
}
