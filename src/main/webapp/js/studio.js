/*
 * VoiceLab — студия записи: плеер (player.js), суфлёр (prompter.js), таймлайн (timeline.js) — день 14;
 * запись реплик (recorder.js, noise-gate.js, latency.js) — день 15; голосовые эффекты (effects.js) — день 16:
 * эффект выбирается для каждой реплики, применяется при прослушивании и меняется без перезаписи.
 * Сценарий пака загружается одним запросом /api/packs/{id}/script. На своих репликах оригинал плавно приглушается.
 * Запись реплики: видео ставится за 1,5 с до неё, идёт отсчёт, запись — от 0,3 с до начала реплики до 0,3 с после конца;
 * дубль отправляется на /api/takes, сразу проигрывается поверх видео, его можно перезаписать.
 * Таймера нет: раз в 3 с студия спрашивает /api/rounds/{id}, и когда все записали свои реплики, запись закрывается.
 * «По ролям» (день 18): очередью управляет turns.js через api.turn — записать можно только реплику текущего хода,
 * «Дальше» передаёт ход (api.onNext), начало записи сообщается остальным (api.onRecordStart).
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-studio]');
    if (!root) return;
    var ctx = root.getAttribute('data-ctx') || '';
    var data = JSON.parse(document.getElementById('studio-data').textContent);
    var $ = function (sel) { return root.querySelector(sel); };
    var PREROLL = 1.5;    // видео ставится за 1,5 с до реплики, чтобы успеть вступить
    var LEAD = 0.3;       // запись начинается за 0,3 с до реплики и идёт 0,3 с после конца
    var START_TIMEOUT_MS = 8000;   // столько ждём, пока видео начнёт играть, иначе запись отменяется с ошибкой
    var POLL_MS = 3000;

    function fmt(sec) {
        var m = Math.floor(sec / 60), s = Math.max(0, sec - m * 60);
        return m + ':' + (s < 10 ? '0' : '') + s.toFixed(1);
    }

    VLApi.get(ctx + '/api/packs/' + data.packId + '/script')
        .then(start)
        .catch(function (err) { $('[data-prompter-who]').textContent = 'Не удалось загрузить сценарий пака (' + err.message + ')'; });

    function start(script) {
        var chars = {};
        script.characters.forEach(function (c) { chars[c.id] = c; });
        var mine = data.mine;
        var phase = data.phase;
        var task = null;        // запись или прослушивание, которое сейчас идёт
        var selected = null;    // реплика, которую запишет кнопка «Записать»
        var lastTake = {};      // ID реплики → { id, url, offsetMs, effect } — свой дубль (с сервера и записанные сейчас)
        var pendingEffect = {}; // ID реплики → эффект, выбранный до записи
        (data.takes || []).forEach(function (t) { lastTake[t.lineId] = t; });
        var fxCtx = null, buffers = {};

        var player = VLPlayer({
            video: $('[data-video]'),
            youtube: $('[data-video]') ? null : { element: 'studio-youtube', videoId: script.video, source: script.source },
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
            if (task) return;
            player.pause();
            player.seek(Math.max(0, line.start - PREROLL));
            if (prompter.isMine(line)) select(line);
        });

        // ===== Роли, список своих реплик =====
        $('[data-my-roles]').textContent = data.role === 'SPECTATOR' ? 'вы зритель'
            : (mine.length === 1 ? 'ваша роль: ' : 'ваши роли: ') + mine.map(function (id) { return chars[id].name; }).join(', ');
        var list = $('[data-my-lines]');
        function renderLines() {
            list.replaceChildren();
            myLines.forEach(function (l, i) {
                var li = document.createElement('li');
                li.style.setProperty('--player', chars[l.character].color);
                li.className = l === selected ? 'is-selected' : '';
                li.innerHTML = '<span class="num"></span><span class="char-dot"></span><b></b><span class="grow"></span><span class="tag"></span>';
                li.querySelector('.num').textContent = fmt(l.start);
                li.querySelector('b').textContent = chars[l.character].name;
                li.querySelector('.grow').textContent = l.text;
                li.querySelector('.tag').textContent = timeline.isRecorded(l.id) ? 'записано' : 'не записано';
                li.addEventListener('click', function () {
                    if (task) return;
                    select(l);
                    player.pause();
                    player.seek(Math.max(0, l.start - PREROLL));
                });
                list.append(li);
            });
            var done = myLines.filter(function (l) { return timeline.isRecorded(l.id); }).length;
            $('[data-timeline-meta]').textContent = myLines.length ? done + ' из ' + myLines.length + ' записано' : 'у зрителя реплик нет';
        }

        function effectOf(line) {
            return line ? (lastTake[line.id] ? lastTake[line.id].effect : pendingEffect[line.id] || 'NONE') : 'NONE';
        }

        function select(line) {
            selected = line;
            renderLines();
            $('[data-effect]').value = effectOf(line);
            $('[data-effect]').disabled = !line || phase !== 'RECORDING';
            var i = myLines.indexOf(line);
            $('[data-record-status]').textContent = line ? 'Реплика ' + (i + 1) + ' из ' + myLines.length + ': «' + line.text + '»' : '';
            $('[data-record-status]').classList.remove('is-error');
        }

        /** Следующая незаписанная своя реплика после текущей (или первая незаписанная). */
        function nextUnrecorded(after) {
            var from = after ? myLines.indexOf(after) + 1 : 0;
            var rest = myLines.slice(from).concat(myLines.slice(0, from));
            return rest.filter(function (l) { return !timeline.isRecorded(l.id); })[0] || null;
        }

        // ===== Игроки: отметки «записывает / готово» обновляются опросом сервера =====
        var playersEl = $('[data-players]');
        function renderPlayers(progress) {
            playersEl.replaceChildren();
            data.players.forEach(function (p) {
                var prog = (progress || []).filter(function (x) { return x.id === p.id; })[0] || p;
                var li = document.createElement('li');
                li.innerHTML = '<span class="avatar"><svg aria-hidden="true"><use href="' + VLApi.icons + '#av-' + p.avatar + '"/></svg></span>'
                    + '<span class="grow"><b></b><small></small></span><span class="pill"></span>';
                li.querySelector('.avatar').style.setProperty('--player', p.color);
                li.querySelector('b').textContent = p.name + (p.id === data.me ? ' (вы)' : '');
                li.querySelector('small').textContent = data.mode === 'PARALLEL' ? 'вся сцена'
                    : p.characters.map(function (id) { return chars[id].name; }).join(', ');
                var done = prog.lines > 0 && prog.recorded >= prog.lines;
                var pill = li.querySelector('.pill');
                pill.textContent = done ? 'готово' : 'записывает · ' + prog.recorded + '/' + prog.lines;
                if (done) pill.classList.add('pill-positive');
                playersEl.append(li);
            });
            var all = (progress || data.players);
            $('[data-done-count]').textContent = all.filter(function (p) { return p.lines > 0 && p.recorded >= p.lines; }).length
                + ' из ' + all.length + ' готовы';
        }

        function poll() {
            VLApi.get(ctx + '/api/rounds/' + data.roundId)
                .then(function (p) {
                    renderPlayers(p.players);
                    setPhase(p.phase);
                })
                .catch(function () { /* нет связи — спросим в следующий раз */ });
        }

        function setPhase(p) {
            phase = p;
            var closed = phase !== 'RECORDING';
            var notMyTurn = !!api.turn && !api.turn.mine;     // «По ролям»: ход у другого игрока
            var rec = $('[data-record]');
            rec.disabled = closed || data.role !== 'PLAYER' || !!task || notMyTurn;
            $('[data-rerecord]').disabled = closed || notMyTurn;
            $('[data-effect]').disabled = closed || !selected;
        }

        // ===== Эффект реплики: до записи — запоминается, после — сохраняется на сервере без перезаписи =====
        var effectSel = $('[data-effect]');
        VLEffects.list.forEach(function (e) { effectSel.add(new Option(e.name, e.id)); });
        var effectName = function (id) { return VLEffects.list.filter(function (e) { return e.id === id; })[0].name; };
        effectSel.addEventListener('change', function () {
            var line = selected, effect = effectSel.value, status = $('[data-effect-status]');
            if (!line) return;
            if (monitor) startMonitor();
            var take = lastTake[line.id];
            if (!take) {
                pendingEffect[line.id] = effect;
                status.textContent = 'Эффект «' + effectName(effect) + '» будет у дубля этой реплики';
                return;
            }
            VLApi.post(ctx + '/api/takes/effect', { takeId: take.id, effect: effect })
                .then(function () {
                    take.effect = effect;
                    status.textContent = 'Эффект «' + effectName(effect) + '» сохранён — дубль не перезаписан';
                    status.classList.remove('is-error');
                })
                .catch(function (err) { status.textContent = 'Эффект не сохранён: ' + err.message; status.classList.add('is-error'); effectSel.value = take.effect; });
        });

        /** Дубль как AudioBuffer (загружается один раз). */
        function bufferOf(url) {
            if (!fxCtx) fxCtx = new (window.AudioContext || window.webkitAudioContext)();
            if (!buffers[url]) {
                buffers[url] = Promise.all([VLEffects.ready(fxCtx), fetch(url, { credentials: 'same-origin' })
                    .then(function (r) { return r.arrayBuffer(); })
                    .then(function (b) { return fxCtx.decodeAudioData(b); })]).then(function (x) { return x[1]; });
            }
            return buffers[url];
        }

        // ===== Самопрослушивание с эффектом (в наушниках) =====
        var monitor = null;
        function startMonitor() {
            stopMonitor();
            var rctx = recorder.context();
            if (!rctx) return;
            VLEffects.ready(rctx).then(function () {
                var tap = rctx.createGain();
                recorder.output().connect(tap);
                var fx = VLEffects.chain(rctx, effectSel.value, tap, rctx.destination);
                monitor = { tap: tap, fx: fx };
            });
        }
        function stopMonitor() {
            if (!monitor) return;
            try { recorder.output().disconnect(monitor.tap); } catch (e) { /* уже отключено */ }
            monitor.fx.stop();
            monitor = null;
        }
        $('[data-monitor]').addEventListener('change', function (e) {
            if (!e.target.checked) { stopMonitor(); monitor = null; return; }
            (recorder.isOpen() ? Promise.resolve() : openMic()).then(startMonitor);
        });

        // ===== Микрофон =====
        var level = $('[data-mic-level]'), micHint = $('[data-mic-hint]');
        var recorder = VLRecorder({
            onLevel: function (db, peak) {
                var pct = Math.max(0, Math.min(100, (db + 60) / 60 * 100));
                level.style.width = pct + '%';
                level.classList.toggle('is-loud', peak >= 0.99);
            }
        });

        function openMic(deviceId) {
            micHint.textContent = 'Запрашиваем доступ к микрофону…';
            return recorder.open(deviceId).then(function () {
                recorder.setGate($('[data-gate]').checked);
                micHint.textContent = 'Микрофон включён';
                return recorder.devices().then(function (devices) {
                    var sel = $('[data-mic-device]'), current = sel.value;
                    sel.replaceChildren();
                    devices.forEach(function (d, i) { sel.add(new Option(d.label || 'Микрофон ' + (i + 1), d.deviceId)); });
                    if (current) sel.value = current;
                });
            }).catch(function (err) {
                micHint.textContent = 'Нет доступа к микрофону: разрешите его в браузере (' + err.name + ')';
                throw err;
            });
        }
        $('[data-mic-device]').addEventListener('change', function (e) { openMic(e.target.value); });
        $('[data-gate]').addEventListener('change', function (e) { recorder.setGate(e.target.checked); });

        function showLatency(ms) { $('[data-latency-value]').textContent = ms == null ? 'задержка не измерена' : 'задержка ' + ms + ' мс'; }
        showLatency(data.latencyMs);
        $('[data-calibrate]').addEventListener('click', function () {
            var status = $('[data-calibrate-status]');
            (recorder.isOpen() ? Promise.resolve() : openMic()).then(function () {
                status.textContent = 'Слушайте сигналы и хлопните в ладоши на пятый — в ритм…';
                return VLLatency.calibrate(recorder.context(), recorder.stream(), {
                    onBeat: function (n) { status.textContent = n <= 4 ? 'Сигнал ' + n + ' из 4…' : 'Хлопок!'; }
                });
            }).then(function (ms) {
                status.textContent = 'Задержка микрофона: ' + ms + ' мс — сохранена в профиле';
                showLatency(ms);
                return VLApi.post(ctx + '/api/latency', { ms: ms });
            }).catch(function (err) { status.textContent = err.message; });
        });

        // ===== Запись реплики =====
        /**
         * Ждёт, пока видео дойдёт до времени t; пауза (конец сцены) тоже завершает ожидание — но только после старта.
         * Если видео так и не запустилось за START_TIMEOUT_MS (браузер отказал в play(), видео не загрузилось),
         * ожидание завершается ошибкой — иначе запись зависала бы, а кнопка «Записать» оставалась недоступной.
         */
        function waitTime(t) {
            var started = false;
            var since = Date.now();
            return new Promise(function (resolve, reject) {
                (function check() {
                    if (!player.paused()) started = true;
                    if (player.time() >= t || (started && player.paused())) resolve();
                    else if (!started && Date.now() - since > START_TIMEOUT_MS) reject(new Error('видео не запустилось — нажмите «Записать» ещё раз'));
                    else requestAnimationFrame(check);
                })();
            });
        }

        function record(line) {
            // запись не начинается — говорим почему, а не молчим (раньше кнопка просто ничего не делала)
            var why = function (text) {
                $('[data-record-status]').textContent = text;
                $('[data-record-status]').classList.add('is-error');
            };
            if (api.turn) {                             // «По ролям»: только реплика текущего хода
                if (!api.turn.mine) { why('Сейчас говорит персонаж другого игрока — дождитесь своей реплики'); return; }
                line = lineById(api.turn.lineId);
            }
            if (phase !== 'RECORDING') { why('Запись в этом раунде уже закончилась'); return; }
            if (task) { why(task.kind === 'listen' ? 'Дождитесь конца прослушивания дубля' : 'Запись уже идёт'); return; }
            if (!line) { why('Выберите свою реплику в списке или на таймлайне'); return; }
            task = { kind: 'record', line: line };
            setPhase(phase);
            $('[data-review]').hidden = true;
            var status = $('[data-record-status]');
            status.classList.remove('is-error');
            (recorder.isOpen() ? Promise.resolve() : openMic()).then(function () {
                status.textContent = 'Приготовьтесь: «' + line.text + '»';
                player.seek(Math.max(0, line.start - PREROLL));
                player.play();
                if (api.onRecordStart) api.onRecordStart(line);   // остальные смотрят вместе с записывающим
                return waitTime(line.start - LEAD);
            }).then(function () {
                var startT = player.time();
                recorder.start();
                root.classList.add('is-recording');
                status.textContent = 'Идёт запись…';
                return waitTime(Math.min(length, line.end + LEAD)).then(function () {
                    return recorder.stop().then(function (take) { take.startT = startT; return take; });
                });
            }).then(function (take) {
                player.pause();
                root.classList.remove('is-recording');
                var offsetMs = Math.max(0, Math.round((line.start - take.startT) * 1000));
                status.textContent = 'Отправка дубля…';
                var form = new FormData();
                form.append('roundId', data.roundId);
                form.append('lineId', line.id);
                form.append('durationMs', take.durationMs);
                form.append('offsetMs', offsetMs);
                form.append('effect', effectOf(line));
                form.append('file', take.blob, 'take.webm');
                return VLApi.post(ctx + '/api/takes', form)
                    .then(function (body) {
                        lastTake[line.id] = { id: body.takeId, url: body.url, offsetMs: offsetMs, effect: body.effect };
                        delete pendingEffect[line.id];
                        $('[data-effect-status]').textContent = 'Дубль с эффектом «' + effectName(body.effect) + '» — эффект можно сменить без перезаписи';
                        timeline.markRecorded(line.id);
                        renderLines();
                        var hint = VLRecorder.hint(take.peak);
                        $('[data-take-hint]').textContent = hint.text;
                        $('[data-take-hint]').classList.toggle('is-error', hint.level === 'bad');
                        status.textContent = (body.replaced ? 'Дубль перезаписан' : 'Дубль записан') + ': реплика '
                            + (myLines.indexOf(line) + 1) + ' из ' + myLines.length + ', записано ' + body.recorded + ' из ' + body.total;
                        $('[data-review]').hidden = false;
                        task = null;
                        if (body.allDone) setPhase('REVIEW');
                        listen(line);            // сразу проиграть дубль поверх видео
                        poll();
                    });
            }).catch(function (err) {
                root.classList.remove('is-recording');
                if (recorder.recording()) recorder.stop();
                player.pause();
                task = null;
                status.textContent = 'Дубль не записан: ' + err.message;
                status.classList.add('is-error');
                setPhase(phase);
            });
        }

        /**
         * Прослушать дубль: видео с 0,5 с до реплики, дубль звучит с выбранным эффектом поверх приглушённого оригинала.
         * Эффект — тот же код effects.js, что в просмотре версий и при экспорте; сдвиг высоты не задерживает голос.
         */
        function listen(line) {
            var take = lastTake[line.id];
            if (!take || task) return;
            task = { kind: 'listen', line: line };
            setPhase(phase);
            var playing = null;
            bufferOf(take.url).then(function (buffer) {
                if (fxCtx.state === 'suspended') fxCtx.resume();
                player.seek(Math.max(0, line.start - 0.5));
                player.play();
                var begin = line.start - take.offsetMs / 1000;   // где в видео начинается дубль
                return waitTime(begin).then(function () {
                    playing = VLEffects.play(fxCtx, buffer, take.effect, fxCtx.currentTime, null, Math.max(0, player.time() - begin));
                    root.setAttribute('data-listening', take.effect);
                    return waitTime(Math.min(length, line.end + 0.5));
                });
            }).catch(function (err) {
                $('[data-record-status]').textContent = 'Не удалось проиграть дубль: ' + err.message;
            }).then(function () {
                if (playing) playing.stop();
                root.removeAttribute('data-listening');
                player.pause();
                task = null;
                setPhase(phase);
            });
        }

        $('[data-record]').addEventListener('click', function () { record(selected || nextUnrecorded()); });
        $('[data-rerecord]').addEventListener('click', function () { record(selected); });
        $('[data-listen]').addEventListener('click', function () { if (selected) listen(selected); });
        $('[data-next-line]').addEventListener('click', function () {
            if (api.onNext) { $('[data-review]').hidden = true; api.onNext(); return; }   // «По ролям»: передать ход
            var next = nextUnrecorded(selected);
            $('[data-review]').hidden = true;
            select(next);
            if (next) { player.pause(); player.seek(Math.max(0, next.start - PREROLL)); }
            else $('[data-record-status]').textContent = 'Все ваши реплики записаны. Ждём остальных игроков.';
        });

        // ===== Управление плеером =====
        function playLabel() { $('[data-play] span').textContent = player.paused() ? 'Играть сцену' : 'Пауза'; }
        function toggle() { if (task) return; if (player.paused()) player.play(); else player.pause(); }
        function jump(dir) {
            if (task) return;
            var t = player.time() + PREROLL;
            var target = dir > 0 ? myLines.filter(function (l) { return l.start > t + 0.05; })[0]
                : myLines.filter(function (l) { return l.start < t - 0.05; }).pop();
            if (target) { select(target); player.pause(); player.seek(Math.max(0, target.start - PREROLL)); }
        }
        $('[data-play]').addEventListener('click', toggle);
        $('[data-prev]').addEventListener('click', function () { jump(-1); });
        $('[data-next]').addEventListener('click', function () { jump(1); });
        document.addEventListener('keydown', function (e) {
            if (/^(INPUT|TEXTAREA|SELECT|BUTTON)$/.test(e.target.tagName)) return;
            if (e.code === 'Space') { e.preventDefault(); toggle(); }
            if (e.code === 'KeyR') { e.preventDefault(); record(selected || nextUnrecorded()); }
        });

        var scale = $('[data-scale]'), step = length > 60 ? 10 : length > 20 ? 5 : 2;
        for (var t = 0; t <= length + 1e-9; t += step) {
            var s = document.createElement('span');
            s.style.left = (t / length * 100) + '%';
            s.textContent = fmt(t).replace(/\.0$/, '');
            scale.append(s);
        }

        // ===== Каждый кадр: суфлёр, курсор, приглушение оригинала на своих репликах =====
        function tick() {
            var t = Math.max(0, Math.min(length, player.time()));
            var state = prompter.update(t);
            if (task && task.kind === 'listen') $('[data-countdown]').hidden = true;   // при прослушивании отсчёт не нужен
            // в просмотре версий (день 17) приглушением управляет round.js: оригинал тише там, где звучит дубль версии
            player.duck(api.duck ? api.duck(t) : state.mine);
            if (api.duck) $('[data-countdown]').hidden = !api.countdown;
            timeline.update(t);
            $('[data-clock]').textContent = fmt(t) + ' / ' + fmt(length);
            playLabel();
            root.setAttribute('data-volume', player.volume().toFixed(2));   // для проверки приглушения
            requestAnimationFrame(tick);
        }

        function lineById(id) { return prompter.lines.filter(function (l) { return l.id === id; })[0] || null; }

        // ===== Для модулей раунда (round.js, playback.js, voting.js — день 17; turns.js — день 18) =====
        var api = window.VLStudio = {
            data: data, script: script, chars: chars, player: player, mine: mine,
            bufferOf: bufferOf, audio: function () { return fxCtx; },
            duck: null, countdown: false,
            renderPlayers: renderPlayers,
            turn: null, onNext: null, onRecordStart: null,
            lineById: lineById,
            busy: function () { return !!task; },
            refresh: function () { setPhase(phase); },
            focusLine: function (line) {
                if (task) return;
                select(line);
                $('[data-review]').hidden = !lastTake[line.id];
                player.pause();
                player.seek(Math.max(0, line.start - PREROLL));
            },
            stopRecording: function () { if (task) task = null; player.pause(); $('[data-review]').hidden = true; }
        };
        document.dispatchEvent(new CustomEvent('vlstudio:ready'));

        renderPlayers(null);
        select(data.role === 'PLAYER' ? nextUnrecorded() : null);
        setPhase(phase);
        if (data.role !== 'PLAYER') $('[data-mic-panel]').hidden = true;
        // В свёрнутой вкладке опрос не нужен (смену фазы всё равно пришлёт WebSocket), при возврате — сразу свежие данные
        setInterval(function () { if (!document.hidden) poll(); }, POLL_MS);
        document.addEventListener('visibilitychange', function () { if (!document.hidden) poll(); });
        requestAnimationFrame(tick);
    }
})();
