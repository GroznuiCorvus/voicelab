/*
 * VoiceLab — суфлёр студии записи (день 14).
 *   var p = VLPrompter({ who, now, next, countdown }, script, mine);   p.update(t);
 * script — сценарий пака (/api/packs/{id}/script), mine — ID персонажей игрока, t — секунды от начала фрагмента.
 * Текущая реплика — крупно, следующая — бледнее. Перед своей репликой — отсчёт 3-2-1, во время своей реплики
 * текст заливается цветом игрока по ходу времени, как в караоке (CSS-переменная --progress).
 * Текст выводится через textContent.
 */
(function () {
    'use strict';

    var COUNTDOWN_SEC = 3;

    window.VLPrompter = function (el, script, mine, myColor) {
        var chars = {};
        script.characters.forEach(function (c) { chars[c.id] = c; });
        var lines = script.lines.slice().sort(function (a, b) { return a.start - b.start; });
        var isMine = function (l) { return mine.indexOf(l.character) >= 0; };
        var shown = null;

        /** Реплика сейчас: если одновременно говорят двое, своя важнее. */
        function current(t) {
            var now = lines.filter(function (l) { return t >= l.start && t < l.end; });
            return now.filter(isMine)[0] || now[0] || null;
        }

        function nextAfter(t, line) {
            return lines.filter(function (l) { return l.start > t && l !== line; })[0] || null;
        }

        function update(t) {
            var line = current(t), next = nextAfter(t, line);
            var show = line || next;
            if (show !== shown) {
                shown = show;
                var c = show ? chars[show.character] : null;
                el.who.textContent = show ? c.name + (isMine(show) ? ' — ваша реплика' : '') : 'Сцена закончилась';
                el.who.style.setProperty('--player', show && isMine(show) ? myColor : c ? c.color : '#888888');
                el.now.textContent = show ? show.text : '';
            }
            // своя реплика заливается цветом игрока по ходу времени; чужая или будущая — без заливки
            var mineNow = line && isMine(line);
            el.now.classList.toggle('is-mine', !!mineNow);
            el.now.classList.toggle('is-waiting', !line);
            el.now.style.setProperty('--player', myColor);
            el.now.style.setProperty('--progress', mineNow ? Math.min(100, (t - line.start) / (line.end - line.start) * 100).toFixed(1) + '%' : '0%');
            el.next.textContent = line && next ? 'Дальше: ' + chars[next.character].name + ' — ' + next.text
                : !line && next ? 'через ' + (next.start - t).toFixed(1).replace('.', ',') + ' с' : '';

            // Отсчёт 3-2-1 перед своей репликой
            var mineNext = lines.filter(function (l) { return isMine(l) && l.start > t; })[0];
            var left = mineNext ? mineNext.start - t : Infinity;
            var counting = left <= COUNTDOWN_SEC && !mineNow;
            el.countdown.hidden = !counting;
            if (counting) el.countdown.textContent = String(Math.ceil(left));
            return { line: line, mine: !!mineNow, countdown: counting ? Math.ceil(left) : null };
        }

        return { update: update, lines: lines, isMine: isMine };
    };
})();
