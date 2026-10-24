/*
 * VoiceLab — просмотр версии игрока (день 17): видео сцены и дубли автора поверх него, у всех одновременно.
 *   VLPlayback.play(studio, version, startAtLocalMs) → { stop(), activeAt(t) }
 * version — { takes: [{ lineId, url, effect, offsetMs }], latencyMs }; имя автора не передаётся.
 * Сервер назначает момент начала (startAt); если игрок подключился позже, версия начинается с нужного места.
 * Каждый дубль звучит с эффектом (effects.js) и ставится с учётом смещения начала записи (offsetMs) и задержки
 * микрофона автора по калибровке (latencyMs) — голос попадает точно под видео.
 *   VLPlayback.preload(studio, version) — загрузить дубли заранее, пока идёт предыдущая версия.
 */
(function () {
    'use strict';

    function lineOf(studio, id) {
        return studio.script.lines.filter(function (l) { return l.id === id; })[0];
    }

    function preload(studio, version) {
        return Promise.all(version.takes.map(function (t) { return studio.bufferOf(studio.data.ctx + t.url); }));
    }

    function play(studio, version, startAtLocal) {
        var sources = [], timer = 0, stopped = false;
        var player = studio.player;
        var spans = version.takes.map(function (t) {
            var line = lineOf(studio, t.lineId);
            // где в видео начинается дубль: запись шла с 0,3 с до реплики, микрофон запаздывает на latencyMs
            var begin = line.start - t.offsetMs / 1000 - version.latencyMs / 1000;
            return { take: t, line: line, begin: begin };
        });

        preload(studio, version).then(function (buffers) {
            if (stopped) return;
            var ctx = studio.audio();
            if (ctx.state === 'suspended') ctx.resume();
            var wait = Math.max(0, startAtLocal - Date.now());
            timer = setTimeout(function () {
                if (stopped) return;
                var elapsed = Math.max(0, (Date.now() - startAtLocal) / 1000);   // подключились позже — догоняем
                player.seek(elapsed);
                player.play();
                var base = ctx.currentTime;
                spans.forEach(function (s, i) {
                    var at = s.begin - elapsed;
                    sources.push(VLEffects.play(ctx, buffers[i], s.take.effect, base + Math.max(0, at), null, Math.max(0, -at)));
                });
            }, wait);
        });

        return {
            stop: function () {
                stopped = true;
                clearTimeout(timer);
                sources.forEach(function (s) { s.stop(); });
                player.pause();
            },
            /** Звучит ли в момент t дубль этой версии — тогда оригинал приглушается. */
            activeAt: function (t) {
                return spans.some(function (s) { return t >= s.line.start && t < s.line.end; });
            }
        };
    }

    window.VLPlayback = { play: play, preload: preload };
})();
