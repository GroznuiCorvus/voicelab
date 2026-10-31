/*
 * VoiceLab — звуковая волна и автопоиск речи для редактора разметки (день 12).
 *  VLWave.load(url, from, to)        — скачивает видео, расшифровывает звук (Web Audio API, decodeAudioData)
 *                                      и вырезает фрагмент пака; результат: { samples, sampleRate, windows }
 *  VLWave.draw(canvas, wave, color)  — рисует волну: для каждого пикселя — размах от минимума до максимума
 *  VLWave.detect(wave, thresholdDb)  — участки громче порога (окна по 50 мс) длиной от 0,4 с — кандидаты в реплики
 *  VLWave.wav16k(wave)               — фрагмент в WAV моно 16 кГц для распознавания речи на сервере (whisper.cpp)
 */
(function () {
    'use strict';

    var WINDOW_SEC = 0.05;      // громкость считается окнами по 50 мс
    var MIN_SPEECH_SEC = 0.4;   // короче — скорее шум, чем реплика
    var MAX_GAP_SEC = 0.25;     // паузы короче — внутри одной реплики (вдох между словами)

    function load(url, from, to) {
        return fetch(url, { credentials: 'same-origin' })
            .then(function (r) { if (!r.ok) throw new Error('Видео не загрузилось (код ' + r.status + ')'); return r.arrayBuffer(); })
            .then(function (data) {
                var Ctx = window.AudioContext || window.webkitAudioContext;
                var audio = new Ctx();
                // decodeAudioData расшифровывает звуковую дорожку MP4/WebM целиком
                return audio.decodeAudioData(data).then(function (buffer) {
                    audio.close();
                    return buffer;
                });
            })
            .then(function (buffer) {
                var rate = buffer.sampleRate;
                var a = Math.max(0, Math.floor(from * rate)), b = Math.min(buffer.length, Math.ceil(to * rate));
                // Каналы складываются в один (моно): волна и громкость — для всего звука
                var samples = new Float32Array(Math.max(0, b - a));
                for (var ch = 0; ch < buffer.numberOfChannels; ch++) {
                    var data = buffer.getChannelData(ch);
                    for (var i = a; i < b; i++) samples[i - a] += data[i] / buffer.numberOfChannels;
                }
                return { samples: samples, sampleRate: rate, windows: rms(samples, rate) };
            });
    }

    /** Среднеквадратичная громкость каждого окна 50 мс. */
    function rms(samples, rate) {
        var size = Math.max(1, Math.round(rate * WINDOW_SEC));
        var out = new Float32Array(Math.ceil(samples.length / size));
        for (var w = 0; w < out.length; w++) {
            var sum = 0, n = 0;
            for (var i = w * size; i < Math.min(samples.length, (w + 1) * size); i++) { sum += samples[i] * samples[i]; n++; }
            out[w] = n ? Math.sqrt(sum / n) : 0;
        }
        return out;
    }

    /**
     * Участки речи: окна, громкость которых не ниже порога (в дБ от самого громкого окна фрагмента),
     * паузы короче 0,25 с склеиваются, участки короче 0,4 с отбрасываются.
     * @return [{start, end}] в секундах от начала фрагмента
     */
    function detect(wave, thresholdDb) {
        var windows = wave.windows, max = 0;
        for (var i = 0; i < windows.length; i++) if (windows[i] > max) max = windows[i];
        if (!max) return [];
        var limit = max * Math.pow(10, thresholdDb / 20);
        var found = [], start = -1, lastLoud = -1;
        for (var w = 0; w <= windows.length; w++) {
            var loud = w < windows.length && windows[w] >= limit;
            if (loud) {
                if (start < 0) start = w;
                else if ((w - lastLoud - 1) * WINDOW_SEC > MAX_GAP_SEC) {
                    push(found, start, lastLoud);
                    start = w;
                }
                lastLoud = w;
            } else if (start >= 0 && ((w - lastLoud) * WINDOW_SEC > MAX_GAP_SEC || w === windows.length)) {
                push(found, start, lastLoud);
                start = -1;
            }
        }
        return found;
    }

    function push(list, first, last) {
        var start = Math.round(first * WINDOW_SEC * 10) / 10, end = Math.round((last + 1) * WINDOW_SEC * 10) / 10;
        if (end - start >= MIN_SPEECH_SEC) list.push({ start: start, end: end });
    }

    /** Волна во всю ширину canvas с учётом плотности пикселей экрана. */
    function draw(canvas, wave, color) {
        var ratio = window.devicePixelRatio || 1;
        var w = canvas.clientWidth, h = canvas.clientHeight;
        canvas.width = Math.round(w * ratio);
        canvas.height = Math.round(h * ratio);
        var g = canvas.getContext('2d');
        g.setTransform(ratio, 0, 0, ratio, 0, 0);
        g.clearRect(0, 0, w, h);
        if (!wave || !wave.samples.length) return;
        var s = wave.samples, step = s.length / w, mid = h / 2, peak = 0;
        for (var k = 0; k < s.length; k += 64) peak = Math.max(peak, Math.abs(s[k]));
        var scale = peak ? (h / 2 - 2) / peak : 1;   // тихий ролик растягиваем по высоте
        g.fillStyle = color;
        for (var x = 0; x < w; x++) {
            var min = 0, max = 0;
            for (var i = Math.floor(x * step); i < Math.min(s.length, Math.floor((x + 1) * step)); i++) {
                if (s[i] < min) min = s[i];
                if (s[i] > max) max = s[i];
            }
            g.fillRect(x, mid - max * scale, 1, Math.max(1, (max - min) * scale));
        }
    }

    /**
     * Звук фрагмента для распознавания речи на сервере (после плана, 31.10.2026): моно 16 кГц, PCM 16 бит, WAV —
     * этот формат принимает whisper.cpp. Пересэмплирует OfflineAudioContext; 2 минуты — около 3,8 МБ.
     * @param {{samples: Float32Array, sampleRate: number}} wave результат VLWave.load
     * @returns {Promise<Blob>} файл WAV
     */
    function wav16k(wave) {
        var rate = 16000;
        var src = new AudioBuffer({ length: wave.samples.length, numberOfChannels: 1, sampleRate: wave.sampleRate });
        src.copyToChannel(wave.samples, 0);
        var off = new OfflineAudioContext(1, Math.ceil(wave.samples.length / wave.sampleRate * rate), rate);
        var node = off.createBufferSource();
        node.buffer = src;
        node.connect(off.destination);
        node.start();
        return off.startRendering().then(function (r) {
            var d = r.getChannelData(0), out = new DataView(new ArrayBuffer(44 + d.length * 2));
            var text = function (at, s) { for (var i = 0; i < s.length; i++) out.setUint8(at + i, s.charCodeAt(i)); };
            text(0, 'RIFF'); out.setUint32(4, 36 + d.length * 2, true); text(8, 'WAVE'); text(12, 'fmt ');
            out.setUint32(16, 16, true); out.setUint16(20, 1, true); out.setUint16(22, 1, true);
            out.setUint32(24, rate, true); out.setUint32(28, rate * 2, true); out.setUint16(32, 2, true); out.setUint16(34, 16, true);
            text(36, 'data'); out.setUint32(40, d.length * 2, true);
            for (var i = 0; i < d.length; i++) out.setInt16(44 + i * 2, Math.max(-1, Math.min(1, d[i])) * 32767, true);
            return new Blob([out.buffer], { type: 'audio/wav' });
        });
    }

    window.VLWave = { load: load, detect: detect, draw: draw, wav16k: wav16k, WINDOW_SEC: WINDOW_SEC, MIN_SPEECH_SEC: MIN_SPEECH_SEC };
})();
