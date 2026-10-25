/*
 * VoiceLab — режим «По ролям» в студии (день 18). Сообщения сервера приходят от round.js (событие vlround:message).
 *   Запись по очереди: сервер ведёт очередь реплик по порядку диалога ({"turn":{lineId, player, startAt, recorded}}).
 *     Записать может только игрок, чей персонаж сейчас говорит (studio.turn); «Дальше» передаёт ход ({"type":"passTurn"}).
 *     Пока ход не передан, свою реплику можно переписать. Таймера нет: застрявшую реплику ведущий пропускает
 *     ({"type":"skipLine"}) — она звучит оригиналом.
 *   Остальные смотрят вместе с записывающим: когда он начинает запись, сервер рассылает turn.startAt, и у всех видео
 *     идёт с того же места с уже записанными репликами партнёров (VLPlayback). Новый дубль партнёра сразу проигрывается.
 *   Общий просмотр — одна озвучка у всех одновременно (round.js), реакции значками ({"type":"react","kind":"laugh"}).
 *   Итоги — кто кого озвучивал, реакции и «Сохранить в мои озвучки» (POST /api/dubs).
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-studio]');
    if (!root) return;
    var $ = function (sel) { return root.querySelector(sel); };
    var PREROLL = 1.5;    // как в studio.js: запись начинается за 1,5 с до реплики
    var LEAD = 0.3;
    var REACTIONS = [
        { id: 'laugh', name: 'Смешно' }, { id: 'fire', name: 'Огонь' }, { id: 'clap', name: 'Браво' },
        { id: 'heart', name: 'Нравится' }, { id: 'wow', name: 'Ого' }
    ];

    function whenStudio(fn) {
        if (window.VLStudio) fn(window.VLStudio);
        else document.addEventListener('vlstudio:ready', function () { fn(window.VLStudio); }, { once: true });
    }

    whenStudio(function (studio) {
        if (studio.data.mode !== 'CHARACTER') return;
        var ctx = root.getAttribute('data-ctx') || '';
        var icons = ctx + '/img/icons.svg';
        var me = studio.data.me;
        var send = function () { return false; }, offset = 0;
        var people = {}, lastTurn = null, heard = {}, results = null, saved = false;
        studio.data.players.forEach(function (p) { people[p.id] = p; });
        var segment = null;     // то, что сейчас играет у зрителя записи: { playing, timer }

        // До первого сообщения сервера записывать нельзя — неизвестно, чей ход
        studio.turn = { lineId: null, mine: false };
        studio.refresh();
        $('[data-turn]').hidden = false;
        $('[data-turn-who]').textContent = 'Подключаемся к очереди…';

        studio.onNext = function () { send({ type: 'passTurn' }); };
        studio.onRecordStart = function () { stopSegment(); send({ type: 'turnStart' }); };
        $('[data-skip-line]').addEventListener('click', function () {
            if (confirm('Пропустить реплику? Она прозвучит оригинальным голосом.')) send({ type: 'skipLine' });
        });

        document.addEventListener('vlround:message', function (e) {
            var msg = e.detail.msg;
            send = e.detail.send;
            offset = e.detail.offset;
            if (msg.type === 'reaction') { burst(msg); return; }
            if (msg.phase === 'RECORDING' && msg.turn) applyTurn(msg);
            else leaveRecording();
            if (msg.phase === 'REVIEW') $('[data-next-version]').textContent = 'Пропустить просмотр';
            if (msg.phase === 'RESULTS' && msg.results) renderResults(msg);
        });

        // ======================== Запись по очереди ========================

        function applyTurn(msg) {
            var t = msg.turn, line = studio.lineById(t.lineId), owner = people[t.player] || { name: '?' };
            var mine = t.player === me, changed = !lastTurn || lastTurn.lineId !== t.lineId;
            studio.turn = { lineId: t.lineId, mine: mine };
            studio.refresh();
            var ch = studio.chars[line.character];
            $('[data-turn-dot]').style.setProperty('--player', ch.color);
            $('[data-turn-who]').textContent = ch.name + ' — ' + (mine ? 'ваша реплика' : owner.name);
            $('[data-turn-count]').textContent = ' · реплика ' + (t.index + 1) + ' из ' + t.total;
            $('[data-turn-status]').textContent = mine
                ? (t.recorded ? 'Дубль записан. Переписать можно, пока не нажали «Дальше» — тогда ход перейдёт к партнёру.'
                    : 'Ваша очередь: «' + line.text + '» — нажмите «Записать реплику» (R).')
                : t.startAt ? owner.name + ' записывает — смотрите вместе.'
                : t.recorded ? owner.name + ' слушает свой дубль и передаст ход.'
                : 'Ждём, когда ' + owner.name + ' запишет реплику.';
            root.classList.toggle('is-my-turn', mine);
            $('[data-skip-line]').hidden = msg.host !== me;
            renderQueue(msg);

            if (mine && changed) studio.focusLine(line);          // ход перешёл ко мне — встать на реплику
            if (!mine) {
                // партнёр начал запись — смотреть вместе; закончил — сразу услышать его новый дубль
                if (t.startAt && (!lastTurn || lastTurn.startAt !== t.startAt)) follow(msg, line);
                var fresh = msg.dub.takes.filter(function (x) { return x.lineId === t.lineId; })[0];
                if (!t.startAt && fresh && heard[t.lineId] !== fresh.url) {
                    heard[t.lineId] = fresh.url;
                    var from = Math.max(0, line.start - 0.5);
                    play({ latencyMs: 0, takes: [fresh] }, from, Math.min(studio.player.length, line.end + 0.5), Date.now() + 300);
                }
            }
            lastTurn = t;
        }

        /** Запись партнёра: видео с того же места, что у него, с уже записанными репликами (кроме текущей). */
        function follow(msg, line) {
            var takes = msg.dub.takes.filter(function (x) { return x.lineId !== line.id; });
            var startLocal = msg.turn.startAt - offset;           // когда у записывающего видео было на line.start − 1,5 с
            var from = Math.max(0, line.start - PREROLL);
            play({ latencyMs: 0, takes: takes }, from, Math.min(studio.player.length, line.end + LEAD), startLocal, line);
        }

        /**
         * Отрывок сцены с дублями поверх приглушённого оригинала. startLocal — момент (по часам браузера),
         * когда видео стоит на from; current — реплика, которую сейчас записывают (оригинал на ней тоже приглушён).
         */
        function play(version, from, to, startLocal, current) {
            if (studio.busy()) return;
            stopSegment();
            var playing = VLPlayback.play(studio, version, startLocal - from * 1000);
            studio.countdown = false;
            studio.duck = function (t) {
                return playing.activeAt(t) || (!!current && t >= current.start && t < current.end);
            };
            var timer = setTimeout(stopSegment, Math.max(0, startLocal - Date.now()) + (to - from) * 1000 + 200);
            segment = { playing: playing, timer: timer };
        }

        function stopSegment() {
            if (!segment) return;
            clearTimeout(segment.timer);
            segment.playing.stop(studio.busy());       // идёт своя запись — видео не трогать
            segment = null;
            studio.duck = null;
        }

        function leaveRecording() {
            stopSegment();
            if (studio.turn) { studio.turn = null; studio.onNext = null; studio.onRecordStart = null; }
            root.classList.remove('is-my-turn');
            $('[data-turn]').hidden = true;
        }

        function renderQueue(msg) {
            var list = $('[data-turn-queue]'), done = 0;
            list.replaceChildren();
            msg.queue.forEach(function (q, i) {
                var line = studio.lineById(q.lineId), ch = studio.chars[line.character], who = people[q.player];
                var li = document.createElement('li');
                li.className = 'is-' + q.status + (q.player === me ? ' is-mine' : '');
                li.style.setProperty('--player', ch.color);
                li.innerHTML = '<span class="num"></span><span class="char-dot" aria-hidden="true"></span><b></b><span class="grow"></span><span class="pill"></span>';
                li.querySelector('.num').textContent = String(i + 1);
                li.querySelector('b').textContent = ch.name + ' · ' + (q.player === me ? 'вы' : who ? who.name : '?');
                li.querySelector('.grow').textContent = line.text;
                var pill = li.querySelector('.pill');
                pill.textContent = { done: 'записано', skipped: 'оригинал', current: 'сейчас', waiting: 'впереди' }[q.status];
                if (q.status === 'done') { pill.classList.add('pill-positive'); done++; }
                if (q.status === 'current') pill.classList.add('pill-warning');
                if (q.status === 'current') li.setAttribute('aria-current', 'step');
                list.append(li);
            });
            var original = studio.script.lines.length - msg.queue.length;
            $('[data-queue-meta]').textContent = done + ' из ' + msg.queue.length + ' записано'
                + (original ? ' · ' + original + ' без игрока — оригинал' : '');
        }

        // ======================== Реакции ========================

        var bar = $('[data-reactions]');
        REACTIONS.forEach(function (r) {
            var b = document.createElement('button');
            b.type = 'button';
            b.className = 'btn reaction-btn';
            b.setAttribute('data-kind', r.id);
            b.innerHTML = '<svg class="icon" aria-hidden="true"><use href="' + icons + '#r-' + r.id + '"/></svg><span></span>';
            b.querySelector('span').textContent = r.name;
            b.addEventListener('click', function () { send({ type: 'react', kind: r.id }); });
            bar.append(b);
        });

        /** Реакция всплывает над видео у всех: значок и ник. */
        function burst(msg) {
            var layer = $('[data-reaction-layer]');
            var pop = document.createElement('span');
            pop.className = 'reaction-pop';
            pop.style.left = (8 + Math.random() * 76) + '%';
            pop.style.setProperty('--player', msg.color || '#5b9dff');
            pop.innerHTML = '<svg class="icon" aria-hidden="true"><use href="' + icons + '#r-' + msg.kind + '"/></svg><small></small>';
            pop.querySelector('small').textContent = msg.name;
            layer.append(pop);
            setTimeout(function () { pop.remove(); }, 2400);
            if (results) { results.reactions[msg.kind] = msg.count; renderReactionSum(); }
            root.setAttribute('data-reactions-seen', String((+root.getAttribute('data-reactions-seen') || 0) + 1));
        }

        // ======================== Итоги «По ролям» ========================

        function renderResults(msg) {
            results = msg.results;
            saved = !!msg.saved;
            var list = $('[data-cast]');
            list.replaceChildren();
            results.cast.forEach(function (c) {
                var li = document.createElement('li');
                li.style.setProperty('--player', c.color);
                li.innerHTML = '<span class="char-dot" aria-hidden="true"></span><span class="grow"><b></b><small></small></span><span class="num points"></span>';
                li.querySelector('b').textContent = c.character;
                li.querySelector('small').textContent = c.player ? 'озвучивал(а) ' + c.player.name + ' · ' + c.voiced + ' из ' + c.lines + ' реплик'
                    : 'без игрока — оригинальный голос';
                li.querySelector('.points').textContent = c.player ? c.voiced + '/' + c.lines : 'ориг.';
                list.append(li);
            });
            $('[data-cast-meta]').textContent = results.cast.filter(function (c) { return c.player; }).length + ' из ' + results.cast.length + ' персонажей озвучены';
            renderReactionSum();
            var btn = $('[data-save-dub]');
            btn.hidden = studio.data.role !== 'PLAYER';
            renderSave();
        }

        function renderReactionSum() {
            var box = $('[data-reaction-sum]');
            box.replaceChildren();
            var total = 0;
            REACTIONS.forEach(function (r) {
                var n = results.reactions[r.id] || 0;
                total += n;
                if (!n) return;
                var s = document.createElement('span');
                s.className = 'pill';
                s.innerHTML = '<svg class="icon" aria-hidden="true"><use href="' + icons + '#r-' + r.id + '"/></svg><span class="num"></span>';
                s.querySelector('.num').textContent = String(n);
                s.title = r.name;
                box.append(s);
            });
            if (!total) box.textContent = 'Реакций не было';
        }

        function renderSave() {
            var btn = $('[data-save-dub]');
            btn.setAttribute('aria-pressed', String(saved));
            btn.textContent = saved ? 'Сохранено в «Мои озвучки»' : 'Сохранить в мои озвучки';
            btn.classList.toggle('btn-primary', !saved);
        }

        $('[data-save-dub]').addEventListener('click', function () {
            var status = $('[data-save-status]');
            fetch(ctx + '/api/dubs', { method: 'POST', credentials: 'same-origin',
                headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
                body: 'roundId=' + studio.data.roundId + '&saved=' + !saved })
                .then(function (r) { return r.json().then(function (j) { return { ok: r.ok, body: j }; }); })
                .then(function (res) {
                    if (!res.ok) throw new Error(res.body.error);
                    saved = res.body.saved;
                    renderSave();
                    status.textContent = saved ? 'Озвучка во вкладке «Мои озвучки» на главной' : 'Убрано из «Моих озвучек»';
                })
                .catch(function (err) { status.textContent = 'Не сохранено: ' + err.message; });
        });

        $('[data-rewatch]').addEventListener('click', function () {
            if (results) play(results.dub, 0, studio.player.length, Date.now() + 500);
        });
    });
})();
