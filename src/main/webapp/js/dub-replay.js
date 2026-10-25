/*
 * VoiceLab — пересмотр общей озвучки «По ролям» на странице итогов (день 18).
 * Сцена пака и дубли всех игроков поверх приглушённого оригинала — тот же код, что в общем просмотре студии
 * (player.js, effects.js, playback.js); у каждого дубля своя задержка микрофона автора.
 * Кнопка «Сохранить в мои озвучки» — POST /api/dubs; сохранённая озвучка видна во вкладке «Мои озвучки» на главной.
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-dub-replay]');
    if (!root) return;
    var ctx = root.getAttribute('data-ctx') || '';
    var $ = function (sel) { return root.querySelector(sel); };
    var dub = JSON.parse(document.getElementById('dub-data').textContent);
    var packId = root.getAttribute('data-pack');
    var roundId = root.getAttribute('data-round');

    fetch(ctx + '/api/packs/' + packId + '/script', { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
        .then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
        .then(start)
        .catch(function (err) { $('[data-replay-status]').textContent = 'Не удалось загрузить сцену (' + err.message + ')'; });

    function start(script) {
        var audio = null, buffers = {}, playing = null;
        var player = VLPlayer({
            video: $('[data-video]'),
            youtube: $('[data-video]') ? null : { element: 'replay-youtube', videoId: script.video },
            clipStart: script.clipStart,
            clipEnd: script.clipEnd,
            background: script.background,
            onEnd: stop
        });
        var studio = {
            data: { ctx: ctx }, script: script, player: player,
            audio: function () { return audio; },
            bufferOf: function (url) {
                if (!buffers[url]) {
                    buffers[url] = Promise.all([VLEffects.ready(audio), fetch(url, { credentials: 'same-origin' })
                        .then(function (r) { return r.arrayBuffer(); })
                        .then(function (b) { return audio.decodeAudioData(b); })]).then(function (x) { return x[1]; });
                }
                return buffers[url];
            }
        };
        var btn = $('[data-replay]');
        btn.disabled = false;
        $('[data-replay-status]').textContent = dub.takes.length + ' дублей поверх сцены';

        function stop() {
            if (playing) playing.stop();
            playing = null;
            btn.textContent = 'Смотреть озвучку';
        }

        btn.addEventListener('click', function () {
            if (playing) { stop(); return; }
            if (!audio) audio = new (window.AudioContext || window.webkitAudioContext)();   // после нажатия — браузер разрешит звук
            playing = VLPlayback.play(studio, dub, Date.now() + 300);
            btn.textContent = 'Остановить';
        });

        (function tick() {
            player.duck(!!playing && playing.activeAt(player.time()));
            requestAnimationFrame(tick);
        })();
    }

    var save = $('[data-save-dub]');
    if (save) save.addEventListener('click', function () {
        var saved = save.getAttribute('aria-pressed') === 'true';
        fetch(ctx + '/api/dubs', { method: 'POST', credentials: 'same-origin',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
            body: 'roundId=' + roundId + '&saved=' + !saved })
            .then(function (r) { return r.json().then(function (j) { return { ok: r.ok, body: j }; }); })
            .then(function (res) {
                if (!res.ok) throw new Error(res.body.error);
                save.setAttribute('aria-pressed', String(res.body.saved));
                save.textContent = res.body.saved ? 'Сохранено в «Мои озвучки»' : 'Сохранить в мои озвучки';
                save.classList.toggle('btn-primary', !res.body.saved);
            })
            .catch(function (err) { $('[data-replay-status]').textContent = 'Не сохранено: ' + err.message; });
    });
})();
