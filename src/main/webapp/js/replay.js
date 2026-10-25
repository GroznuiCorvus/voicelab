/*
 * VoiceLab — страница просмотра озвучки /replay (день 19).
 * Видео WebM играет само (обычный <video controls>). Звуковой файл WAV/MP3 звучит поверх клипа пака:
 *   - свой клип — видео без звука (оригинал уже сведён в файл), звук и видео сверяются на каждом кадре;
 *   - YouTube — ролик со своим звуком, на репликах игроков он приглушается, как в игре (player.js, duck).
 * Владелец: «Поделиться» (POST /api/exports/{id}/share), показ в галерее, удаление. Остальные вошедшие — лайк.
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-replay-page]');
    if (!root) return;
    var ctx = root.getAttribute('data-ctx') || '';
    var id = root.getAttribute('data-id');
    var data = JSON.parse(document.getElementById('replay-data').textContent);
    var $ = function (sel) { return document.querySelector(sel); };
    var DRIFT = 0.2;         // звук подтягивается к видео, если разошёлся сильнее, с

    // ======================== Звук поверх клипа ========================
    if (data.kind === 'AUDIO') {
        var audio = $('[data-audio]'), btn = $('[data-play]'), time = $('[data-replay-time]');
        var video = $('[data-video]');
        if (video) video.src = data.video;
        var playing = false;
        var player = VLPlayer({
            video: data.youtube ? null : video,
            youtube: data.youtube ? { element: 'replay-youtube', videoId: data.youtube } : null,
            clipStart: data.clipStart,
            clipEnd: data.clipEnd,
            duckLevel: data.duckLevel,
            onEnd: stop
        });
        var label = btn.lastChild;

        function fmt(t) { t = Math.max(0, Math.floor(t)); return Math.floor(t / 60) + ':' + ('0' + t % 60).slice(-2); }

        function stop() {
            playing = false;
            player.pause();
            audio.pause();
            player.duck(false);
            label.textContent = 'Смотреть';
        }

        btn.addEventListener('click', function () {
            if (playing) { stop(); return; }
            playing = true;
            player.seek(0);
            player.play();
            audio.currentTime = 0;
            audio.play().catch(function () { stop(); });
            label.textContent = 'Остановить';
        });
        audio.addEventListener('ended', function () { if (playing) stop(); });

        (function tick() {
            btn.disabled = !player.ready() || audio.readyState < 2;
            if (playing) {
                var t = player.time();
                if (data.youtube) player.duck(data.duck.some(function (s) { return t >= s[0] && t < s[1]; }));
                if (!player.paused() && Math.abs(audio.currentTime - t) > DRIFT) audio.currentTime = t;
                time.textContent = fmt(t) + ' / ' + fmt(data.clipEnd - data.clipStart);
            }
            requestAnimationFrame(tick);
        })();
    }

    // ======================== Лайк и управление файлом ========================
    function post(action, body) {
        return fetch(ctx + '/api/exports/' + id + '/' + action, { method: 'POST', credentials: 'same-origin',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: body || '' })
            .then(function (r) { return r.json().then(function (j) { if (!r.ok) throw new Error(j.error); return j; }); });
    }

    var like = $('[data-like]');
    if (like) like.addEventListener('click', function () {
        var on = like.getAttribute('aria-pressed') !== 'true';
        post('like', 'liked=' + on).then(function (res) {
            like.setAttribute('aria-pressed', String(res.liked));
            $('[data-likes]').textContent = res.likes;
        });
    });

    var status = $('[data-owner-status]');
    var fail = function (err) { status.textContent = err.message; };

    var share = $('[data-share]');
    if (share) share.addEventListener('click', function () {
        post('share').then(function (res) {
            $('[data-share-url]').value = res.url;
            $('[data-share-row]').hidden = false;
            share.hidden = true;
            status.textContent = 'Ссылка готова — отправьте её друзьям.';
        }).catch(fail);
    });

    var copy = $('[data-copy]');
    if (copy) copy.addEventListener('click', function () {
        var input = $('[data-share-url]');
        input.select();
        (navigator.clipboard ? navigator.clipboard.writeText(input.value) : Promise.reject(new Error('')))
            .then(function () { status.textContent = 'Ссылка скопирована.'; })
            .catch(function () { status.textContent = 'Скопируйте ссылку вручную: она выделена.'; });
    });

    var pub = $('[data-public]');
    if (pub) pub.addEventListener('change', function () {
        post('public', 'public=' + pub.checked).then(function (res) {
            status.textContent = res.public ? 'Озвучка в галерее: её видят все вошедшие игроки.' : 'Озвучка убрана из галереи.';
        }).catch(function (err) { pub.checked = !pub.checked; fail(err); });
    });

    var del = $('[data-delete]');
    if (del) del.addEventListener('click', function () {
        if (!window.confirm('Удалить файл озвучки? Ссылка «Поделиться» перестанет открываться.')) return;
        post('delete').then(function () { window.location.href = ctx + '/home?exportDeleted'; }).catch(fail);
    });
})();
