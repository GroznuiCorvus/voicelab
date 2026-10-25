/*
 * VoiceLab — панель «Сохранить файлом» на странице итогов (день 19).
 * Кнопка формата: сведение (export.js) → кодирование WAV или MP3 в Web Worker или запись видео WebM → загрузка на сервер
 * (POST /api/exports) — с общей полосой прогресса. Готовый файл появляется в списке со ссылками «Смотреть» и «Скачать».
 * Что сводить, берётся из страницы (#export-data): общая озвучка «По ролям» или своя версия в параллельном режиме.
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-export]');
    if (!root) return;
    var $ = function (sel) { return root.querySelector(sel); };
    var ctx = root.getAttribute('data-ctx') || '';
    var roundId = root.getAttribute('data-round');
    var version = JSON.parse(document.getElementById('export-data').textContent);
    var bar = $('[data-export-progress] span'), status = $('[data-export-status]'), box = $('[data-export-progress]');
    var buttons = root.querySelectorAll('[data-format]');
    var script = null, mixed = null;

    function show(fraction, text) {
        box.hidden = false;
        bar.style.width = Math.round(fraction * 100) + '%';
        if (text) status.textContent = text;
    }

    function busy(on) {
        Array.prototype.forEach.call(buttons, function (b) { b.disabled = on || b.hasAttribute('data-never'); });
        root.setAttribute('aria-busy', String(on));
    }

    function loadScript() {
        if (script) return Promise.resolve(script);
        return fetch(ctx + '/api/packs/' + root.getAttribute('data-pack') + '/script', { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
            .then(function (r) { if (!r.ok) throw new Error('сценарий ' + r.status); return r.json(); })
            .then(function (s) { script = s; return s; });
    }

    /** Сведение одно на все форматы: второй файл сохраняется без повторного сведения. */
    function getMix() {
        if (mixed) return Promise.resolve(mixed);
        return loadScript().then(function (s) {
            version.takes.forEach(function (t) { if (t.url.charAt(0) === '/' && t.url.indexOf(ctx + '/') !== 0) t.url = ctx + t.url; });
            return VLExport.mix({ script: s, version: version, onProgress: function (f, text) { show(f * 0.3, text); } });
        }).then(function (b) { mixed = b; return b; });
    }

    function run(format) {
        busy(true);
        var started = performance.now();
        getMix().then(function (buffer) {
            if (format === 'WEBM') {
                return VLExport.video({ src: script.video, clipStart: script.clipStart, clipEnd: script.clipEnd, buffer: buffer,
                    onProgress: function (f, text) { show(0.3 + f * 0.55, text); } });
            }
            return VLExport.encode(buffer, format, function (f) { show(0.3 + f * 0.55, 'Кодирование ' + format + ': ' + Math.round(f * 100) + ' %'); });
        }).then(function (blob) {
            show(0.85, 'Загрузка на сервер…');
            return VLExport.upload(ctx, roundId, format, blob, mixed.duration * 1000, function (f) { show(0.85 + f * 0.15); })
                .then(function (res) { res.blob = blob; return res; });
        }).then(function (res) {
            show(1, format + ' сохранён: ' + res.export.sizeText + ' за ' + ((performance.now() - started) / 1000).toFixed(1).replace('.', ',') + ' с');
            $('[data-export-count]').textContent = res.count;
            add(res.export);
        }).catch(function (err) {
            show(0, 'Не сохранено: ' + err.message);
        }).then(function () { busy(false); });
    }

    function add(e) {
        var list = $('[data-export-list]');
        var li = document.createElement('li');
        li.innerHTML = '<span class="pill"></span><span class="grow"><b></b><small></small></span>'
            + '<a class="btn btn-sm" data-open>Смотреть</a><a class="btn btn-sm" data-download>Скачать</a>';
        li.querySelector('.pill').textContent = e.format === 'WEBM' ? 'Видео' : e.format;
        li.querySelector('b').textContent = e.pack;
        li.querySelector('small').textContent = e.sizeText + ' · только что';
        li.querySelector('[data-open]').href = e.replay;
        li.querySelector('[data-download]').href = e.download;
        list.prepend(li);
        list.hidden = false;
        var empty = $('[data-export-empty]');
        if (empty) empty.hidden = true;
    }

    Array.prototype.forEach.call(buttons, function (b) {
        b.addEventListener('click', function () { run(b.getAttribute('data-format')); });
    });
})();
