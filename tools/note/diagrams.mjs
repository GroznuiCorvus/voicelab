// VoiceLab — схемы для пояснительной записки (день 24): архитектура, ER-диаграмма, BPMN-схемы раунда.
//   node tools/note/diagrams.mjs        (нужен запущенный tools/report/serve.mjs — он отдаёт страницы из .shots)
// Каждая схема — HTML-страница с SVG в .shots/note/, снимок — docs/note/img/<имя>.png.
import fs from 'node:fs';
import path from 'node:path';
import { start, shot, ROOT } from '../report/shots.mjs';

const OUT = path.join(ROOT, '.shots', 'note');
const IMG = path.join(ROOT, 'docs', 'note', 'img');
fs.mkdirSync(OUT, { recursive: true });
fs.mkdirSync(IMG, { recursive: true });
const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const page = (w, h, css, body) => `<!DOCTYPE html><html><head><meta charset="UTF-8"><style>
body{margin:0;background:#fff;font:14px 'Segoe UI',Arial,sans-serif;color:#1f2328}
#shot{position:relative;width:${w}px;height:${h}px;background:#fff}${css}</style></head><body><div id="shot">${body}</div></body></html>`;

// ======================== Архитектура ========================
function architecture() {
    const box = (x, y, w, h, title, lines, cls = '') => `<div class="b ${cls}" style="left:${x}px;top:${y}px;width:${w}px;height:${h}px"><h4>${esc(title)}</h4>${lines.map(l => `<div>${esc(l)}</div>`).join('')}</div>`;
    const body = `<svg id="a" width="1470" height="800"><defs><marker id="ar" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="8" markerHeight="8" orient="auto-start-reverse"><path d="M0,0L10,5L0,10z" fill="#3b4a6b"/></marker></defs>
<g stroke="#3b4a6b" stroke-width="2" fill="none" marker-end="url(#ar)" marker-start="url(#ar)">
<path d="M330,215 H560"/><path d="M330,345 H560"/><path d="M1000,250 H1120"/><path d="M780,560 V630"/><path d="M1000,400 H1120"/>
<path d="M165,470 V560"/></g>
<g font-size="13" fill="#3b4a6b"><text x="345" y="200">HTTP(S): страницы JSP,</text><text x="345" y="235">API JSON, файлы с Range</text>
<text x="345" y="330">WebSocket:</text><text x="345" y="365">/ws/lobby, /ws/notifications</text>
<text x="1010" y="240">JDBC</text><text x="1010" y="272">Connector/J</text><text x="795" y="600">чтение и запись файлов</text>
<text x="1010" y="390">SMTP</text><text x="175" y="520">IFrame API</text></g></svg>
${box(30, 120, 300, 350, 'Браузер игрока', ['Страницы JSP + CSS, без фреймворков', 'JavaScript: студия, суфлёр, лобби', 'Web Audio: эффекты, сведение', 'MediaRecorder: запись дублей и видео', 'Web Worker: WAV и MP3 (lamejs)', 'WebSocket-клиент с переподключением', 'Сверка часов с сервером'], 'client')}
${box(560, 140, 440, 420, 'Apache Tomcat 9 — VoiceLab.war (Java 17)', ['Фильтры: кодировка, вход, защитные заголовки (CSP)', 'Контроллеры (сервлеты) страниц и API', 'WebSocket: LobbyWebSocket, NotificationWebSocket', 'Игра в памяти: LobbyManager, LobbyState,', '  RoundService (фазы раунда, очередь реплик)', 'NotificationService, AccountGuard, RateLimiter', 'DAO (PreparedStatement) на BaseDAO', 'JSP + JSTL (вывод через c:out)', 'Проверочные страницы /test/* (только в сборке', '  для разработки)'], 'server')}
${box(1120, 160, 320, 170, 'MySQL 8.4 — voicelab_db', ['20 таблиц: пользователи, комнаты-лобби,', 'паки, раунды, дубли, голоса, озвучки,', 'уведомления, журнал администратора', 'пользователь приложения voicelab'], 'db')}
${box(1120, 360, 320, 110, 'Почтовый сервер (SMTP)', ['код подтверждения при регистрации', 'настройки — conf/voicelab.properties'], 'ext')}
${box(560, 630, 440, 150, 'Хранилище файлов voicelab-uploads (вне war)', ['video, poster, audio — файлы паков', 'take — дубли игроков (WebM/Opus)', 'export — готовые озвучки WAV, MP3, WebM', 'имена — случайные UUID'], 'files')}
${box(30, 560, 300, 120, 'YouTube', ['ролики паков из YouTube', '(плеер IFrame API в браузере)'], 'ext')}`;
    return page(1470, 800, `svg{position:absolute;inset:0}
.b{position:absolute;box-sizing:border-box;border:2px solid #3b4a6b;border-radius:8px;background:#fff;padding:0 0 8px;z-index:1;font-size:13.5px}
.b h4{margin:0 0 6px;padding:8px 12px;background:#3b4a6b;color:#fff;font-size:15px;border-radius:5px 5px 0 0}
.b div{padding:2px 12px}.b.ext{border-style:dashed}.b.ext h4{background:#6b7280}.b.db h4{background:#1f6f43}.b.files h4{background:#8a5a14}`, body);
}

// ======================== ER-диаграмма ========================
function er() {
    const T = [
        ['users', 20, 20, ['* id', 'username UNIQUE, email UNIQUE', 'password_hash (PBKDF2)', 'role_type', 'avatar, player_color, bio', 'latency_ms', 'blocked_until, block_reason']],
        ['notifications', 20, 300, ['* id', 'user_id →users', 'type, text, link', 'is_read, created_at']],
        ['admin_log', 20, 455, ['* id', 'admin_id →users', 'action, target_type', 'target_id, target_name', 'details, created_at']],
        ['event_calendar', 20, 640, ['* id', 'room_id →rooms', 'scheduled_at', 'reminder_interval, status']],
        ['rooms', 310, 20, ['* id', 'owner_id →users', 'pack_id →packs', 'title, privacy_type, status', 'join_code UNIQUE', 'game_mode, max_players', 'streamer_mode']],
        ['media_content', 310, 300, ['* id', 'room_id →rooms', 'source_type, media_url', 'duration']],
        ['role_assignments', 310, 455, ['* id', 'media_id →media_content', 'character_name', 'start_time, end_time', 'actor_id →users']],
        ['exports', 310, 640, ['* id', 'room_id →rooms', 'user_id →users', 'round_id →rounds', 'version_of →users', 'audio_url, file_format, kind', 'share_key UNIQUE, is_public']],
        ['packs', 600, 20, ['* id', 'author_id →users', 'title, film', 'source_type, video_url', 'background_url, poster_url', 'clip_start, clip_end', 'status, rights_confirmed', 'published_at, hidden_reason']],
        ['pack_subscriptions', 600, 330, ['* user_id →users', '* pack_id →packs']],
        ['pack_likes', 600, 440, ['* user_id →users', '* pack_id →packs']],
        ['pack_reports', 600, 550, ['* id', 'pack_id →packs', 'user_id →users', 'reason, comment', 'status, resolved_at']],
        ['export_likes', 600, 740, ['* user_id →users', '* export_id →exports']],
        ['pack_characters', 890, 20, ['* id', 'pack_id →packs', 'name, color', 'sort_order']],
        ['rounds', 890, 200, ['* id', 'room_id →rooms', 'pack_id →packs', 'game_mode, phase', 'phase_ends_at']],
        ['saved_dubs', 890, 390, ['* user_id →users', '* round_id →rounds']],
        ['votes', 890, 500, ['* id', 'round_id →rounds', 'voter_id →users', 'target_id →users', 'CHECK voter ≠ target']],
        ['pack_lines', 1180, 20, ['* id', 'pack_id →packs', 'character_id →pack_characters', 'start_time, end_time', 'text, line_order']],
        ['round_players', 1180, 230, ['* round_id →rounds', '* user_id →users', 'character_id →pack_characters', 'score']],
        ['takes', 1180, 420, ['* id', 'round_id →rounds', 'user_id →users', 'line_id →pack_lines', 'file_url, effect', 'duration_ms, offset_ms']]
    ];
    const box = ([name, x, y, cols]) => `<div class="t" id="${name}" style="left:${x}px;top:${y}px"><h4>${name}</h4>${cols.map(c => {
        const m = c.match(/^(\* )?(.*?)(?: →(\w+))?$/);
        return `<div class="c${m[1] ? ' pk' : ''}"${m[3] ? ` data-ref="${m[3]}"` : ''}>${esc(m[2])}${m[3] ? ` <span class="fk">→ ${m[3]}</span>` : ''}</div>`;
    }).join('')}</div>`;
    return page(1500, 870, `svg{position:absolute;inset:0;width:100%;height:100%}
.t{position:absolute;width:255px;border:1.5px solid #3b4a6b;border-radius:6px;background:#fff;z-index:1;font-size:12.5px}
.t h4{margin:0;padding:5px 9px;background:#3b4a6b;color:#fff;font-size:13.5px;border-radius:4px 4px 0 0}
.c{padding:2px 9px;border-top:1px solid #e5e7eb;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.pk{font-weight:600}.pk::before{content:'PK ';color:#b45309;font-size:10.5px}.fk{color:#2563eb;font-size:11.5px}
.legend{position:absolute;left:20px;bottom:12px;right:20px;color:#57606a;font-size:12.5px}`,
        `<svg id="lines"></svg>${T.map(box).join('')}<div class="legend">PK — первичный ключ; «→ таблица» — внешний ключ, линия ведёт к таблице, на которую он ссылается (связь «один ко многим»). Ссылки на users показаны только подписью — на неё ссылается большинство таблиц.</div>
<script>
const svg = document.getElementById('lines'), base = document.getElementById('shot').getBoundingClientRect();
document.querySelectorAll('[data-ref]:not([data-ref="users"])').forEach(row => {
  const a = row.getBoundingClientRect(), t = document.getElementById(row.dataset.ref).getBoundingClientRect();
  const y1 = a.top + a.height / 2 - base.top, y2 = t.top + 14 - base.top;
  let d, x2;
  if (Math.abs(t.left - a.left) < 5) {
    const x1 = a.right - base.left, cx = x1 + 26 + Math.abs(y1 - y2) / 14;
    x2 = t.right - base.left;
    d = 'M' + x1 + ',' + y1 + ' C' + cx + ',' + y1 + ' ' + cx + ',' + y2 + ' ' + x2 + ',' + y2;
  } else {
    const right = t.left > a.left;
    const x1 = (right ? a.right : a.left) - base.left;
    x2 = (right ? t.left : t.right) - base.left;
    const dx = Math.max(24, Math.abs(x2 - x1) / 2);
    d = 'M' + x1 + ',' + y1 + ' C' + (x1 + (right ? dx : -dx)) + ',' + y1 + ' ' + (x2 + (right ? -dx : dx)) + ',' + y2 + ' ' + x2 + ',' + y2;
  }
  svg.insertAdjacentHTML('beforeend', '<path d="' + d + '" fill="none" stroke="#2563eb" stroke-width="1.3" opacity=".8"/><circle cx="' + x2 + '" cy="' + y2 + '" r="3" fill="#2563eb"/>');
});
</script>`);
}

// ======================== BPMN ========================
// Узлы ставятся по дорожке (lane) и колонке (col); связи — ортогональные стрелки.
function bpmn(title, lanes, nodes, edges, cols) {
    const LANE_H = 150, LABEL_W = 46, COL_W = 158, X0 = LABEL_W + 30, W = X0 + cols * COL_W + 10, H = lanes.length * LANE_H;
    const pos = {};
    for (const n of nodes) {
        const cx = X0 + n.col * COL_W + COL_W / 2, cy = n.lane * LANE_H + LANE_H / 2 + (n.dy || 0);
        const size = n.type === 'task' ? { w: 128, h: 70 } : n.type === 'gw' ? { w: 44, h: 44 } : { w: 34, h: 34 };
        pos[n.id] = { ...n, cx, cy, ...size };
    }
    const side = (n, dir) => dir === 'r' ? [n.cx + n.w / 2, n.cy] : dir === 'l' ? [n.cx - n.w / 2, n.cy] : dir === 'b' ? [n.cx, n.cy + n.h / 2] : [n.cx, n.cy - n.h / 2];
    let svg = '';
    lanes.forEach((l, i) => {
        svg += `<rect x="0.5" y="${i * LANE_H + 0.5}" width="${W - 1}" height="${LANE_H}" fill="${i % 2 ? '#fafbfc' : '#fff'}" stroke="#3b4a6b"/>`
            + `<line x1="${LABEL_W}" y1="${i * LANE_H}" x2="${LABEL_W}" y2="${(i + 1) * LANE_H}" stroke="#3b4a6b"/>`
            + `<text transform="translate(${LABEL_W / 2 + 5},${i * LANE_H + LANE_H / 2}) rotate(-90)" text-anchor="middle" font-size="13" font-weight="600">${esc(l)}</text>`;
    });
    for (const e of edges) {
        const a = pos[e.from], b = pos[e.to];
        let d, lx, ly;
        if (e.top) {           // возврат назад — над узлами
            const [x1, y1] = side(a, 't'), [x2, y2] = side(b, 't'), yt = Math.min(y1, y2) - e.top;
            d = `M${x1},${y1} V${yt} H${x2} V${y2}`; lx = (x1 + x2) / 2; ly = yt - 5;
        } else if (e.route === 'vh') {   // из узла по вертикали к уровню цели, потом в бок цели (ax — сдвиг выхода)
            const [x0, y1] = side(a, b.cy > a.cy ? 'b' : 't'), x1 = x0 + (e.ax || 0), [x2, y2] = side(b, b.cx > x1 ? 'l' : 'r');
            d = `M${x1},${y1} V${y2} H${x2}`; lx = x1 + 6; ly = (y1 + y2) / 2;
        } else if (e.loop) {   // возврат назад — под узлами (bx — сдвиг входа)
            const [x1, y1] = side(a, 'b'), [x2b, y2] = side(b, 'b'), x2 = x2b + (e.bx || 0), yl = Math.max(y1, y2) + (e.loop === true ? 24 : e.loop);
            d = `M${x1},${y1} V${yl} H${x2} V${y2}`; lx = (x1 + x2) / 2; ly = yl - 5;
        } else if (Math.abs(a.cy - b.cy) < 2) {
            const [x1, y1] = side(a, 'r'), [x2] = side(b, 'l');
            d = `M${x1},${y1} H${x2}`; lx = (x1 + x2) / 2; ly = y1 - 6;
        } else if (Math.abs(a.cx - b.cx) < 2) {
            const down = b.cy > a.cy, [x1, y1] = side(a, down ? 'b' : 't'), [, y2] = side(b, down ? 't' : 'b');
            d = `M${x1},${y1} V${y2}`; lx = x1 + 6; ly = (y1 + y2) / 2;
        } else {
            const down = b.cy > a.cy, [x1, y1] = side(a, e.out || (b.cx > a.cx ? 'r' : 'l')), [x2, y2] = side(b, down ? 't' : 'b');
            d = `M${x1},${y1} H${x2} V${y2}`; lx = x1 + (x2 > x1 ? 8 : -8); ly = y1 - 6;
        }
        svg += `<path d="${d}" fill="none" stroke="#1f2328" stroke-width="1.6" marker-end="url(#ar)"/>`;
        if (e.label) svg += `<text x="${e.lx != null ? lx + e.lx : lx}" y="${e.ly != null ? ly + e.ly : ly}" font-size="12" fill="#57606a" text-anchor="${e.anchor || 'start'}">${esc(e.label)}</text>`;
    }
    for (const n of Object.values(pos)) {
        if (n.type === 'task') {
            svg += `<rect x="${n.cx - n.w / 2}" y="${n.cy - n.h / 2}" width="${n.w}" height="${n.h}" rx="10" fill="#fff" stroke="#3b4a6b" stroke-width="1.8"/>`
                + `<foreignObject x="${n.cx - n.w / 2 + 4}" y="${n.cy - n.h / 2 + 2}" width="${n.w - 8}" height="${n.h - 4}"><div xmlns="http://www.w3.org/1999/xhtml" class="tk">${esc(n.text)}</div></foreignObject>`;
        } else if (n.type === 'gw') {
            svg += `<path d="M${n.cx},${n.cy - 22} L${n.cx + 22},${n.cy} L${n.cx},${n.cy + 22} L${n.cx - 22},${n.cy} Z" fill="#fff8e1" stroke="#8a5a14" stroke-width="1.8"/><text x="${n.cx}" y="${n.cy + 6}" text-anchor="middle" font-size="18" fill="#8a5a14">×</text>`
                + (n.text ? `<text x="${n.cx}" y="${n.cy - 30}" text-anchor="middle" font-size="12">${esc(n.text)}</text>` : '');
        } else {
            const end = n.type === 'end';
            svg += `<circle cx="${n.cx}" cy="${n.cy}" r="17" fill="${end ? '#fde8e8' : '#e8f5e9'}" stroke="${end ? '#b42318' : '#1f6f43'}" stroke-width="${end ? 3.5 : 1.8}"/>`
                + (n.text ? `<text x="${n.cx}" y="${n.cy + 34}" text-anchor="middle" font-size="12">${esc(n.text)}</text>` : '');
        }
    }
    return page(W, H, `.tk{display:flex;align-items:center;justify-content:center;height:100%;text-align:center;font-size:12.5px;line-height:1.25}`,
        `<svg width="${W}" height="${H}"><defs><marker id="ar" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto"><path d="M0,0L10,5L0,10z" fill="#1f2328"/></marker></defs>${svg}</svg>`);
}

const parallel = bpmn('Параллельный режим', ['Ведущий', 'Игроки', 'Сервер'], [
    { id: 's', type: 'start', lane: 0, col: 0, text: 'лобби готово' },
    { id: 'start', type: 'task', lane: 0, col: 1, text: '«Начать»' },
    { id: 'create', type: 'task', lane: 2, col: 1, text: 'Создать раунд, разослать студию' },
    { id: 'rec', type: 'task', lane: 1, col: 2, text: 'Записать свои реплики (эффекты, перезапись)' },
    { id: 'g1', type: 'gw', lane: 2, col: 3, text: 'все записали?' },
    { id: 'end_rec', type: 'task', lane: 0, col: 3, text: '«Завершить запись» (при зависании)' },
    { id: 'show', type: 'task', lane: 2, col: 4, text: 'Показ версий по очереди (время от сервера)' },
    { id: 'watch', type: 'task', lane: 1, col: 4, text: 'Смотреть версии без имён одновременно' },
    { id: 'vote', type: 'task', lane: 1, col: 5, text: 'Голосовать (не за себя)' },
    { id: 'g2', type: 'gw', lane: 2, col: 6, text: 'все проголосовали?' },
    { id: 'end_vote', type: 'task', lane: 0, col: 6, text: '«Подвести итоги» (досрочно)' },
    { id: 'score', type: 'task', lane: 2, col: 7, text: 'Очки 3/2/1 и +1 за все реплики, итоги' },
    { id: 'g3', type: 'gw', lane: 0, col: 7, text: 'дальше?' },
    { id: 'e', type: 'end', lane: 0, col: 8, text: 'игра завершена' }
], [
    { from: 's', to: 'start' }, { from: 'start', to: 'create' }, { from: 'create', to: 'rec', route: 'vh', ax: 34 }, { from: 'rec', to: 'g1', route: 'vh', ax: 30 },
    { from: 'g1', to: 'show', label: 'да' }, { from: 'end_rec', to: 'g1', label: 'досрочно' },
    { from: 'g1', to: 'rec', label: 'нет — ждём', loop: 26, lx: -40, bx: -30 },
    { from: 'show', to: 'watch' }, { from: 'watch', to: 'vote' }, { from: 'vote', to: 'g2', route: 'vh' },
    { from: 'g2', to: 'score', label: 'да' }, { from: 'end_vote', to: 'g2', label: 'досрочно' }, { from: 'score', to: 'g3' },
    { from: 'g3', to: 'e', label: 'конец' }, { from: 'g3', to: 'start', label: 'следующий раунд', top: 14 }
], 9);

const roles = bpmn('Режим «По ролям»', ['Ведущий', 'Игрок хода', 'Другие игроки', 'Сервер'], [
    { id: 's', type: 'start', lane: 0, col: 0, text: 'пак выбран' },
    { id: 'cast', type: 'task', lane: 0, col: 1, text: 'Роли: взять, назначить, «Случайно»' },
    { id: 'go', type: 'task', lane: 3, col: 2, text: 'Раздать свободные роли, лишние — зрители' },
    { id: 'turn', type: 'task', lane: 3, col: 3, text: 'Передать ход по очереди диалога' },
    { id: 'rec', type: 'task', lane: 1, col: 3, text: 'Записать реплику (можно переписать)' },
    { id: 'follow', type: 'task', lane: 2, col: 4, text: 'Смотреть вместе, слышать готовые реплики' },
    { id: 'next', type: 'task', lane: 1, col: 4, text: '«Дальше»' },
    { id: 'skip', type: 'task', lane: 0, col: 4, text: '«Пропустить реплику» (если застряла)' },
    { id: 'g1', type: 'gw', lane: 3, col: 5, text: 'реплики остались?' },
    { id: 'review', type: 'task', lane: 3, col: 6, text: 'Общий просмотр одной озвучки' },
    { id: 'react', type: 'task', lane: 2, col: 6, text: 'Реакции значками, «Сохранить в мои озвучки»' },
    { id: 'e', type: 'end', lane: 2, col: 7, text: 'итоги' }
], [
    { from: 's', to: 'cast' }, { from: 'cast', to: 'go', label: '«Начать»' }, { from: 'go', to: 'turn' }, { from: 'turn', to: 'rec' },
    { from: 'turn', to: 'follow' }, { from: 'rec', to: 'next' }, { from: 'next', to: 'g1', out: 'r' }, { from: 'skip', to: 'g1', out: 'r' },
    { from: 'g1', to: 'turn', label: 'да', loop: 26 }, { from: 'g1', to: 'review', label: 'нет' }, { from: 'review', to: 'react' }, { from: 'react', to: 'e' }
], 8);

const pages = { architecture: architecture(), er: er(), bpmn_parallel: parallel, bpmn_roles: roles };
const { browser, page: P } = await start();
for (const [name, html] of Object.entries(pages)) {
    fs.writeFileSync(path.join(OUT, name + '.html'), html);
    await P.goto('http://localhost:8099/note/' + name + '.html');
    await P.waitForTimeout(300);
    await P.locator('#shot').screenshot({ path: path.join(IMG, name + '.png') });
    console.log('схема:', name);
}
await browser.close();
