// VoiceLab — ER-диаграмма таблиц дня 10 (паки и игра) для отчёта ПР № 17.
// Делает HTML-страницу: таблицы — карточки со столбцами, связи по внешним ключам — линии (рисуются скриптом по положению карточек).
//   node tools/report/er_day10.mjs <out.html>
import fs from 'node:fs';

// [имя, x, y, столбцы]; «*» — первичный ключ, «→таблица» — внешний ключ, «(день 10)» — новые столбцы rooms
const T = [
    ['users', 30, 330, ['* id', 'username', 'email', 'role_type', 'avatar, player_color', 'bio']],
    ['rooms', 30, 40, ['* id', 'owner_id →users', 'pack_id →packs', 'join_code UNIQUE', 'game_mode', 'round_seconds', 'max_players', 'streamer_mode']],
    ['packs', 400, 40, ['* id', 'author_id →users', 'title, film', 'source_type, video_url', 'background_url', 'clip_start, clip_end', 'poster_url, credit', 'status']],
    ['pack_characters', 770, 40, ['* id', 'pack_id →packs', 'name, color', 'sort_order']],
    ['pack_lines', 1140, 40, ['* id', 'pack_id →packs', 'character_id →pack_characters', 'start_time, end_time', 'text, line_order']],
    ['rounds', 770, 330, ['* id', 'room_id →rooms', 'pack_id →packs', 'game_mode, phase', 'phase_ends_at']],
    ['round_players', 1140, 330, ['* round_id →rounds', '* user_id →users', 'character_id →pack_characters', 'score']],
    ['takes', 1140, 560, ['* id', 'round_id →rounds', 'user_id →users', 'line_id →pack_lines', 'file_url, effect', 'duration_ms']],
    ['votes', 770, 560, ['* id', 'round_id →rounds', 'voter_id →users', 'target_id →users', 'CHECK voter ≠ target']],
    ['pack_subscriptions', 400, 400, ['* user_id →users', '* pack_id →packs']],
    ['pack_likes', 400, 530, ['* user_id →users', '* pack_id →packs']],
    ['pack_reports', 400, 660, ['* id', 'pack_id →packs', 'user_id →users', 'reason, comment, status']]
];

const box = ([name, x, y, cols]) => `<div class="t${name === 'users' || name === 'rooms' ? ' old' : ''}" id="${name}" style="left:${x}px;top:${y}px">
  <h4>${name}</h4>${cols.map(c => {
        const m = c.match(/^(\* )?(.*?)(?: →(\w+))?$/);
        return `<div class="c${m[1] ? ' pk' : ''}"${m[3] ? ` data-ref="${m[3]}"` : ''}>${m[2]}${m[3] ? ` <span class="fk">→ ${m[3]}</span>` : ''}</div>`;
    }).join('')}</div>`;

fs.writeFileSync(process.argv[2], `<!DOCTYPE html><html><head><meta charset="UTF-8"><style>
body{margin:0;background:#fff;font:13px 'Segoe UI',Arial,sans-serif;color:#1f2328}
#shot{position:relative;width:1510px;height:860px;background:#fff}
svg{position:absolute;inset:0;width:100%;height:100%}
.t{position:absolute;width:290px;border:1.5px solid #3b4a6b;border-radius:6px;background:#fff;z-index:1}
.t.old{border-style:dashed}
.t h4{margin:0;padding:6px 10px;background:#3b4a6b;color:#fff;font-size:14px;border-radius:4px 4px 0 0}
.t.old h4{background:#6b7280}
.c{padding:3px 10px;border-top:1px solid #e5e7eb;white-space:nowrap}
.pk{font-weight:600}.pk::before{content:'PK ';color:#b45309;font-size:11px}
.fk{color:#2563eb;font-size:12px}
.legend{position:absolute;left:30px;top:812px;right:30px;color:#57606a;font-size:12.5px}
</style></head><body><div id="shot"><svg id="lines"></svg>${T.map(box).join('')}
<div class="legend">Сплошная рамка — новые таблицы дня 10; пунктир — таблицы дней 1–8 (в rooms показаны новые столбцы лобби). PK — первичный ключ, «→» — внешний ключ; линия ведёт к таблице, на которую он ссылается (связь «один ко многим»). Ссылки на users показаны только подписью.</div></div>
<script>
const svg = document.getElementById('lines'), base = document.getElementById('shot').getBoundingClientRect();
// Связи с users не рисуются (на users ссылаются почти все таблицы) — они видны по подписи «→ users»
document.querySelectorAll('[data-ref]:not([data-ref="users"])').forEach(row => {
  const a = row.getBoundingClientRect(), t = document.getElementById(row.dataset.ref).getBoundingClientRect();
  const y1 = a.top + a.height / 2 - base.top, y2 = t.top + 16 - base.top;
  let d, x2;
  if (Math.abs(t.left - a.left) < 5) {
    // таблицы в одной колонке — петля справа
    const x1 = a.right - base.left, cx = x1 + 34 + (y1 - y2) / 12;
    x2 = t.right - base.left;
    d = 'M' + x1 + ',' + y1 + ' C' + cx + ',' + y1 + ' ' + cx + ',' + y2 + ' ' + x2 + ',' + y2;
  } else {
    const right = t.left > a.left;
    const x1 = (right ? a.right : a.left) - base.left;
    x2 = (right ? t.left : t.right) - base.left;
    const dx = Math.max(30, Math.abs(x2 - x1) / 2);
    d = 'M' + x1 + ',' + y1 + ' C' + (x1 + (right ? dx : -dx)) + ',' + y1 + ' ' + (x2 + (right ? -dx : dx)) + ',' + y2 + ' ' + x2 + ',' + y2;
  }
  svg.insertAdjacentHTML('beforeend', '<path d="' + d + '" fill="none" stroke="#2563eb" stroke-width="1.5"/>'
    + '<circle cx="' + x2 + '" cy="' + y2 + '" r="3.5" fill="#2563eb"/>');
});
</script></body></html>`);
console.log('ER-диаграмма:', process.argv[2]);
