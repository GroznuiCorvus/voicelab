/*
 * VoiceLab — шумоподавление между фразами (noise gate) на Web Audio API (день 15).
 *   var gate = VLNoiseGate(audioContext, -50);   source.connect(gate.input);   gate.output.connect(…);
 * Пока звук тише порога (дБ от полной шкалы), выход заглушается: в паузах между словами не слышно шума комнаты.
 * Открывается быстро (10 мс), закрывается плавно (80 мс) и не раньше чем через 150 мс тишины — концы слов не обрезаются.
 */
(function () {
    'use strict';

    var ATTACK = 0.01, RELEASE = 0.08, HOLD_MS = 150;

    window.VLNoiseGate = function (ctx, thresholdDb) {
        var input = ctx.createGain();
        var gain = ctx.createGain();
        var analyser = ctx.createAnalyser();
        analyser.fftSize = 512;
        input.connect(analyser);
        input.connect(gain);
        var buf = new Float32Array(analyser.fftSize);
        var threshold = thresholdDb, enabled = true, open = true, lastLoud = 0, timer;

        function check() {
            analyser.getFloatTimeDomainData(buf);
            var sum = 0;
            for (var i = 0; i < buf.length; i++) sum += buf[i] * buf[i];
            var db = 20 * Math.log10(Math.sqrt(sum / buf.length) || 1e-8);
            var now = performance.now();
            if (db >= threshold) lastLoud = now;
            var shouldOpen = !enabled || now - lastLoud < HOLD_MS;
            if (shouldOpen !== open) {
                open = shouldOpen;
                gain.gain.setTargetAtTime(open ? 1 : 0, ctx.currentTime, open ? ATTACK : RELEASE);
            }
        }
        timer = setInterval(check, 10);   // таймер, а не кадры экрана: работает и в фоновой вкладке

        return {
            input: input,
            output: gain,
            setEnabled: function (on) { enabled = on; },
            setThreshold: function (db) { threshold = db; },
            isOpen: function () { return open; },
            stop: function () { clearInterval(timer); }
        };
    };
})();
