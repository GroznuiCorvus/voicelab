/*
 * VoiceLab — кодирование сведённой озвучки в отдельном потоке (день 19), чтобы страница не зависала.
 * Вход:  { format: 'WAV' | 'MP3', sampleRate, channels: [Float32Array, …], kbps: 192 }
 * Выход: { progress: 0..1 } по ходу работы, в конце { blob } или { error }.
 *   WAV — PCM 16 бит, каналы чередуются (L R L R …), заголовок RIFF 44 байта;
 *   MP3 — библиотека lamejs (порт LAME на JavaScript, лицензия LGPL), постоянный битрейт kbps, кадр — 1152 отсчёта.
 */
'use strict';

self.onmessage = function (e) {
    try {
        var job = e.data;
        var blob = job.format === 'MP3' ? mp3(job) : wav(job);
        self.postMessage({ progress: 1 });
        self.postMessage({ blob: blob });
    } catch (err) {
        self.postMessage({ error: String(err && err.message || err) });
    }
};

/** Отсчёт −1…1 → целое 16 бит; выход за пределы срезается. */
function pcm16(x) {
    var s = x < -1 ? -1 : x > 1 ? 1 : x;
    return s < 0 ? s * 0x8000 : s * 0x7FFF;
}

// ===== WAV =====
function wav(job) {
    var ch = job.channels, n = ch[0].length, count = ch.length;
    var data = n * count * 2;
    var buf = new ArrayBuffer(44 + data), v = new DataView(buf);
    var text = function (at, s) { for (var i = 0; i < s.length; i++) v.setUint8(at + i, s.charCodeAt(i)); };
    text(0, 'RIFF'); v.setUint32(4, 36 + data, true); text(8, 'WAVE');
    text(12, 'fmt '); v.setUint32(16, 16, true); v.setUint16(20, 1, true);          // PCM
    v.setUint16(22, count, true); v.setUint32(24, job.sampleRate, true);
    v.setUint32(28, job.sampleRate * count * 2, true); v.setUint16(32, count * 2, true); v.setUint16(34, 16, true);
    text(36, 'data'); v.setUint32(40, data, true);
    var at = 44, step = Math.max(1, Math.floor(n / 20));
    for (var i = 0; i < n; i++) {
        for (var c = 0; c < count; c++, at += 2) v.setInt16(at, pcm16(ch[c][i]), true);
        if (i % step === 0) self.postMessage({ progress: i / n });
    }
    return new Blob([buf], { type: 'audio/wav' });
}

// ===== MP3 =====
function mp3(job) {
    if (typeof lamejs === 'undefined') importScripts('../../lib/lame.min.js');
    var left = job.channels[0], right = job.channels[1] || job.channels[0];
    var enc = new lamejs.Mp3Encoder(2, job.sampleRate, job.kbps || 192);
    var FRAME = 1152, n = left.length, parts = [];
    var l = new Int16Array(FRAME), r = new Int16Array(FRAME);
    for (var i = 0, k = 0; i < n; i += FRAME, k++) {
        var size = Math.min(FRAME, n - i);
        for (var j = 0; j < size; j++) { l[j] = pcm16(left[i + j]); r[j] = pcm16(right[i + j]); }
        var out = enc.encodeBuffer(size === FRAME ? l : l.subarray(0, size), size === FRAME ? r : r.subarray(0, size));
        if (out.length) parts.push(new Uint8Array(out));
        if (k % 50 === 0) self.postMessage({ progress: i / n });
    }
    var end = enc.flush();
    if (end.length) parts.push(new Uint8Array(end));
    return new Blob(parts, { type: 'audio/mpeg' });
}
