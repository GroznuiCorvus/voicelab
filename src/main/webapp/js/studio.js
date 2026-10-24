/*
 * VoiceLab — студия записи (день 14): связывает плеер (player.js), суфлёр (prompter.js) и таймлайн (timeline.js).
 * Сценарий пака загружается одним запросом /api/packs/{id}/script. На своих репликах оригинал плавно
 * приглушается до 10 % (или звучит фоновая дорожка), после реплики громкость возвращается.
 * Видео играет только сцену пака и останавливается в её конце.
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-studio]');
    if (!root) return;
    var ctx = root.getAttribute('data-ctx') || '';
    var data = JSON.parse(document.getElementById('studio-data').textContent);
    var $ = function (sel) { return root.querySelector(sel); };
    var PREROLL = 1.5;    // к реплике — с запасом 1,5 с, чтобы успеть вступить (так же будет ставиться запись в день 15)

    function fmt(sec) {
        var m = Math.floor(sec / 60), s = Math.max(0, sec - m * 60);
        return m + ':' + (s < 10 ? '0' : '') + s.toFixed(1);
    }

    fetch(ctx + '/api/packs/' + data.packId + '/script', { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
        .then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
        .then(start)
        .catch(function (err) { $('[data-prompter-who]').textContent = 'Не удалось загрузить сценарий пака (' + err.message + ')'; });

    function start(script) {
        var chars = {};
        script.characters.forEach(function (c) { chars[c.id] = c; });
        var mine = data.mine;

        var player = VLPlayer({
            video: $('[data-video]'),
            youtube: $('[data-video]') ? null : { element: 'studio-youtube', videoId: script.video },
            clipStart: script.clipStart,
            clipEnd: script.clipEnd,
            background: script.background,
            onEnd: function () { playLabel(); }
        });
        var length = player.length;
        var prompter = VLPrompter({
            who: $('[data-prompter-who]'), now: $('[data-prompter-now]'), next: $('[data-prompter-next]'), countdown: $('[data-countdown]')
        }, script, mine, data.myColor);
        var myLines = prompter.lines.filter(prompter.isMine);
        var timeline = VLTimeline($('[data-timeline]'), script, length, mine, data.recorded, function (line) {
            player.pause();
            player.seek(Math.max(0, line.start - PREROLL));
        });

        // ===== Роли, список своих реплик, игроки =====
        $('[data-my-roles]').textContent = data.role === 'SPECTATOR' ? 'вы зритель'
            : 'ваши роли: ' + mine.map(function (id) { return chars[id].name; }).join(', ');
        var list = $('[data-my-lines]');
        myLines.forEach(function (l) {
            var li = document.createElement('li');
            li.style.setProperty('--player', chars[l.character].color);
            li.innerHTML = '<span class="num"></span><span class="char-dot"></span><b></b><span class="grow"></span><span class="tag"></span>';
            li.querySelector('.num').textContent = fmt(l.start);
            li.querySelector('b').textContent = chars[l.character].name;
            li.querySelector('.grow').textContent = l.text;
            li.querySelector('.tag').textContent = timeline.isRecorded(l.id) ? 'записано' : 'не записано';
            li.addEventListener('click', function () { player.pause(); player.seek(Math.max(0, l.start - PREROLL)); });
            list.append(li);
        });
        $('[data-timeline-meta]').textContent = myLines.length
            ? myLines.filter(function (l) { return timeline.isRecorded(l.id); }).length + ' из ' + myLines.length + ' записано'
            : 'у зрителя реплик нет';

        var players = $('[data-players]');
        data.players.forEach(function (p) {
            var li = document.createElement('li');
            li.innerHTML = '<span class="avatar"><svg aria-hidden="true"><use href="' + ctx + '/img/icons.svg#av-' + p.avatar + '"/></svg></span>'
                + '<span class="grow"><b></b><small></small></span><span class="pill"></span>';
            li.querySelector('.avatar').style.setProperty('--player', p.color);
            li.querySelector('b').textContent = p.name + (p.id === data.me ? ' (вы)' : '');
            li.querySelector('small').textContent = data.mode === 'PARALLEL' ? 'вся сцена'
                : p.characters.map(function (id) { return chars[id].name; }).join(', ');
            var done = p.lines > 0 && p.recorded >= p.lines;
            var pill = li.querySelector('.pill');
            pill.textContent = done ? 'готово' : 'записывает · ' + p.recorded + '/' + p.lines;
            if (done) pill.classList.add('pill-positive');
            players.append(li);
        });
        $('[data-done-count]').textContent = data.players.filter(function (p) { return p.lines > 0 && p.recorded >= p.lines; }).length
            + ' из ' + data.players.length + ' готовы';

        var scale = $('[data-scale]'), step = length > 60 ? 10 : length > 20 ? 5 : 2;
        for (var t = 0; t <= length + 1e-9; t += step) {
            var s = document.createElement('span');
            s.style.left = (t / length * 100) + '%';
            s.textContent = fmt(t).replace(/\.0$/, '');
            scale.append(s);
        }

        // ===== Управление =====
        function playLabel() { $('[data-play] span').textContent = player.paused() ? 'Играть сцену' : 'Пауза'; }
        function toggle() { if (player.paused()) player.play(); else player.pause(); }
        function jump(dir) {
            var t = player.time() + PREROLL;
            var target = dir > 0 ? myLines.filter(function (l) { return l.start > t + 0.05; })[0]
                : myLines.filter(function (l) { return l.start < t - 0.05; }).pop();
            if (target) { player.pause(); player.seek(Math.max(0, target.start - PREROLL)); }
        }
        $('[data-play]').addEventListener('click', toggle);
        $('[data-prev]').addEventListener('click', function () { jump(-1); });
        $('[data-next]').addEventListener('click', function () { jump(1); });
        document.addEventListener('keydown', function (e) {
            if (e.code === 'Space' && !/^(INPUT|TEXTAREA|SELECT|BUTTON)$/.test(e.target.tagName)) { e.preventDefault(); toggle(); }
        });

        // ===== Каждый кадр: суфлёр, курсор, приглушение оригинала на своих репликах =====
        function tick() {
            var t = Math.max(0, Math.min(length, player.time()));
            var state = prompter.update(t);
            player.duck(state.mine);
            timeline.update(t);
            $('[data-clock]').textContent = fmt(t) + ' / ' + fmt(length);
            playLabel();
            root.setAttribute('data-volume', player.volume().toFixed(2));   // для проверки приглушения
            requestAnimationFrame(tick);
        }
        requestAnimationFrame(tick);
    }
})();
