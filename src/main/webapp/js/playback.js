/*
 * VoiceLab — просмотр версии игрока (день 17): видео сцены и дубли автора поверх него, у всех одновременно.
 *   VLPlayback.play(studio, version, startAtLocalMs) → { stop(), activeAt(t) }
 * version — { takes: [{ lineId, url, effect, offsetMs }], latencyMs }; имя автора не передаётся.
 * Сервер назначает момент начала (startAt); если игрок подключился позже, версия начинается с нужного места.
 * Каждый дубль звучит с эффектом (effects.js) и ставится с учётом смещения начала записи (offsetMs) и задержки
 * микрофона автора по калибровке (latencyMs) — голос попадает точно под видео. В общей озвучке «По ролям» (день 18)
 * авторы разные, поэтому задержка указана у каждого дубля (take.latencyMs), иначе берётся общая version.latencyMs.
 *   VLPlayback.preload(studio, version) — загрузить дубли заранее, пока идёт предыдущая версия.
 * День 22: во время показа раз в секунду сверяется, где видео и где оно должно быть по часам сервера; расхождение
 * больше 0,25 с (видео подгружалось, вкладка тормозила) исправляется перемоткой. Замеры пишутся в журнал
 * window.VLSyncJournal: { server — время сервера по сверке, мс; real — время компьютера без подмены Date (для стенда),
 * video и expected — секунды сцены; diff — разница; fixed }.
 * Пока дубли грузятся, студия получает studio.loading(загружено, всего) и показывает индикатор.
 */
(function () {
    'use strict';

    function lineOf(studio, id) {
        return studio.script.lines.filter(function (l) { return l.id === id; })[0];
    }

    var DRIFT = 0.25;            // с: больше — видео перематывается на нужное место
    var journal = window.VLSyncJournal = window.VLSyncJournal || [];

    function preload(studio, version) {
        var done = 0, total = version.takes.length;
        if (studio.loading) studio.loading(0, total);
        return Promise.all(version.takes.map(function (t) {
            return studio.bufferOf(studio.data.ctx + t.url).then(function (b) {
                done++;
                if (studio.loading) studio.loading(done, total);
                return b;
            });
        }));
    }

    function play(studio, version, startAtLocal) {
        var sources = [], timer = 0, check = 0, stopped = false;
        var player = studio.player;
        var spans = version.takes.map(function (t) {
            var line = lineOf(studio, t.lineId);
            // где в видео начинается дубль: запись шла с 0,3 с до реплики, микрофон запаздывает на latencyMs
            var latency = t.latencyMs != null ? t.latencyMs : version.latencyMs;
            var begin = line.start - t.offsetMs / 1000 - latency / 1000;
            return { take: t, line: line, begin: begin };
        });

        preload(studio, version).then(function (buffers) {
            if (stopped) return;
            var ctx = studio.audio();               // дублей ещё нет (первая реплика «По ролям») — звука нет, только видео
            if (ctx && ctx.state === 'suspended') ctx.resume();
            var wait = Math.max(0, startAtLocal - Date.now());
            timer = setTimeout(function () {
                if (stopped) return;
                var elapsed = Math.max(0, (Date.now() - startAtLocal) / 1000);   // подключились позже — догоняем
                player.seek(elapsed);
                player.play();
                var base = ctx ? ctx.currentTime : 0;
                spans.forEach(function (s, i) {
                    var at = s.begin - elapsed;
                    sources.push(VLEffects.play(ctx, buffers[i], s.take.effect, base + Math.max(0, at), null, Math.max(0, -at)));
                });
                // ===== Сверка раз в секунду: видео должно быть там, где велит время сервера =====
                check = setInterval(function () {
                    if (stopped) return;
                    var expected = (Date.now() - startAtLocal) / 1000;
                    if (expected >= player.length - 0.3) return;               // сцена кончается — не трогаем
                    var video = player.time(), diff = video - expected, fixed = Math.abs(diff) > DRIFT;
                    journal.push({ server: window.VLClock ? VLClock.now() : Date.now(), real: performance.timeOrigin + performance.now(),
                        video: video, expected: expected, diff: diff, fixed: fixed });
                    if (fixed) player.seek(expected);
                }, 1000);
            }, wait);
        });

        return {
            /** keepVideo — только заглушить дубли, видео не останавливать (игрок как раз начал запись). */
            stop: function (keepVideo) {
                stopped = true;
                clearTimeout(timer);
                clearInterval(check);
                sources.forEach(function (s) { s.stop(); });
                if (!keepVideo) player.pause();
            },
            /** Звучит ли в момент t дубль этой версии — тогда оригинал приглушается. */
            activeAt: function (t) {
                return spans.some(function (s) { return t >= s.line.start && t < s.line.end; });
            }
        };
    }

    window.VLPlayback = { play: play, preload: preload };
})();
