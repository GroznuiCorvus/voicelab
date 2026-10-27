/*
 * VoiceLab — плеер сцены пака (день 14): один интерфейс для видео HTML5 (свой загруженный клип) и YouTube IFrame API.
 *   var p = VLPlayer({ video: <video>, clipStart: 12, clipEnd: 38.5, background: '/…/bg.mp3', onEnd: fn });
 *   var p = VLPlayer({ youtube: { element: 'div-id', videoId: 'eRsGyueVLvQ' }, clipStart: 180, clipEnd: 250 });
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
            var yt = null, isReady = false;
            var create = function () {
                yt = new YT.Player(opt.youtube.element, {
                    videoId: opt.youtube.videoId,
                    playerVars: { start: Math.floor(start), rel: 0, playsinline: 1, controls: 0, disablekb: 1 },
                    events: { onReady: function () { isReady = true; } }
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
            api = {
                element: null,
                currentTime: function () { return isReady ? yt.getCurrentTime() : start; },
                seekTo: function (sec) { if (isReady) yt.seekTo(sec, true); },
                play: function () { if (isReady) yt.playVideo(); },
                pause: function () { if (isReady) yt.pauseVideo(); },
                paused: function () { return !isReady || yt.getPlayerState() !== 1; },
                setVolume: function (x) { if (isReady) yt.setVolume(Math.round(x * 100)); },
                ready: function () { return isReady; }
            };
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
