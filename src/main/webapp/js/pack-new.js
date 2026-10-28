/*
 * VoiceLab — мастер создания пака (день 11).
 *  - загрузка видео, превью-кадра и фоновой дорожки в /upload с полосой прогресса (размер и тип проверяются и здесь, и на сервере);
 *  - обрезка: ползунки и поля «начало / конец», кнопки «с этого кадра», видео крутится только внутри фрагмента;
 *  - превью-кадр: текущий кадр видео рисуется на canvas и загружается как JPEG;
 *  - шаги мастера отмечаются выполненными по мере заполнения;
 *  - ссылка YouTube, VK Видео или Rutube проверяется сервером (/api/video-info), отметка времени из неё — начало сцены;
 *    поиск фильма на Кинопоиске подставляет название и ссылку на трейлер (с 28.10.2026).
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
    var thumb = $('[data-link-thumb]');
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
        if (!local) showThumb();
        update();
    }

    // ===== Ссылка на ролик: сервер узнаёт сервис, ID, отметку времени, превью и длительность (/api/video-info) =====
    var linkInput = $('[data-link]');
    var linkStatus = $('[data-link-status]');
    var linkInfo = null, linkTimer = null, linkAsked = '', clipTouched = false;

    function showThumb() {
        var src = linkInfo && linkInfo.thumbnail;
        if (src) thumb.src = src; else thumb.removeAttribute('src');
        preview.hidden = !src;
        thumb.hidden = !src;
    }

    function checkLink() {
        var value = linkInput.value.trim();
        if (value === linkAsked) return;
        linkAsked = value;
        linkInfo = null;
        showThumb();
        update();
        if (!value) { linkStatus.textContent = ''; return; }
        linkStatus.classList.remove('is-error');
        linkStatus.textContent = 'Проверяем ссылку…';
        VLApi.get(ctx + '/api/video-info?url=' + encodeURIComponent(value)).then(function (info) {
            if (linkAsked !== value) return;           // пока ждали, ссылку уже поменяли
            linkInfo = info;
            linkStatus.textContent = 'Ролик ' + info.sourceTitle + (info.title ? ': «' + info.title + '»' : '')
                + (info.duration ? ', ' + fmt(info.duration).replace(/\.0$/, '') : '')
                + (info.start != null ? ' · сцена с ' + fmt(info.start).replace(/\.0$/, '') : '');
            if (!$('#film').value.trim() && info.title) $('#film').value = info.title.slice(0, 100);
            // отметка времени из ссылки — начало сцены; конец — через 30 с, пока игрок сам не двигал фрагмент
            if (info.start != null && !clipTouched) {
                var end = info.start + 30;
                if (info.duration) end = Math.min(end, info.duration);
                startInput.value = info.start.toFixed(1);
                endInput.value = Math.max(info.start + MIN_CLIP, end).toFixed(1);
            }
            // длительность известна (Rutube) — сцена не выходит за конец ролика
            if (info.duration) {
                startInput.max = endInput.max = info.duration;
                if (num(endInput) > info.duration) {
                    endInput.value = info.duration.toFixed(1);
                    if (num(startInput) > info.duration - MIN_CLIP) startInput.value = Math.max(0, info.duration - 30).toFixed(1);
                }
            }
            showThumb();
            update();
        }).catch(function (err) {
            if (linkAsked !== value) return;
            linkStatus.textContent = err.message;
            linkStatus.classList.add('is-error');
            update();
        });
    }

    form.querySelectorAll('[data-source]').forEach(function (r) { r.addEventListener('change', showSource); });
    linkInput.addEventListener('input', function () {
        clearTimeout(linkTimer);
        linkTimer = setTimeout(checkLink, 400);
    });

    // ===== Поиск фильма на Кинопоиске: фильм → его трейлеры и отрывки → ссылка в поле выше =====
    var filmBox = $('[data-film-search]');
    if (filmBox) {
        var filmQuery = $('[data-film-query]'), filmStatus = $('[data-film-status]');
        var filmList = $('[data-film-results]'), videoList = $('[data-film-videos]');
        var SOURCE = { YOUTUBE: 'YouTube', VK: 'VK Видео', RUTUBE: 'Rutube' };

        var findFilms = function () {
            var q = filmQuery.value.trim();
            if (q.length < 2) { filmStatus.textContent = 'Введите хотя бы 2 буквы названия'; return; }
            filmStatus.classList.remove('is-error');
            filmStatus.textContent = 'Ищем на Кинопоиске…';
            videoList.hidden = true;
            VLApi.get(ctx + '/api/films?q=' + encodeURIComponent(q)).then(function (r) {
                filmList.replaceChildren();
                r.films.forEach(function (f) {
                    var li = document.createElement('li');
                    li.innerHTML = '<button type="button" class="film-pick"><img alt="" width="40" height="60" loading="lazy"><span><b></b><small></small></span></button>';
                    var img = li.querySelector('img');
                    if (f.poster) img.src = f.poster; else img.remove();
                    li.querySelector('b').textContent = f.name;
                    li.querySelector('small').textContent = f.year || '';
                    li.querySelector('button').addEventListener('click', function () { pickFilm(f, li); });
                    filmList.append(li);
                });
                filmList.hidden = !r.films.length;
                filmStatus.textContent = r.films.length ? 'Найдено фильмов: ' + r.films.length + ' — выберите нужный' : 'Ничего не нашлось — попробуйте другое название';
            }).catch(function (err) { filmStatus.textContent = err.message; filmStatus.classList.add('is-error'); });
        };

        var pickFilm = function (f, li) {
            filmList.querySelectorAll('li').forEach(function (x) { x.classList.toggle('is-selected', x === li); });
            $('#film').value = (f.name + (f.year ? ' (' + f.year + ')' : '')).slice(0, 100);
            update();
            filmStatus.textContent = 'Ищем трейлеры и отрывки «' + f.name + '»…';
            VLApi.get(ctx + '/api/films/' + f.id + '/videos').then(function (r) {
                videoList.replaceChildren();
                r.videos.forEach(function (v) {
                    var item = document.createElement('li');
                    item.innerHTML = '<button type="button" class="btn btn-sm"><span></span> <span class="pill"></span></button>';
                    item.querySelector('span').textContent = v.name;
                    item.querySelector('.pill').textContent = SOURCE[v.source] || v.source;
                    item.querySelector('button').addEventListener('click', function () {
                        linkInput.value = v.url;
                        checkLink();
                        linkInput.focus();
                    });
                    videoList.append(item);
                });
                videoList.hidden = !r.videos.length;
                filmStatus.textContent = r.videos.length
                    ? 'Роликов, которые можно встроить: ' + r.videos.length + ' — выберите, затем задайте начало и конец сцены'
                    : 'У этого фильма на Кинопоиске нет трейлеров YouTube, VK Видео или Rutube — вставьте ссылку сами';
            }).catch(function (err) { filmStatus.textContent = err.message; filmStatus.classList.add('is-error'); });
        };

        $('[data-film-find]').addEventListener('click', findFilms);
        filmQuery.addEventListener('keydown', function (e) {
            if (e.key === 'Enter') { e.preventDefault(); findFilms(); }   // Enter не отправляет форму пака
        });
    }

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
        if (moved) clipTouched = true;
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
            source: local ? !!hidden.video.value : !!linkInfo,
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
    if (linkInput.value.trim()) { clipTouched = true; checkLink(); }   // после ошибки сервера фрагмент уже задан
    showSource();
})();
