/*
 * VoiceLab — сведение и экспорт озвучки (день 19). Всё считается в браузере, на сервер уходит готовый файл.
 *   VLExport.mix({ script, version, onProgress }) → Promise<AudioBuffer>
 *       Сцена пака и дубли через OfflineAudioContext: оригинальный звук своего клипа (приглушается на репликах игроков
 *       до 10 %) или фоновая дорожка без голосов (звучит на репликах вместо оригинала) — как в студии (player.js);
 *       дубли ставятся с учётом смещения начала записи и задержки микрофона автора, с эффектом (тот же effects.js),
 *       громкость дублей выравнивается, общий звук проходит лёгкий компрессор и нормализуется до −1 дБ.
 *       У пака с YouTube оригинальный звук недоступен (ограничение YouTube) — в файле только голоса и фоновая дорожка;
 *       страница просмотра /replay включает их поверх ролика.
 *   VLExport.encode(buffer, 'WAV' | 'MP3', onProgress) → Promise<Blob> — в Web Worker (workers/encoder-worker.js)
 *   VLExport.video({ src, clipStart, clipEnd, buffer, subtitles, onProgress }) → Promise<Blob> — видео WebM: кадры клипа
 *       рисуются на canvas, к ним добавляется сведённый звук, запись MediaRecorder идёт в реальном времени (сцена до 2 минут);
 *       subtitles — реплики из VLExport.subtitles(script), рисуются поверх кадра (null — без субтитров)
 *   VLExport.upload(ctx, roundId, format, blob, durationMs, onProgress) → Promise<ответ POST /api/exports>
 * version — { latencyMs, takes: [{ lineId, url, effect, offsetMs, latencyMs }] }, как у просмотра (playback.js).
 */
(function () {
    'use strict';

    var RATE = 48000;
    var DUCK_LEVEL = 0.1;        // оригинал на репликах игрока — как в player.js
    var FADE = 0.25;             // плавное приглушение, с
    var TARGET_RMS = 0.1;        // громкость голоса после выравнивания (≈ −20 дБ)
    var PEAK = 0.89;             // нормализация до −1 дБ
    var base = (document.currentScript && document.currentScript.src.replace(/export\.js.*$/, '')) || 'js/';

    function load(ctx, url) {
        return fetch(url, { credentials: 'same-origin' })
            .then(function (r) { if (!r.ok) throw new Error('файл ' + r.status); return r.arrayBuffer(); })
            .then(function (b) { return ctx.decodeAudioData(b); });
    }

    function lineOf(script, id) {
        return script.lines.filter(function (l) { return l.id === id; })[0];
    }

    /** Реплики с голосами игроков: соседние склеиваются, чтобы громкость не прыгала между ними. */
    function duckSpans(script, version) {
        var spans = version.takes.map(function (t) { var l = lineOf(script, t.lineId); return [l.start, l.end]; })
            .sort(function (a, b) { return a[0] - b[0]; });
        var out = [];
        spans.forEach(function (s) {
            var last = out[out.length - 1];
            if (last && s[0] <= last[1] + 2 * FADE) last[1] = Math.max(last[1], s[1]);
            else out.push([s[0], s[1]]);
        });
        return out;
    }

    /** Громкость оригинала (to=низ) и фоновой дорожки (обратная) на репликах — плавно, как в игре. */
    function automate(param, spans, normal, low) {
        param.setValueAtTime(normal, 0);
        spans.forEach(function (s) {
            param.setValueAtTime(normal, s[0]);
            param.linearRampToValueAtTime(low, s[0] + FADE);
            param.setValueAtTime(low, s[1]);
            param.linearRampToValueAtTime(normal, s[1] + FADE);
        });
    }

    function rms(buffer) {
        var d = buffer.getChannelData(0), sum = 0, n = 0;
        for (var i = 0; i < d.length; i += 4) { if (Math.abs(d[i]) > 0.003) { sum += d[i] * d[i]; n++; } }   // тишину не считаем
        return n ? Math.sqrt(sum / n) : 0;
    }

    // ======================== Сведение ========================

    function mix(opt) {
        var script = opt.script, version = opt.version;
        var progress = opt.onProgress || function () {};
        var length = Math.ceil((script.clipEnd - script.clipStart) * RATE);
        var Offline = window.OfflineAudioContext || window.webkitOfflineAudioContext;
        var off = new Offline(2, length, RATE);
        var own = script.source === 'LOCAL';
        var spans = duckSpans(script, version);
        var done = 0, total = version.takes.length + (own ? 1 : 0) + (script.background ? 1 : 0);
        var step = function (x) { done++; progress(0.6 * done / Math.max(1, total), 'Загрузка звука: ' + done + ' из ' + total); return x; };

        progress(0, 'Загрузка звука…');
        return VLEffects.ready(off).then(function () {
            return Promise.all([
                own ? load(off, script.video).then(step, function () { step(); return null; }) : null,   // нет звуковой дорожки — без оригинала
                script.background ? load(off, script.background).then(step) : null,
                Promise.all(version.takes.map(function (t) { return load(off, t.url).then(step); }))
            ]);
        }).then(function (loaded) {
            var original = loaded[0], background = loaded[1], takes = loaded[2];

            // ===== Мастер: компрессор после всех источников =====
            var comp = off.createDynamicsCompressor();
            comp.threshold.value = -18; comp.knee.value = 12; comp.ratio.value = 3;
            comp.attack.value = 0.005; comp.release.value = 0.2;
            comp.connect(off.destination);

            // ===== Сцена: оригинал своего клипа и/или фоновая дорожка =====
            if (original) {
                var og = off.createGain();
                automate(og.gain, spans, 1, background ? 0 : DUCK_LEVEL);
                var os = off.createBufferSource();
                os.buffer = original;
                os.connect(og); og.connect(comp);
                os.start(0, script.clipStart, script.clipEnd - script.clipStart);
            }
            if (background) {
                // фоновая дорожка звучит там, где оригинал ушёл (как в player.js: bg = 1 − громкость оригинала)
                var bg = off.createGain();
                automate(bg.gain, spans, 0, 1);
                var bs = off.createBufferSource();
                bs.buffer = background;
                bs.connect(bg); bg.connect(comp);
                bs.start(0, script.clipStart, script.clipEnd - script.clipStart);
            }

            // ===== Дубли: место в сцене — как в playback.js, громкость выровнена =====
            version.takes.forEach(function (t, i) {
                var line = lineOf(script, t.lineId);
                var latency = t.latencyMs != null ? t.latencyMs : version.latencyMs;
                var begin = line.start - t.offsetMs / 1000 - latency / 1000;
                var level = rms(takes[i]);
                var gain = off.createGain();
                gain.gain.value = level ? Math.max(0.5, Math.min(3, TARGET_RMS / level)) : 1;
                gain.connect(comp);
                VLEffects.play(off, takes[i], t.effect, Math.max(0, begin), gain, Math.max(0, -begin));
            });

            progress(0.65, 'Сведение…');
            return off.startRendering();
        }).then(function (buffer) {
            normalize(buffer);
            progress(1, 'Сведено');
            return buffer;
        });
    }

    function normalize(buffer) {
        var peak = 0, c, i, d;
        for (c = 0; c < buffer.numberOfChannels; c++) {
            d = buffer.getChannelData(c);
            for (i = 0; i < d.length; i++) { var a = Math.abs(d[i]); if (a > peak) peak = a; }
        }
        if (!peak) return;
        var k = Math.min(4, PEAK / peak);
        for (c = 0; c < buffer.numberOfChannels; c++) {
            d = buffer.getChannelData(c);
            for (i = 0; i < d.length; i++) d[i] *= k;
        }
    }

    // ======================== Кодирование WAV / MP3 ========================

    function encode(buffer, format, onProgress) {
        return new Promise(function (resolve, reject) {
            var worker = new Worker(base + 'workers/encoder-worker.js');
            var channels = [];
            for (var c = 0; c < buffer.numberOfChannels; c++) channels.push(buffer.getChannelData(c).slice());
            worker.onmessage = function (e) {
                if (e.data.progress != null) { if (onProgress) onProgress(e.data.progress); return; }
                worker.terminate();
                if (e.data.error) reject(new Error(e.data.error)); else resolve(e.data.blob);
            };
            worker.onerror = function (e) { worker.terminate(); reject(new Error(e.message || 'ошибка кодирования')); };
            worker.postMessage({ format: format, sampleRate: buffer.sampleRate, channels: channels, kbps: 192 },
                channels.map(function (ch) { return ch.buffer; }));
        });
    }

    // ======================== Субтитры поверх кадра (после плана) ========================

    /**
     * Реплики сценария пака для субтитров: время от начала сцены, имя и цвет персонажа.
     * @param {Object} script ответ /api/packs/{id}/script
     * @returns {Array<{start:number,end:number,name:string,color:string,text:string}>}
     */
    function subtitles(script) {
        var who = {};
        script.characters.forEach(function (c) { who[c.id] = c; });
        return script.lines.filter(function (l) { return l.text && l.text.trim(); }).map(function (l) {
            var c = who[l.character] || {};
            return { start: l.start, end: l.end, name: c.name || '', color: c.color || '#ffffff', text: l.text.trim() };
        });
    }

    /** Текст по словам в строки не шире width. */
    function wrap(g, text, width) {
        var lines = [], line = '';
        text.split(/\s+/).forEach(function (word) {
            var next = line ? line + ' ' + word : word;
            if (line && g.measureText(next).width > width) { lines.push(line); line = word; } else line = next;
        });
        if (line) lines.push(line);
        return lines;
    }

    /**
     * Субтитр реплики, которая звучит в момент t: внизу кадра на тёмной подложке, имя — цветом персонажа.
     * Размер шрифта — от высоты кадра, чтобы на 480p и 720p субтитры выглядели одинаково.
     */
    function drawSubtitle(g, w, h, subs, t) {
        var s = subs.filter(function (x) { return t >= x.start && t < x.end; })[0];
        if (!s) return;
        var size = Math.max(14, Math.round(h * 0.045)), pad = Math.round(size * 0.5), lh = Math.round(size * 1.3);
        g.font = '600 ' + size + 'px Inter, Arial, sans-serif';
        var label = s.name ? s.name + ': ' : '';
        var rows = wrap(g, label + s.text, w * 0.86).slice(0, 3);
        var boxW = Math.min(w * 0.92, Math.max.apply(null, rows.map(function (r) { return g.measureText(r).width; })) + pad * 2);
        var boxH = rows.length * lh + pad, x = (w - boxW) / 2, y = h - boxH - Math.round(h * 0.05);
        g.fillStyle = 'rgba(0, 0, 0, 0.62)';
        g.fillRect(x, y, boxW, boxH);
        g.textBaseline = 'top';
        rows.forEach(function (row, i) {
            var rx = x + pad, ry = y + pad / 2 + i * lh + (lh - size) / 2;
            if (i === 0 && label && row.indexOf(label) === 0) {       // имя персонажа — его цветом
                g.fillStyle = s.color;
                g.fillText(label, rx, ry);
                rx += g.measureText(label).width;
                row = row.slice(label.length);
            }
            g.fillStyle = '#ffffff';
            g.fillText(row, rx, ry);
        });
    }

    // ======================== Видео WebM ========================

    function video(opt) {
        var progress = opt.onProgress || function () {};
        var length = opt.clipEnd - opt.clipStart;
        var v = document.createElement('video');
        v.muted = true; v.playsInline = true; v.preload = 'auto'; v.src = opt.src;
        v.style.cssText = 'position:fixed;left:-10000px;top:0;width:320px';
        document.body.appendChild(v);

        var once = function (el, name) { return new Promise(function (ok, fail) {
            el.addEventListener(name, ok, { once: true });
            el.addEventListener('error', function () { fail(new Error('видео пака не загрузилось')); }, { once: true });
        }); };

        return once(v, 'loadedmetadata').then(function () {
            v.currentTime = opt.clipStart;
            return once(v, 'seeked');
        }).then(function () {
            var scale = Math.min(1, 1280 / v.videoWidth);
            var canvas = document.createElement('canvas');
            canvas.width = Math.round(v.videoWidth * scale / 2) * 2;
            canvas.height = Math.round(v.videoHeight * scale / 2) * 2;
            var g = canvas.getContext('2d');
            g.drawImage(v, 0, 0, canvas.width, canvas.height);

            var audio = new (window.AudioContext || window.webkitAudioContext)({ sampleRate: opt.buffer.sampleRate });
            var dest = audio.createMediaStreamDestination();       // звук идёт только в запись, не в колонки
            var src = audio.createBufferSource();
            src.buffer = opt.buffer;
            src.connect(dest);
            var stream = new MediaStream([canvas.captureStream(30).getVideoTracks()[0], dest.stream.getAudioTracks()[0]]);
            var type = ['video/webm;codecs=vp8,opus', 'video/webm;codecs=vp9,opus', 'video/webm']
                .filter(function (t) { return MediaRecorder.isTypeSupported(t); })[0];
            var rec = new MediaRecorder(stream, { mimeType: type, videoBitsPerSecond: 2500000, audioBitsPerSecond: 160000 });
            var chunks = [];
            rec.ondataavailable = function (e) { if (e.data.size) chunks.push(e.data); };

            return new Promise(function (resolve, reject) {
                var finished = false;
                function finish() {
                    if (finished) return;
                    finished = true;
                    v.pause();
                    rec.stop();
                }
                rec.onstop = function () {
                    try { src.stop(); } catch (e) { /* уже */ }
                    audio.close();
                    v.remove();
                    fixDuration(new Blob(chunks, { type: 'video/webm' }), length * 1000).then(resolve, reject);
                };
                function draw() {
                    if (finished) return;
                    g.drawImage(v, 0, 0, canvas.width, canvas.height);
                    var t = v.currentTime - opt.clipStart;
                    if (opt.subtitles) drawSubtitle(g, canvas.width, canvas.height, opt.subtitles, t);
                    progress(Math.min(1, t / length), 'Запись видео: ' + Math.floor(t) + ' из ' + Math.round(length) + ' с');
                    if (t >= length - 0.02 || v.ended) { finish(); return; }
                    requestAnimationFrame(draw);
                }
                audio.resume().then(function () { return v.play(); }).then(function () {
                    rec.start(1000);
                    src.start(audio.currentTime, Math.max(0, v.currentTime - opt.clipStart));   // звук — с того же места, что видео
                    src.onended = finish;
                    requestAnimationFrame(draw);
                }).catch(reject);
            });
        });
    }

    /**
     * MediaRecorder пишет WebM без длительности: обычные плееры не могут его перематывать.
     * Добавляем в раздел Info элемент Duration (EBML 0x4489, float64 в единицах TimecodeScale — миллисекундах).
     */
    function fixDuration(blob, ms) {
        return blob.arrayBuffer().then(function (ab) {
            var b = new Uint8Array(ab);
            var SEGMENT = 0x18538067, INFO = 0x1549A966, DURATION = 0x4489, CLUSTER = 0x1F43B675;
            var head = element(b, 0);                          // заголовок EBML
            var seg = element(b, head.end);
            if (seg.id !== SEGMENT) return blob;
            for (var pos = seg.data; pos < b.length;) {
                var el = element(b, pos);
                if (el.id === CLUSTER || el.unknown) return blob;
                if (el.id === INFO) {
                    for (var p = el.data; p < el.end;) {
                        var child = element(b, p);
                        if (child.id === DURATION) return blob;  // длительность уже есть
                        p = child.end;
                    }
                    var dur = new Uint8Array(11);
                    dur[0] = 0x44; dur[1] = 0x89; dur[2] = 0x88;
                    new DataView(dur.buffer).setFloat64(3, ms);
                    var info = concat([b.subarray(el.start, el.data - el.sizeLen), vint8(el.end - el.data + 11),
                        b.subarray(el.data, el.end), dur]);
                    var segSize = seg.unknown ? b.subarray(seg.data - seg.sizeLen, seg.data)
                        : vint8(seg.end - seg.data + info.length - (el.end - el.start));
                    return new Blob([b.subarray(0, seg.data - seg.sizeLen), segSize, b.subarray(seg.data, el.start), info,
                        b.subarray(el.end)], { type: 'video/webm' });
                }
                pos = el.end;
            }
            return blob;
        });
    }

    /** Элемент EBML: ID, длина поля размера, начало данных и конец. */
    function element(b, pos) {
        var idLen = vlen(b[pos]), id = 0, i;
        for (i = 0; i < idLen; i++) id = id * 256 + b[pos + i];
        var sizeAt = pos + idLen, sizeLen = vlen(b[sizeAt]);
        var size = b[sizeAt] & (0xFF >> sizeLen), ones = size === (0xFF >> sizeLen);
        for (i = 1; i < sizeLen; i++) { size = size * 256 + b[sizeAt + i]; ones = ones && b[sizeAt + i] === 0xFF; }
        var data = sizeAt + sizeLen;
        return { id: id, start: pos, sizeLen: sizeLen, data: data, unknown: ones, end: ones ? b.length : data + size };
    }

    function vlen(first) {
        for (var n = 1; n <= 8; n++) if (first & (0x100 >> n)) return n;
        return 8;
    }

    /** Размер EBML в 8 байтах — поле не меняет длину, сколько бы ни вырос раздел. */
    function vint8(value) {
        var out = new Uint8Array(8);
        out[0] = 0x01;
        for (var i = 7; i >= 1; i--) { out[i] = value % 256; value = Math.floor(value / 256); }
        return out;
    }

    function concat(parts) {
        var n = parts.reduce(function (s, p) { return s + p.length; }, 0), out = new Uint8Array(n), at = 0;
        parts.forEach(function (p) { out.set(p, at); at += p.length; });
        return out;
    }

    // ======================== Загрузка на сервер ========================

    function upload(ctx, roundId, format, blob, durationMs, onProgress) {
        return new Promise(function (resolve, reject) {
            var form = new FormData();
            form.append('roundId', roundId);
            form.append('format', format);
            form.append('durationMs', Math.round(durationMs));
            form.append('file', blob, 'dub.' + format.toLowerCase());
            var xhr = new XMLHttpRequest();
            xhr.open('POST', ctx + '/api/exports');
            xhr.responseType = 'json';
            xhr.upload.onprogress = function (e) { if (e.lengthComputable && onProgress) onProgress(e.loaded / e.total); };
            xhr.onload = function () {
                var body = xhr.response || {};
                if (xhr.status === 201) resolve(body); else reject(new Error(body.error || 'сервер ответил ' + xhr.status));
            };
            xhr.onerror = function () { reject(new Error('нет связи с сервером')); };
            xhr.send(form);
        });
    }

    window.VLExport = { mix: mix, encode: encode, video: video, upload: upload, fixDuration: fixDuration, duckSpans: duckSpans,
        subtitles: subtitles, drawSubtitle: drawSubtitle };
})();
