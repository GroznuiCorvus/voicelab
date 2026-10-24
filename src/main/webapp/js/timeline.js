/*
 * VoiceLab — таймлайн реплик в студии записи (день 14).
 *   var tl = VLTimeline(container, script, length, mine, recorded, onPick);   tl.update(t);   tl.markRecorded(lineId);
 * Свои реплики — крупные блоки цвета персонажа с отметкой «записано / не записано», чужие — тонкие полосы снизу.
 * Щелчок по реплике вызывает onPick(line) — студия переводит видео к ней.
 */
(function () {
    'use strict';

    window.VLTimeline = function (el, script, length, mine, recorded, onPick) {
        var chars = {};
        script.characters.forEach(function (c) { chars[c.id] = c; });
        var done = {};
        recorded.forEach(function (id) { done[id] = true; });
        var head = document.createElement('span');
        head.className = 'wave-head';

        function render() {
            el.replaceChildren();
            script.lines.forEach(function (line, i) {
                var own = mine.indexOf(line.character) >= 0;
                var b = document.createElement('button');
                b.type = 'button';
                b.className = 'tl-line' + (own ? ' is-mine' : '') + (done[line.id] ? ' is-recorded' : '');
                b.style.left = (line.start / length * 100) + '%';
                b.style.width = Math.max(0.6, (line.end - line.start) / length * 100) + '%';
                b.style.setProperty('--player', chars[line.character].color);
                b.title = (i + 1) + '. ' + chars[line.character].name + ': ' + line.text;
                b.setAttribute('aria-label', 'Реплика ' + (i + 1) + ', ' + chars[line.character].name + (own ? (done[line.id] ? ', записана' : ', не записана') : ''));
                if (own) b.textContent = done[line.id] ? '✓' : '';
                b.addEventListener('click', function () { onPick(line); });
                el.append(b);
            });
            el.append(head);
        }

        render();
        return {
            update: function (t) { head.style.left = Math.max(0, Math.min(100, t / length * 100)) + '%'; },
            markRecorded: function (id) { done[id] = true; render(); },
            isRecorded: function (id) { return !!done[id]; }
        };
    };
})();
