/*
 * VoiceLab — плеер сцены пака (день 14): один интерфейс для видео HTML5 (свой загруженный клип) и встроенных плееров
 *   YouTube IFrame API, VK Видео и Rutube (два последних — с 28.10.2026, управление через postMessage).
 *   var p = VLPlayer({ video: <video>, clipStart: 12, clipEnd: 38.5, background: '/…/bg.mp3', onEnd: fn });
 *   var p = VLPlayer({ youtube: { element: 'div-id', videoId: 'eRsGyueVLvQ', source: 'YOUTUBE' }, clipStart: 180, clipEnd: 250 });
 *     source — YOUTUBE, VK или RUTUBE (packs.source_type), videoId — packs.video_url; без source — YouTube.
 *   p.time() — секунды от начала фрагмента; p.seek(t); p.play(); p.pause(); p.paused(); p.length;
 *   p.duck(true) — плавно приглушить оригинал до 10 % (или, если есть фоновая дорожка, заменить оригинал ею); p.duck(false) — вернуть.
 *   opt.duckLevel — другой уровень приглушения (страница просмотра /replay, день 19: фоновая дорожка уже в файле озвучки).
 * Воспроизводится только фрагмент пака: дойдя до конца сцены, плеер останавливается и вызывает onEnd.
 * Используют студия записи (studio.jsp), редактор разметки (pack_editor.jsp), итоги и просмотр озвучки (replay.jsp).
 */
(function () {
    'use strict';

    var DUCK_LEVEL = 0.1;       // громкость оригинала на репликах игрока
    var FADE_MS = 250;          // плавное изменение громкости — без щелчков
    var DRIFT_SEC = 0.15;       // фоновая дорожка подтягивается к видео, если разошлась сильнее

    var SOURCE_TITLE = { YOUTUBE: 'YouTube', VK: 'VK Видео', RUTUBE: 'Rutube' };

    // ===== Встроенный плеер сервиса: YouTube, VK Видео или Rutube (после плана, 28.10.2026) =====
    /**
     * Общая часть для трёх сервисов: сообщение поверх сцены, если ролик не играет (иначе виден только чёрный экран),
     * и сторож «нажали Пуск, а ролик не пошёл за 6 с». cfg = { element: 'id', videoId: '…', source: 'YOUTUBE' | 'VK' | 'RUTUBE' }.
     */
    function embedded(cfg, start) {
        var source = cfg.source || 'YOUTUBE';
        var title = SOURCE_TITLE[source] || source;
        var host = document.getElementById(cfg.element);
        var notice = document.createElement('p');
        notice.className = 'player-notice';
        notice.setAttribute('role', 'status');
        notice.hidden = true;
        if (host && host.parentNode) host.parentNode.appendChild(notice);
        var warn = function (text) { notice.textContent = text; notice.hidden = !text; };
        var wantPlay = 0;
        var hooks = {
            error: function (text) { warn(text + ' Можно загрузить для пака видеофайл.'); },
            playing: function () { wantPlay = 0; warn(''); }
        };
        var p = source === 'VK' ? vkPlayer(host, cfg.videoId, start, hooks)
            : source === 'RUTUBE' ? rutubePlayer(host, cfg.videoId, start, hooks)
            : youtubePlayer(cfg, start, hooks);
        setInterval(function () {
            if (wantPlay && Date.now() - wantPlay > 6000 && notice.hidden) {
                // плеер не ответил вовсе: сервис показал во фрейме проверку «вы не робот» (VK — challenge.html) или фрейм не загрузился
                if (source !== 'YOUTUBE' && !p.ready()) {
                    warn('Плеер ' + title + ' не загрузился. Сервис может проверять, что вы не робот (так бывает с адресов '
                        + 'дата-центров и при частых запросах) — откройте сайт ' + title + ' в этом браузере и обновите страницу, '
                        + 'или загрузите для пака видеофайл.');
                    return;
                }
                warn(source === 'YOUTUBE'
                    // чаще всего YouTube просит войти в аккаунт («подтвердите, что вы не бот») — так бывает с адресов дата-центров
                    ? 'YouTube не запускает ролик. Возможно, он просит войти в аккаунт — войдите на youtube.com в этом браузере '
                        + 'и обновите страницу, или загрузите для пака видеофайл.'
                    : title + ' не запускает ролик: он может быть закрыт, удалён или недоступен для встраивания. '
                        + 'Проверьте ссылку или загрузите для пака видеофайл.');
            }
        }, 1000);
        var play = p.play, pause = p.pause;
        p.play = function () { if (!wantPlay) wantPlay = Date.now(); play(); };
        p.pause = function () { wantPlay = 0; pause(); };
        p.element = null;
        return p;
    }

    /** Время между событиями плеера: сервис присылает его несколько раз в секунду (VK — целыми секундами), между ними досчитываем. */
    function clock(start) {
        var time = start, at = 0, playing = false;
        return {
            set: function (t) { if (typeof t === 'number' && isFinite(t)) { time = t; at = performance.now(); } },
            playing: function (on) { if (on !== undefined) { if (on !== playing) this.set(this.now()); playing = on; } return playing; },
            now: function () { return playing && at ? time + (performance.now() - at) / 1000 : time; }
        };
    }

    function frameIn(host, src, title) {
        var f = document.createElement('iframe');
        f.src = src;
        f.title = title;
        f.allow = 'autoplay; encrypted-media; fullscreen; picture-in-picture';
        f.setAttribute('allowfullscreen', '');
        host.appendChild(f);
        return f;
    }

    function youtubePlayer(cfg, start, hooks) {
        var yt = null, isReady = false;
        var pending = { seek: null, play: null };    // команды до onReady: раньше они молча пропадали
        var YT_ERRORS = {
            2: 'Неверная ссылка на ролик YouTube.',
            5: 'Этот ролик YouTube нельзя воспроизвести во встроенном плеере.',
            100: 'Ролик удалён с YouTube или стал закрытым.',
            // 101 и 150 YouTube отдаёт и при запрете встраивания, и когда просит войти в аккаунт («вы не бот»)
            101: 'YouTube не разрешает показать ролик здесь: автор запретил встраивание или YouTube просит войти в аккаунт — войдите на youtube.com в этом браузере и обновите страницу.',
            150: 'YouTube не разрешает показать ролик здесь: автор запретил встраивание или YouTube просит войти в аккаунт — войдите на youtube.com в этом браузере и обновите страницу.',
            153: 'YouTube не принял запрос встроенного плеера.'
        };
        var create = function () {
            yt = new YT.Player(cfg.element, {
                videoId: cfg.videoId,
                playerVars: { start: Math.floor(start), rel: 0, playsinline: 1, controls: 0, disablekb: 1 },
                events: {
                    onReady: function () {
                        isReady = true;
                        if (pending.seek != null) yt.seekTo(pending.seek, true);
                        if (pending.play === true) yt.playVideo();
                    },
                    onError: function (e) { hooks.error(YT_ERRORS[e.data] || 'YouTube не воспроизводит ролик (код ' + e.data + ').'); },
                    onStateChange: function (e) { if (e.data === 1) hooks.playing(); }
                }
            });
        };
        if (window.YT && YT.Player) create();
        else {
            var prev = window.onYouTubeIframeAPIReady;
            window.onYouTubeIframeAPIReady = function () { if (prev) prev(); create(); };
            if (!document.querySelector('script[src*="youtube.com/iframe_api"]')) {
                var s = document.createElement('script');
                s.src = 'https://www.youtube.com/iframe_api';
                document.head.appendChild(s);
            }
        }
        return {
            currentTime: function () { return isReady ? yt.getCurrentTime() : start; },
            seekTo: function (sec) { if (isReady) yt.seekTo(sec, true); else pending.seek = sec; },
            play: function () { if (isReady) yt.playVideo(); else pending.play = true; },
            pause: function () { if (isReady) yt.pauseVideo(); else pending.play = false; },
            paused: function () { return !isReady || yt.getPlayerState() !== 1; },
            setVolume: function (x) { if (isReady) yt.setVolume(Math.round(x * 100)); },
            ready: function () { return isReady; }
        };
    }

    /**
     * VK Видео: iframe video_ext.php с js_api=1. Протокол тот же, что у vk.ru/js/api/videoplayer.js
     * (dev.vk.com/ru/widgets/video): команды {method: 'play' | 'pause' | 'seek' | 'set_volume' | 'init'},
     * в ответ — {event, state, time, …}. Свой код вместо чужого скрипта: не нужно пускать его в CSP.
     * Сразу после inited плеер ещё может пропустить play (видео не загрузилось) — как и у Rutube, адаптер помнит,
     * должно ли видео играть, и повторяет команду, пока плеер не подтвердит состояние (не больше 8 раз).
     */
    function vkPlayer(host, id, start, hooks) {
        var m = /^(-?\d+)_(\d+)(?:_([0-9a-f]+))?$/.exec(id) || [];
        var t = Math.floor(start);
        var f = frameIn(host, 'https://vk.com/video_ext.php?oid=' + m[1] + '&id=' + m[2] + (m[3] ? '&hash=' + m[3] : '')
            + '&js_api=1&t=' + Math.floor(t / 60) + 'm' + (t % 60) + 's', 'Сцена из VK Видео');
        var c = clock(start), inited = false, origin = '*';
        var want = null, tries = 0, seekTo = null;   // желаемое состояние: true — играть, false — пауза, null — неважно
        function post(msg) {
            if (f.contentWindow) f.contentWindow.postMessage(msg, origin);
        }
        function push() {
            if (!inited) return;
            if (seekTo != null) { post({ method: 'seek', time: seekTo }); seekTo = null; }
            if (want === null) return;
            if (want === c.playing() || tries >= 8) { want = null; return; }
            tries++;
            post({ method: want ? 'play' : 'pause' });
        }
        window.addEventListener('message', function (e) {
            if (e.source !== f.contentWindow || !e.data || typeof e.data !== 'object') return;
            if (origin === '*' && /^https:\/\/([a-z0-9.-]+\.)?vk(video)?\.(com|ru)$/.test(e.origin)) origin = e.origin;
            var d = e.data;
            if (typeof d.time === 'number') c.set(d.time);
            if (d.event === 'inited') { inited = true; push(); }
            if (d.event === 'started' || d.event === 'resumed' || (d.event === 'timeupdate' && d.state === 'playing')) {
                if (!c.playing()) hooks.playing();
                c.playing(true);
            }
            if (d.event === 'paused' || d.event === 'ended') c.playing(false);
            if (want !== null && c.playing() === want) want = null;
            if (d.event === 'error') { c.playing(false); want = null; hooks.error('VK Видео не воспроизводит ролик: он закрыт, удалён или недоступен для встраивания.'); }
        });
        // «init» до загрузки iframe теряется — повторяем, пока плеер не ответит; потом — повтор play/pause
        var initTries = 0;
        setInterval(function () {
            if (!inited) { if (++initTries <= 60) post({ method: 'init' }); return; }
            push();
        }, 700);
        return {
            currentTime: function () { return c.now(); },
            seekTo: function (sec) { c.set(sec); seekTo = sec; push(); },
            play: function () { want = true; tries = 0; push(); },
            pause: function () { c.playing(false); want = false; tries = 0; post({ method: 'pause' }); },
            paused: function () { return !c.playing(); },
            setVolume: function (x) { if (inited) post({ method: 'set_volume', volume: x }); },
            ready: function () { return inited; }
        };
    }

    /**
     * Rutube: iframe rutube.ru/play/embed/ID, управление через postMessage строкой JSON
     * {type: 'player:play' | 'player:pause' | 'player:setCurrentTime' | 'player:setVolume', data: {…}};
     * плеер присылает player:ready, player:canPlay, player:currentTime, player:changeState, player:error.
     * Между player:ready и player:canPlay (до нескольких секунд) команду play плеер молча пропускает — а студия жмёт
     * «Записать» сразу после открытия. Поэтому адаптер помнит, должно ли видео играть, и повторяет команду,
     * пока плеер не подтвердит состояние (не больше 8 раз на одно нажатие).
     */
    function rutubePlayer(host, id, start, hooks) {
        var parts = String(id).split(':');
        var f = frameIn(host, 'https://rutube.ru/play/embed/' + parts[0] + '/?t=' + Math.floor(start)
            + (parts[1] ? '&p=' + encodeURIComponent(parts[1]) : ''), 'Сцена из Rutube');
        var c = clock(start), isReady = false;
        var want = null, tries = 0, seekTo = null;   // желаемое состояние: true — играть, false — пауза, null — неважно
        function post(type, data) {
            if (f.contentWindow) f.contentWindow.postMessage(JSON.stringify({ type: 'player:' + type, data: data || {} }), 'https://rutube.ru');
        }
        function push() {
            if (!isReady) return;
            if (seekTo != null) { post('setCurrentTime', { time: seekTo }); seekTo = null; }
            if (want === null) return;
            if (want === c.playing() || tries >= 8) { want = null; return; }
            tries++;
            post(want ? 'play' : 'pause');
        }
        setInterval(push, 700);
        window.addEventListener('message', function (e) {
            if (e.source !== f.contentWindow || typeof e.data !== 'string') return;
            var msg;
            try { msg = JSON.parse(e.data); } catch (err) { return; }
            var d = msg.data || {};
            if (msg.type === 'player:ready' || msg.type === 'player:canPlay') { isReady = true; push(); }
            if (msg.type === 'player:currentTime') c.set(typeof d.time === 'number' ? d.time : d.currentTime);
            if (msg.type === 'player:changeState') {
                // seeking, seeked, buffering — не пауза: играет ли видео, говорит флаг isPlaying
                var on = d.state === 'playing' ? true : /^(pause|paused|completed|stopped)$/.test(d.state) ? false
                    : typeof d.isPlaying === 'boolean' ? d.isPlaying : c.playing();
                c.playing(on);
                if (on) hooks.playing();
                if (want !== null && on === want) want = null;
            }
            if (msg.type === 'player:error') { c.playing(false); want = null; hooks.error('Rutube не воспроизводит ролик: он закрыт, удалён или недоступен для встраивания.'); }
        });
        return {
            currentTime: function () { return c.now(); },
            seekTo: function (sec) { c.set(sec); seekTo = sec; push(); },
            play: function () { want = true; tries = 0; push(); },
            pause: function () { c.playing(false); want = false; tries = 0; post('pause'); },
            paused: function () { return !c.playing(); },
            setVolume: function (x) { if (isReady) post('setVolume', { volume: x }); },
            ready: function () { return isReady; }
        };
    }

    window.VLPlayer = function (opt) {
        var start = opt.clipStart, end = opt.clipEnd, length = Math.round((end - start) * 10) / 10;
        var bg = opt.background ? new Audio(opt.background) : null;
        if (bg) { bg.preload = 'auto'; bg.volume = 0; }
        var level = 1, target = 1, applied = -1, ducked = false, ended = false;
        var api;

        // ===== Источник: видео HTML5 или YouTube =====
        if (opt.video) {
            var v = opt.video;
            api = {
                element: v,
                currentTime: function () { return v.currentTime; },
                seekTo: function (sec) { v.currentTime = sec; },
                // play() возвращает Promise: если видео сразу ставят на паузу (стоп, смена версии), он отклоняется —
                // это нормально и не ошибка; без catch браузер пишет «Uncaught (in promise)» (день 23)
                play: function () { var p = v.play(); if (p && p.catch) p.catch(function () {}); return p; },
                pause: function () { v.pause(); },
                paused: function () { return v.paused; },
                setVolume: function (x) { v.volume = x; },
                ready: function () { return true; }
            };
        } else {
            api = embedded(opt.youtube, start);
        }

        // ===== Громкость, фоновая дорожка и конец сцены — на каждом кадре =====
        var last = performance.now();
        function frame(now) {
            var dt = now - last;
            last = now;
            if (level !== target) {
                var step = dt / FADE_MS;
                level = level < target ? Math.min(target, level + step) : Math.max(target, level - step);
            }
            if (level !== applied) {
                api.setVolume(level);
                applied = level;
                // есть фоновая дорожка: на реплике оригинал уходит совсем, вместо него звучит дорожка без голосов
                if (bg) bg.volume = 1 - level;
            }
            if (bg && !api.paused() && Math.abs(bg.currentTime - api.currentTime()) > DRIFT_SEC) bg.currentTime = api.currentTime();
            if (!api.paused() && api.currentTime() >= end - 0.02) {
                api.pause();
                if (bg) bg.pause();
                if (!ended) { ended = true; if (opt.onEnd) opt.onEnd(); }
            }
            requestAnimationFrame(frame);
        }
        requestAnimationFrame(frame);

        return {
            length: length,
            element: api.element,
            ready: api.ready,
            /** Время от начала фрагмента, сек. */
            time: function () { return api.currentTime() - start; },
            seek: function (t) {
                var sec = start + Math.max(0, Math.min(length, t));
                api.seekTo(sec);
                if (bg) bg.currentTime = sec;
                ended = false;
            },
            play: function () {
                if (api.currentTime() < start - 0.05 || api.currentTime() >= end - 0.05) this.seek(0);
                ended = false;
                api.play();
                if (bg) { bg.currentTime = api.currentTime(); bg.play().catch(function () {}); }
            },
            pause: function () { api.pause(); if (bg) bg.pause(); },
            paused: function () { return api.paused(); },
            duck: function (on) {
                if (on === ducked) return;
                ducked = on;
                target = on ? (bg ? 0 : opt.duckLevel != null ? opt.duckLevel : DUCK_LEVEL) : 1;
            },
            /** Текущая громкость оригинала 0–1 (для проверки приглушения). */
            volume: function () { return level; }
        };
    };
})();
