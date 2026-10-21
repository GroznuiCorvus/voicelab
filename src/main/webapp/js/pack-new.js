/*
 * VoiceLab — мастер создания пака (день 11).
 *  - загрузка видео, превью-кадра и фоновой дорожки в /upload с полосой прогресса (размер и тип проверяются и здесь, и на сервере);
 *  - обрезка: ползунки и поля «начало / конец», кнопки «с этого кадра», видео крутится только внутри фрагмента;
 *  - превью-кадр: текущий кадр видео рисуется на canvas и загружается как JPEG;
 *  - шаги мастера отмечаются выполненными по мере заполнения.
 */
(function () {
    'use strict';

    var form = document.querySelector('[data-pack-form]');
    if (!form) return;
    var ctx = form.getAttribute('data-ctx') || '';

    var MAX_CLIP = 120, MIN_CLIP = 5;
    var LIMITS = {
        video: { bytes: 100 * 1024 * 1024, ext: ['mp4', 'webm'], text: 'MP4 или WebM, не больше 100 МБ' },
        poster: { bytes: 5 * 1024 * 1024, ext: ['png', 'jpg'], text: 'PNG или JPEG, не больше 5 МБ' },
        audio: { bytes: 20 * 1024 * 1024, ext: ['mp3', 'wav'], text: 'MP3 или WAV, не больше 20 МБ' }
    };

    var $ = function (sel) { return form.querySelector(sel); };
    var video = $('[data-video]');
    var preview = $('[data-clip-preview]');
    var thumb = $('[data-youtube-thumb]');
    var timeline = $('[data-timeline]');
    var range = $('[data-timeline-range]');
    var head = $('[data-timeline-head]');
    var startInput = $('[data-clip="start"]'), endInput = $('[data-clip="end"]');
    var startSlider = $('[data-slider="start"]'), endSlider = $('[data-slider="end"]');
    var lengthText = $('[data-clip-length]');
    var hidden = { video: $('[data-video-url]'), poster: $('[data-poster-url]'), audio: $('[data-background-url]') };
    var posterPreview = $('[data-poster-preview]');
    var posterTake = $('[data-poster-take]');
    var duration = 0;

    function source() { return form.querySelector('[data-source]:checked').value; }

    function fmt(sec) {
        var m = Math.floor(sec / 60), s = sec - m * 60;
        return m + ':' + (s < 10 ? '0' : '') + s.toFixed(1);
    }

    function megabytes(bytes) { return (bytes / 1024 / 1024).toFixed(1).replace('.', ',') + ' МБ'; }

    // ======================== Источник видео ========================

    function showSource() {
        var src = source();
        form.querySelectorAll('[data-for-source]').forEach(function (el) {
            el.hidden = el.getAttribute('data-for-source') !== src;
        });
        var local = src === 'LOCAL';
        video.hidden = !local;
        thumb.hidden = local;
        preview.hidden = local ? !hidden.video.value : thumb.hidden || !thumb.getAttribute('src');
        [startSlider, endSlider, form.querySelector('[data-mark="start"]'), form.querySelector('[data-mark="end"]')]
            .forEach(function (el) { el.hidden = !local || !duration; });
        timeline.hidden = !local || !duration;
        if (!local) youtubePreview();
        update();
    }

    function youtubeId(url) {
        var m = /(?:youtube\.com\/(?:watch\?(?:.*&)?v=|embed\/|shorts\/)|youtu\.be\/)([A-Za-z0-9_-]{11})/.exec(url || '');
        return m ? m[1] : null;
    }

    function youtubePreview() {
        var id = youtubeId($('[data-youtube]').value);
        if (id) thumb.src = 'https://i.ytimg.com/vi/' + id + '/hqdefault.jpg';
        else thumb.removeAttribute('src');
        preview.hidden = !id;
        thumb.hidden = !id;
    }

    form.querySelectorAll('[data-source]').forEach(function (r) { r.addEventListener('change', showSource); });
    $('[data-youtube]').addEventListener('input', function () { youtubePreview(); update(); });

    // ======================== Загрузка файлов ========================

    function status(kind, text, isError) {
        var el = form.querySelector('[data-status="' + kind + '"]');
        el.textContent = text;
        el.classList.toggle('is-error', !!isError);
    }

    /** Отправляет файл в /upload; onDone получает адрес /media/... */
    function upload(kind, file, name, onDone) {
        var limit = LIMITS[kind];
        var ext = (name.split('.').pop() || '').toLowerCase().replace('jpeg', 'jpg');
        if (limit.ext.indexOf(ext) < 0) { status(kind, 'Нужен файл ' + limit.text, true); return; }
        if (file.size > limit.bytes) { status(kind, 'Файл ' + megabytes(file.size) + ' — больше предела: ' + limit.text, true); return; }

        var bar = form.querySelector('[data-progress="' + kind + '"]');
        var data = new FormData();
        data.append('file', file, name);
        var xhr = new XMLHttpRequest();
        xhr.open('POST', ctx + '/upload?kind=' + (kind === 'audio' ? 'audio' : kind));
        xhr.setRequestHeader('Accept', 'application/json');
        if (bar) { bar.hidden = false; bar.firstElementChild.style.width = '0'; }
        status(kind, 'Загрузка…');
        xhr.upload.onprogress = function (e) {
            if (bar && e.lengthComputable) {
                bar.firstElementChild.style.width = Math.round(e.loaded / e.total * 100) + '%';
                status(kind, 'Загрузка… ' + Math.round(e.loaded / e.total * 100) + '%');
            }
        };
        xhr.onload = function () {
            var reply = {};
            try { reply = JSON.parse(xhr.responseText); } catch (err) { /* не JSON — например, вход истёк */ }
            if (xhr.status === 201 && reply.url) {
                hidden[kind].value = reply.url;
                status(kind, 'Загружено: ' + name + ', ' + megabytes(reply.size));
                onDone(reply.url);
            } else {
                status(kind, reply.error || 'Не удалось загрузить файл (код ' + xhr.status + ')', true);
            }
            if (bar) bar.hidden = true;
            update();
        };
        xhr.onerror = function () { status(kind, 'Связь с сервером прервалась, попробуйте ещё раз', true); if (bar) bar.hidden = true; };
        xhr.send(data);
    }

    form.querySelectorAll('[data-upload]').forEach(function (input) {
        input.addEventListener('change', function () {
            var file = input.files[0];
            if (!file) return;
            var kind = input.getAttribute('data-upload');
            form.querySelector('[data-file-name="' + kind + '"]').textContent = file.name;
            upload(kind, file, file.name, function (url) {
                if (kind === 'video') {
                    hidden.poster.value = '';
                    posterPreview.hidden = true;
                    video.src = ctx + url;
                    preview.hidden = false;
                }
            });
        });
    });

    // ======================== Обрезка фрагмента ========================

    video.addEventListener('loadedmetadata', function () {
        duration = Math.floor(video.duration * 10) / 10;
        [startSlider, endSlider].forEach(function (s) { s.max = duration; });
        var start = Math.min(num(startInput), duration - MIN_CLIP);
        setClip(Math.max(0, start), Math.min(duration, Math.max(num(endInput), start + MIN_CLIP), start + MAX_CLIP), null);
        posterTake.disabled = false;
        showSource();
    });

    function num(input) { var v = parseFloat(String(input.value).replace(',', '.')); return isNaN(v) ? 0 : v; }

    /** Ставит начало и конец, соблюдая пределы: от 5 с до 2 мин и не дальше конца видео. moved — что двигал игрок. */
    function setClip(start, end, moved) {
        var max = duration || Infinity;
        start = Math.max(0, Math.min(start, max));
        end = Math.max(0, Math.min(end, max));
        if (moved === 'start') {
            if (end - start > MAX_CLIP) end = start + MAX_CLIP;
            if (end - start < MIN_CLIP) end = Math.min(max, start + MIN_CLIP);
            if (end - start < MIN_CLIP) start = Math.max(0, end - MIN_CLIP);
        } else if (moved === 'end') {
            if (end - start > MAX_CLIP) start = end - MAX_CLIP;
            if (end - start < MIN_CLIP) start = Math.max(0, end - MIN_CLIP);
            if (end - start < MIN_CLIP) end = Math.min(max, start + MIN_CLIP);
        }
        startInput.value = startSlider.value = (Math.round(start * 10) / 10).toFixed(1);
        endInput.value = endSlider.value = (Math.round(end * 10) / 10).toFixed(1);
        update();
    }

    startSlider.addEventListener('input', function () { setClip(num(startSlider), num(endInput), 'start'); video.currentTime = num(startInput); });
    endSlider.addEventListener('input', function () { setClip(num(startInput), num(endSlider), 'end'); video.currentTime = num(endInput); });
    startInput.addEventListener('change', function () { setClip(num(startInput), num(endInput), 'start'); });
    endInput.addEventListener('change', function () { setClip(num(startInput), num(endInput), 'end'); });
    form.querySelector('[data-mark="start"]').addEventListener('click', function () { setClip(video.currentTime, num(endInput), 'start'); });
    form.querySelector('[data-mark="end"]').addEventListener('click', function () { setClip(num(startInput), video.currentTime, 'end'); });

    // Видео играет только внутри фрагмента: дошло до конца — снова с начала
    video.addEventListener('play', function () {
        if (video.currentTime < num(startInput) || video.currentTime >= num(endInput)) video.currentTime = num(startInput);
    });
    video.addEventListener('timeupdate', function () {
        if (!video.paused && video.currentTime >= num(endInput)) video.currentTime = num(startInput);
        if (duration) head.style.left = (video.currentTime / duration * 100) + '%';
    });

    // ======================== Превью-кадр ========================

    function takePoster(onDone) {
        var canvas = form.querySelector('[data-poster-canvas]');
        var w = Math.min(1280, video.videoWidth), h = Math.round(video.videoHeight * w / video.videoWidth);
        canvas.width = w;
        canvas.height = h;
        canvas.getContext('2d').drawImage(video, 0, 0, w, h);
        canvas.toBlob(function (blob) {
            upload('poster', blob, 'poster.jpg', function (url) {
                posterPreview.src = ctx + url;
                posterPreview.hidden = false;
                if (onDone) onDone();
            });
        }, 'image/jpeg', 0.86);
    }

    posterTake.addEventListener('click', function () { takePoster(); });

    // Кадр не выбран — берём текущий автоматически перед отправкой
    form.addEventListener('submit', function (e) {
        if (source() === 'LOCAL' && hidden.video.value && !hidden.poster.value && video.readyState >= 2) {
            e.preventDefault();
            takePoster(function () { form.submit(); });
        }
    });

    // ======================== Шаги мастера и длина фрагмента ========================

    function update() {
        var local = source() === 'LOCAL';
        var start = num(startInput), end = num(endInput), len = end - start;
        var clipOk = len >= MIN_CLIP && len <= MAX_CLIP && start >= 0;
        lengthText.textContent = clipOk
            ? 'Фрагмент ' + fmt(start) + ' — ' + fmt(end) + ', длина ' + len.toFixed(1).replace('.', ',') + ' с'
            : 'Фрагмент должен длиться от ' + MIN_CLIP + ' секунд до 2 минут';
        lengthText.classList.toggle('is-error', !clipOk);
        if (duration) {
            range.style.left = (start / duration * 100) + '%';
            range.style.width = (len / duration * 100) + '%';
        }
        var done = {
            source: local ? !!hidden.video.value : !!youtubeId($('[data-youtube]').value),
            clip: clipOk,
            extras: local ? !!hidden.poster.value : true,
            details: !!$('#title').value.trim() && !!$('#film').value.trim()
        };
        var current = null;
        document.querySelectorAll('[data-stepper] [data-step]').forEach(function (li) {
            var key = li.getAttribute('data-step');
            li.classList.toggle('is-done', done[key]);
            li.removeAttribute('aria-current');
            if (!done[key] && !current) { current = li; li.setAttribute('aria-current', 'step'); }
        });
    }

    $('#title').addEventListener('input', update);
    $('#film').addEventListener('input', update);
    document.querySelectorAll('[data-stepper] [data-step]').forEach(function (li) {
        li.addEventListener('click', function () {
            document.getElementById('step-' + li.getAttribute('data-step')).scrollIntoView({ behavior: 'smooth', block: 'start' });
        });
    });

    // После ошибки сервера видео уже загружено — показываем его снова
    if (hidden.video.value) {
        video.src = ctx + hidden.video.value;
        status('video', 'Видео загружено');
    }
    if (hidden.poster.value) status('poster', 'Кадр выбран');
    showSource();
})();
