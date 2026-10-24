/*
 * VoiceLab — запись голоса в студии (день 15).
 *   var rec = VLRecorder({ onLevel: fn(db, peak) });
 *   rec.open(deviceId) → Promise;  rec.devices() → Promise<[{deviceId,label}]>;
 *   rec.start();  rec.stop() → Promise<{ blob, durationMs, peak }>
 * Микрофон открывается с эхоподавлением, шумоподавлением и автоусилением браузера; дальше звук проходит
 * через noise gate (noise-gate.js) и записывается MediaRecorder в WebM / Opus.
 * Индикатор уровня — громкость в дБ; по самому громкому месту дубля студия подсказывает «Слишком тихо» или «Перегруз».
 */
(function () {
    'use strict';

    var GATE_DB = -50;

    window.VLRecorder = function (opt) {
        var ctx = null, stream = null, source = null, gate = null, analyser = null, dest = null;
        var media = null, chunks = [], startedAt = 0, peak = 0, raf = 0;
        var buf = null;

        function meter() {
            analyser.getFloatTimeDomainData(buf);
            var sum = 0, max = 0;
            for (var i = 0; i < buf.length; i++) {
                var v = Math.abs(buf[i]);
                sum += v * v;
                if (v > max) max = v;
            }
            if (media && media.state === 'recording' && max > peak) peak = max;
            if (opt.onLevel) opt.onLevel(20 * Math.log10(Math.sqrt(sum / buf.length) || 1e-8), max);
            raf = requestAnimationFrame(meter);
        }

        function close() {
            cancelAnimationFrame(raf);
            if (gate) gate.stop();
            if (stream) stream.getTracks().forEach(function (t) { t.stop(); });
            if (ctx) ctx.close();
            ctx = stream = null;
        }

        return {
            /** Открыть микрофон (повторный вызов с другим deviceId переключает микрофон). */
            open: function (deviceId) {
                close();
                return navigator.mediaDevices.getUserMedia({
                    audio: {
                        deviceId: deviceId ? { exact: deviceId } : undefined,
                        echoCancellation: true, noiseSuppression: true, autoGainControl: true
                    }
                }).then(function (s) {
                    stream = s;
                    ctx = new (window.AudioContext || window.webkitAudioContext)();
                    source = ctx.createMediaStreamSource(s);
                    analyser = ctx.createAnalyser();
                    analyser.fftSize = 1024;
                    buf = new Float32Array(analyser.fftSize);
                    gate = VLNoiseGate(ctx, GATE_DB);
                    dest = ctx.createMediaStreamDestination();
                    source.connect(analyser);
                    source.connect(gate.input);
                    gate.output.connect(dest);
                    meter();
                    return s;
                });
            },
            isOpen: function () { return !!stream; },
            /** Звук микрофона после noise gate — для самопрослушивания с эффектом (день 16). */
            output: function () { return gate ? gate.output : null; },
            context: function () { return ctx; },
            stream: function () { return stream; },
            setGate: function (on) { if (gate) gate.setEnabled(on); },
            devices: function () {
                return navigator.mediaDevices.enumerateDevices().then(function (list) {
                    return list.filter(function (d) { return d.kind === 'audioinput'; });
                });
            },
            start: function () {
                chunks = [];
                peak = 0;
                var type = MediaRecorder.isTypeSupported('audio/webm;codecs=opus') ? 'audio/webm;codecs=opus' : 'audio/webm';
                media = new MediaRecorder(dest.stream, { mimeType: type, audioBitsPerSecond: 64000 });
                media.ondataavailable = function (e) { if (e.data.size) chunks.push(e.data); };
                media.start();
                startedAt = performance.now();
            },
            stop: function () {
                return new Promise(function (resolve) {
                    media.onstop = function () {
                        resolve({ blob: new Blob(chunks, { type: 'audio/webm' }), durationMs: Math.round(performance.now() - startedAt), peak: peak });
                    };
                    media.stop();
                });
            },
            recording: function () { return !!media && media.state === 'recording'; },
            close: close
        };
    };

    /** Подсказка по самому громкому месту дубля. */
    window.VLRecorder.hint = function (peak) {
        if (peak >= 0.99) return { level: 'bad', text: 'Перегруз: отодвиньтесь от микрофона или говорите тише' };
        if (peak < 0.02) return { level: 'bad', text: 'Слишком тихо: придвиньтесь к микрофону или проверьте, тот ли выбран' };
        return { level: 'ok', text: 'Громкость в порядке' };
    };
})();
