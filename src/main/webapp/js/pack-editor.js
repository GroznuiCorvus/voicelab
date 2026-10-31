/*
 * VoiceLab — редактор разметки пака (день 12).
 *  - плеер: общий модуль player.js — свой файл или ролик YouTube, VK Видео, Rutube; время считается от начала фрагмента;
 *  - таймлайн: звуковая волна (waveform.js), реплики — блоки: перетаскивание, растягивание краёв, разделение,
 *    объединение, удаление; автопоиск реплик по громкости с порогом; расшифровка речи на сервере (whisper.cpp, 31.10.2026);
 *  - таблица реплик (текст, персонаж, тайм-коды с точностью 0,1 с) и персонажи (до 8, имя и цвет);
 *  - предпросмотр: суфлёр и приглушение оригинала на репликах, как в игре;
 *  - автосохранение каждые 10 с (POST /packs/markup, JSON) и проверка перед публикацией.
 * Горячие клавиши: пробел — пауза, N — новая реплика, S — разделить, M — объединить, Delete — удалить.
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-editor]');
    if (!root) return;

    var ctx = root.getAttribute('data-ctx') || '';
    var packId = root.getAttribute('data-pack-id');
    var clipStart = parseFloat(root.getAttribute('data-clip-start'));
    var clipLen = Math.round((parseFloat(root.getAttribute('data-clip-end')) - clipStart) * 10) / 10;
    var MIN_LINE = 0.3, MAX_CHARACTERS = 8, NEW_LINE_SEC = 2;

    var markup = JSON.parse(document.getElementById('markup-data').textContent);
    var palette = JSON.parse(document.getElementById('colors-data').textContent);
    var characters = markup.characters;   // [{name, color}]
    var lines = markup.lines;             // [{character, start, end, text}] — character: номер в characters
    var selected = -1;
    var dirty = false, saving = false;
    var preview = false;

    var $ = function (sel) { return root.querySelector(sel); };
    var track = $('[data-track]'), blocks = $('[data-blocks]'), head = $('[data-head]'), canvas = $('[data-wave]');
    var tbody = $('[data-lines]'), cast = $('[data-cast]');
    var saveStatus = $('[data-save-status]'), waveStatus = $('[data-wave-status]');
    var wave = null;

    function r1(v) { return Math.round(v * 10) / 10; }
    function fmt(sec) {
        var m = Math.floor(sec / 60), s = sec - m * 60;
        return m + ':' + (s < 10 ? '0' : '') + s.toFixed(1);
    }
    function isTyping(el) { return el && /^(INPUT|TEXTAREA|SELECT)$/.test(el.tagName) && el.type !== 'range' && el.type !== 'checkbox'; }

    // ======================== Плеер: общий модуль player.js (свой файл или YouTube) ========================

    var player = VLPlayer({
        video: $('[data-video]'),
        youtube: $('[data-video]') ? null : { element: 'youtube-player', videoId: root.getAttribute('data-video-src'), source: root.getAttribute('data-source') },
        clipStart: clipStart,
        clipEnd: clipStart + clipLen,
        background: root.getAttribute('data-background') || null,
        onEnd: function () { player.seek(0); if (preview) stopPreview(); }
    });

    function togglePlay() {
        if (player.paused()) {
            var t = player.time();
            if (t < 0 || t >= clipLen - 0.05) player.seek(0);
            player.play();
        } else {
            player.pause();
        }
    }

    // ======================== Отрисовка ========================

    function colorOf(line) { return (characters[line.character] || { color: '#888888' }).color; }
    function nameOf(line) { return (characters[line.character] || { name: 'без персонажа' }).name; }

    function sortLines() {
        var current = selected >= 0 ? lines[selected] : null;
        lines.sort(function (a, b) { return a.start - b.start || a.end - b.end; });
        selected = current ? lines.indexOf(current) : -1;
    }

    function renderBlocks() {
        blocks.replaceChildren();
        lines.forEach(function (line, i) {
            var b = document.createElement('div');
            b.className = 'line-block' + (i === selected ? ' is-selected' : '');
            b.style.left = (line.start / clipLen * 100) + '%';
            b.style.width = ((line.end - line.start) / clipLen * 100) + '%';
            b.style.setProperty('--player', colorOf(line));
            b.setAttribute('data-index', i);
            b.title = (i + 1) + '. ' + nameOf(line) + ': ' + (line.text || 'без текста');
            var label = document.createElement('span');
            label.textContent = (i + 1) + (line.text ? ' ' + line.text : '');
            b.append(edge('start'), label, edge('end'));
            blocks.append(b);
        });
        function edge(side) { var e = document.createElement('span'); e.className = 'line-edge line-edge-' + side; e.setAttribute('data-edge', side); return e; }
    }

    function renderTable() {
        tbody.replaceChildren();
        lines.forEach(function (line, i) {
            var tr = document.createElement('tr');
            tr.className = i === selected ? 'is-selected' : '';
            tr.style.setProperty('--player', colorOf(line));
            tr.innerHTML = '<td class="n num"><span class="char-dot"></span> ' + (i + 1) + '</td>'
                + '<td><input type="number" step="0.1" min="0" data-field="start" aria-label="Начало реплики ' + (i + 1) + '"></td>'
                + '<td><input type="number" step="0.1" min="0" data-field="end" aria-label="Конец реплики ' + (i + 1) + '"></td>'
                + '<td><select data-field="character" aria-label="Персонаж реплики ' + (i + 1) + '"></select></td>'
                + '<td><input type="text" maxlength="500" data-field="text" placeholder="Текст реплики" aria-label="Текст реплики ' + (i + 1) + '"></td>'
                + '<td><button type="button" class="btn btn-ghost btn-sm" data-remove-line aria-label="Удалить реплику ' + (i + 1) + '">×</button></td>';
            tr.querySelector('[data-field="start"]').value = line.start.toFixed(1);
            tr.querySelector('[data-field="end"]').value = line.end.toFixed(1);
            tr.querySelector('[data-field="text"]').value = line.text;       // value — без вставки HTML
            var sel = tr.querySelector('select');
            characters.forEach(function (c, k) { sel.add(new Option(c.name, k, false, k === line.character)); });
            tr.setAttribute('data-index', i);
            tbody.append(tr);
        });
        $('[data-lines-empty]').hidden = lines.length > 0;
        $('[data-lines-count]').textContent = lines.length ? lines.length + ' шт.' : '';
    }

    function renderCast() {
        cast.replaceChildren();
        characters.forEach(function (c, k) {
            var li = document.createElement('li');
            li.style.setProperty('--player', c.color);
            var count = lines.filter(function (l) { return l.character === k; }).length;
            li.innerHTML = '<span class="char-dot"></span>'
                + '<input type="text" maxlength="50" data-cast-name aria-label="Имя персонажа ' + (k + 1) + '">'
                + '<span class="swatches" role="radiogroup" aria-label="Цвет персонажа ' + (k + 1) + '"></span>'
                + '<span class="faint num">' + count + '</span>'
                + '<button type="button" class="btn btn-ghost btn-sm" data-cast-remove aria-label="Удалить персонажа ' + (k + 1) + '">×</button>';
            li.querySelector('input').value = c.name;
            palette.forEach(function (p) {
                var b = document.createElement('button');
                b.type = 'button';
                b.className = 'swatch-btn';
                b.style.setProperty('--player', p.color);
                b.setAttribute('role', 'radio');
                b.setAttribute('aria-checked', String(p.color === c.color));
                b.setAttribute('aria-label', p.name);
                b.setAttribute('data-color', p.color);
                li.querySelector('.swatches').append(b);
            });
            li.setAttribute('data-index', k);
            cast.append(li);
        });
        $('[data-cast-count]').textContent = characters.length + ' из ' + MAX_CHARACTERS;
        $('[data-add-character]').disabled = characters.length >= MAX_CHARACTERS;
    }

    function renderAll() {
        sortLines();
        renderBlocks();
        renderTable();
        renderCast();
        renderProblems();
    }

    // ======================== Проверка перед публикацией (та же, что на сервере) ========================

    function problems() {
        var list = [];
        if (!characters.length) list.push('Добавьте хотя бы одного персонажа');
        if (!lines.length) list.push('Разметьте хотя бы одну реплику');
        lines.forEach(function (l, i) {
            if (!l.text.trim()) list.push('У реплики ' + (i + 1) + ' нет текста');
            if (!characters[l.character]) list.push('У реплики ' + (i + 1) + ' нет персонажа');
        });
        for (var i = 0; i < lines.length; i++) {
            for (var j = i + 1; j < lines.length; j++) {
                if (lines[i].character === lines[j].character && lines[j].start < lines[i].end - 1e-9) {
                    list.push('Реплики ' + (i + 1) + ' и ' + (j + 1) + ' одного персонажа пересекаются');
                }
            }
        }
        characters.forEach(function (c, k) {
            if (!lines.some(function (l) { return l.character === k; })) {
                list.push('У персонажа «' + c.name + '» нет реплик — удалите его или назначьте ему реплику');
            }
        });
        return list;
    }

    function renderProblems() {
        var list = problems(), ul = $('[data-problems]');
        ul.replaceChildren();
        (list.length ? list : ['Разметка готова к публикации']).forEach(function (text) {
            var li = document.createElement('li');
            li.className = list.length ? 'is-bad' : 'is-ok';
            li.textContent = text;
            ul.append(li);
        });
        $('[data-publish]').disabled = list.length > 0 || !$('[data-rights]').checked;
    }

    // ======================== Изменения разметки ========================

    function changed(structure) {
        dirty = true;
        saveStatus.textContent = 'Есть несохранённые изменения';
        saveStatus.classList.remove('is-error');
        if (structure) renderAll(); else { renderBlocks(); renderProblems(); }
    }

    function freeColor() {
        var used = characters.map(function (c) { return c.color; });
        var free = palette.filter(function (p) { return used.indexOf(p.color) < 0; });
        return free.length ? free[0].color : null;
    }

    function addCharacter(name) {
        if (characters.length >= MAX_CHARACTERS) return -1;
        characters.push({ name: name || 'Персонаж ' + (characters.length + 1), color: freeColor() });
        return characters.length - 1;
    }

    /** Персонаж для новой реплики: как у выбранной, иначе первый; если персонажей нет — создаётся «Персонаж 1». */
    function defaultCharacter() {
        if (selected >= 0 && characters[lines[selected].character]) return lines[selected].character;
        return characters.length ? 0 : addCharacter();
    }

    function select(i, scroll) {
        selected = i;
        blocks.querySelectorAll('.line-block').forEach(function (b) { b.classList.toggle('is-selected', +b.getAttribute('data-index') === i); });
        tbody.querySelectorAll('tr').forEach(function (tr) { tr.classList.toggle('is-selected', +tr.getAttribute('data-index') === i); });
        if (scroll && i >= 0) tbody.querySelector('tr[data-index="' + i + '"]').scrollIntoView({ block: 'nearest' });
    }

    function newLine() {
        var t = r1(Math.max(0, Math.min(clipLen - MIN_LINE, player.time())));
        var line = { character: defaultCharacter(), start: t, end: r1(Math.min(clipLen, t + NEW_LINE_SEC)), text: '' };
        lines.push(line);
        sortLines();
        selected = lines.indexOf(line);
        changed(true);
        var input = tbody.querySelector('tr[data-index="' + selected + '"] [data-field="text"]');
        if (input) input.focus();
    }

    function splitLine() {
        if (selected < 0) return;
        var l = lines[selected], t = r1(player.time());
        if (t <= l.start + MIN_LINE || t >= l.end - MIN_LINE) { saveStatus.textContent = 'Поставьте плеер внутрь выбранной реплики, чтобы разделить её'; return; }
        lines.push({ character: l.character, start: t, end: l.end, text: '' });
        l.end = t;
        changed(true);
    }

    function mergeLine() {
        if (selected < 0 || selected >= lines.length - 1) return;
        var a = lines[selected], b = lines[selected + 1];
        a.end = Math.max(a.end, b.end);
        a.text = (a.text + ' ' + b.text).trim();
        lines.splice(selected + 1, 1);
        changed(true);
    }

    function removeLine(i) {
        if (i < 0) return;
        lines.splice(i, 1);
        selected = -1;
        changed(true);
    }

    // ======================== Таймлайн: выбор, перетаскивание, растягивание ========================

    var drag = null;
    track.addEventListener('pointerdown', function (e) {
        var block = e.target.closest('.line-block');
        var rect = track.getBoundingClientRect();
        var t = r1((e.clientX - rect.left) / rect.width * clipLen);
        if (!block) {                       // пустое место — перемотка
            player.seek(t);
            select(-1);
            return;
        }
        var i = +block.getAttribute('data-index');
        select(i, true);
        drag = { i: i, mode: e.target.getAttribute('data-edge') || 'move', x: e.clientX, start: lines[i].start, end: lines[i].end, moved: false };
        track.setPointerCapture(e.pointerId);
        e.preventDefault();
    });
    track.addEventListener('pointermove', function (e) {
        if (!drag) return;
        var dt = r1((e.clientX - drag.x) / track.getBoundingClientRect().width * clipLen);
        var l = lines[drag.i];
        if (drag.mode === 'move') {
            var len = drag.end - drag.start;
            l.start = r1(Math.max(0, Math.min(clipLen - len, drag.start + dt)));
            l.end = r1(l.start + len);
        } else if (drag.mode === 'start') {
            l.start = r1(Math.max(0, Math.min(drag.end - MIN_LINE, drag.start + dt)));
        } else {
            l.end = r1(Math.min(clipLen, Math.max(drag.start + MIN_LINE, drag.end + dt)));
        }
        drag.moved = drag.moved || dt !== 0;
        renderBlocks();
    });
    track.addEventListener('pointerup', function () {
        if (!drag) return;
        var moved = drag.moved, line = lines[drag.i];
        drag = null;
        if (moved) { changed(true); select(lines.indexOf(line), true); }
        else player.seek(line.start);
    });

    // ======================== Таблица и персонажи ========================

    tbody.addEventListener('input', function (e) {
        var tr = e.target.closest('tr'), i = +tr.getAttribute('data-index'), l = lines[i];
        var f = e.target.getAttribute('data-field');
        if (f === 'text') l.text = e.target.value;
        changed(false);
    });
    tbody.addEventListener('change', function (e) {
        var tr = e.target.closest('tr'), i = +tr.getAttribute('data-index'), l = lines[i];
        var f = e.target.getAttribute('data-field'), v = parseFloat(e.target.value);
        if (f === 'start' && !isNaN(v)) l.start = r1(Math.max(0, Math.min(l.end - MIN_LINE, v)));
        if (f === 'end' && !isNaN(v)) l.end = r1(Math.min(clipLen, Math.max(l.start + MIN_LINE, v)));
        if (f === 'character') l.character = +e.target.value;
        if (f !== 'text') changed(true);
    });
    tbody.addEventListener('focusin', function (e) {
        var tr = e.target.closest('tr');
        if (tr) select(+tr.getAttribute('data-index'));
    });
    tbody.addEventListener('click', function (e) {
        if (e.target.closest('[data-remove-line]')) removeLine(+e.target.closest('tr').getAttribute('data-index'));
    });

    cast.addEventListener('input', function (e) {
        if (!e.target.matches('[data-cast-name]')) return;
        characters[+e.target.closest('li').getAttribute('data-index')].name = e.target.value;
        tbody.querySelectorAll('select').forEach(function (sel) {
            var k = +e.target.closest('li').getAttribute('data-index');
            if (sel.options[k]) sel.options[k].text = e.target.value;
        });
        changed(false);
    });
    cast.addEventListener('click', function (e) {
        var li = e.target.closest('li');
        if (!li) return;
        var k = +li.getAttribute('data-index');
        var sw = e.target.closest('[data-color]');
        if (sw) {
            // цвет занят другим персонажем — меняемся цветами, чтобы реплики оставались различимыми
            var color = sw.getAttribute('data-color'), other = characters.findIndex(function (c) { return c.color === color; });
            if (other >= 0) characters[other].color = characters[k].color;
            characters[k].color = color;
            changed(true);
        }
        if (e.target.closest('[data-cast-remove]')) {
            if (lines.some(function (l) { return l.character === k; })) {
                saveStatus.textContent = 'У персонажа «' + characters[k].name + '» есть реплики — сначала назначьте их другому';
                saveStatus.classList.add('is-error');
                return;
            }
            characters.splice(k, 1);
            lines.forEach(function (l) { if (l.character > k) l.character--; });
            changed(true);
        }
    });
    $('[data-add-character]').addEventListener('click', function () {
        var k = addCharacter();
        changed(true);
        if (k >= 0) cast.querySelector('li[data-index="' + k + '"] input').select();
    });

    // ======================== Автопоиск реплик по звуку ========================

    var threshold = $('[data-threshold]');
    threshold.addEventListener('input', function () { $('[data-threshold-value]').textContent = '−' + Math.abs(threshold.value) + ' дБ'; });
    $('[data-detect]').addEventListener('click', function () {
        var found = VLWave.detect(wave, +threshold.value), added = 0;
        // Найденные участки добавляются к разметке; пересекающиеся с уже размеченными пропускаются
        found.forEach(function (seg) {
            var busy = lines.some(function (l) { return seg.start < l.end && seg.end > l.start; });
            if (!busy && lines.length < 200) {
                lines.push({ character: characters.length ? 0 : addCharacter(), start: seg.start, end: Math.min(clipLen, seg.end), text: '' });
                added++;
            }
        });
        saveStatus.textContent = 'Найдено участков речи: ' + found.length + ', добавлено реплик: ' + added;
        if (added) changed(true);
    });

    // ======================== Расшифровка речи на сервере (whisper.cpp, после плана) ========================
    // Звук сцены уходит на сервер WAV-ом 16 кГц; распознанные фразы заполняют пустые реплики, с которыми совпадают
    // по времени, а там, где реплик нет, становятся новыми. Свой текст игрока не переписывается.
    var transcribeBtn = $('[data-transcribe]');
    if (transcribeBtn) transcribeBtn.addEventListener('click', function () {
        if (!wave) return;
        transcribeBtn.disabled = true;
        waveStatus.classList.remove('is-error');
        waveStatus.textContent = 'Готовим звук сцены…';
        VLWave.wav16k(wave).then(function (blob) {
            // оценка по замерам на 4 ядрах: точная модель ~2 с, быстрая ~0,7 с на секунду звука
            var quality = $('[data-speech-quality]').value;
            var wait = Math.ceil(quality === 'accurate' ? 15 + clipLen * 2 : 3 + clipLen * 0.7);   // плюс загрузка модели
            waveStatus.textContent = 'Сервер распознаёт речь — примерно ' + (wait < 60 ? wait + ' с' : Math.ceil(wait / 60) + ' мин') + '…';
            var form = new FormData();
            form.append('file', blob, 'scene.wav');
            return VLApi.post(ctx + '/packs/transcribe?id=' + encodeURIComponent(packId)
                + '&lang=' + encodeURIComponent($('[data-speech-lang]').value) + '&quality=' + encodeURIComponent(quality), form);
        }).then(function (r) {
            var filled = [], added = 0;
            r.segments.forEach(function (seg) {
                var start = r1(Math.max(0, seg.start)), end = r1(Math.min(clipLen, Math.max(seg.end, seg.start + MIN_LINE)));
                var best = null, most = 0;
                lines.forEach(function (l) {
                    var o = Math.min(l.end, end) - Math.max(l.start, start);
                    if (o > most) { most = o; best = l; }
                });
                if (best) {
                    // пустую реплику заполняем; если в неё попало несколько фраз — склеиваем их
                    if (!best.text.trim()) { best.text = seg.text.slice(0, 500); filled.push(best); }
                    else if (filled.indexOf(best) >= 0) best.text = (best.text + ' ' + seg.text).slice(0, 500);
                } else if (lines.length < 200 && start < clipLen - MIN_LINE) {
                    lines.push({ character: defaultCharacter(), start: start, end: end, text: seg.text.slice(0, 500) });
                    added++;
                }
            });
            sortLines();
            waveStatus.textContent = 'Распознано фраз: ' + r.segments.length + ' за ' + String(r.seconds).replace('.', ',') + ' с — '
                + 'заполнено реплик: ' + filled.length + ', добавлено: ' + added + '. Проверьте текст и персонажей.';
            if (filled.length || added) changed(true);
        }).catch(function (err) {
            waveStatus.textContent = 'Расшифровать не удалось: ' + err.message;
            waveStatus.classList.add('is-error');
        }).then(function () { transcribeBtn.disabled = false; });
    });

    function loadWave() {
        if (!player.element) {
            waveStatus.textContent = 'У ролика ' + ({ YOUTUBE: 'YouTube', VK: 'VK Видео', RUTUBE: 'Rutube' }[root.getAttribute('data-source')] || 'с сайта') + ' звук недоступен для расшифровки — размечайте реплики вручную';
            return;
        }
        VLWave.load(root.getAttribute('data-video-src'), clipStart, clipStart + clipLen)
            .then(function (w) {
                wave = w;
                drawWave();
                waveStatus.textContent = 'Звуковая волна фрагмента, окна по 50 мс';
                $('[data-detect]').disabled = false;
                if (transcribeBtn) transcribeBtn.disabled = false;
            })
            .catch(function (err) { waveStatus.textContent = 'Звуковую волну построить не удалось: ' + err.message; });
    }

    function drawWave() {
        VLWave.draw(canvas, wave, getComputedStyle(root).getPropertyValue('--muted').trim() || '#999');
    }

    function renderScale() {
        var scale = $('[data-scale]'), step = clipLen > 60 ? 10 : clipLen > 20 ? 5 : 2;
        scale.replaceChildren();
        for (var t = 0; t <= clipLen + 1e-9; t += step) {
            var s = document.createElement('span');
            s.style.left = (t / clipLen * 100) + '%';
            s.textContent = fmt(t).replace(/\.0$/, '');
            scale.append(s);
        }
    }

    // ======================== Ход времени: курсор, суфлёр, приглушение ========================

    var overlay = $('[data-prompter-overlay]');
    function tick() {
        var t = Math.max(0, player.time());
        head.style.left = Math.min(100, t / clipLen * 100) + '%';
        $('[data-clock]').textContent = fmt(Math.min(t, clipLen)) + ' / ' + fmt(clipLen);

        var now = lines.filter(function (l) { return t >= l.start && t < l.end; })[0];
        var next = lines.filter(function (l) { return l.start > t; })[0];
        player.duck(preview && !!now);
        if (preview) {
            overlay.hidden = false;
            overlay.style.setProperty('--player', now ? colorOf(now) : next ? colorOf(next) : '#888888');
            $('[data-prompter-who]').textContent = now ? nameOf(now) : next ? nameOf(next) + ' — через ' + (next.start - t).toFixed(1).replace('.', ',') + ' с' : 'Конец сцены';
            $('[data-prompter-line]').textContent = now ? now.text : next ? next.text : '';
            $('[data-prompter-next]').textContent = now && next ? 'Дальше: ' + nameOf(next) + ' — ' + next.text : '';
            overlay.classList.toggle('is-now', !!now);
        }
        var playBtn = $('[data-play] span');
        if (playBtn) playBtn.textContent = player.paused() ? 'Пуск' : 'Пауза';
        requestAnimationFrame(tick);
    }

    function startPreview() {
        preview = true;
        $('[data-preview]').setAttribute('aria-pressed', 'true');
        player.seek(0);
        player.play();
    }
    function stopPreview() {
        preview = false;
        $('[data-preview]').setAttribute('aria-pressed', 'false');
        overlay.hidden = true;
        player.duck(false);
    }
    $('[data-preview]').addEventListener('click', function () { if (preview) { player.pause(); stopPreview(); } else startPreview(); });
    $('[data-play]').addEventListener('click', togglePlay);

    // ======================== Кнопки и горячие клавиши ========================

    $('[data-new-line]').addEventListener('click', newLine);
    $('[data-split]').addEventListener('click', splitLine);
    $('[data-merge]').addEventListener('click', mergeLine);
    $('[data-remove]').addEventListener('click', function () { removeLine(selected); });

    document.addEventListener('keydown', function (e) {
        if (isTyping(e.target) || e.ctrlKey || e.metaKey || e.altKey) return;
        var key = e.key.toLowerCase();
        if (e.code === 'Space') { e.preventDefault(); togglePlay(); }
        else if (e.code === 'KeyN' || key === 'n' || key === 'т') { e.preventDefault(); newLine(); }
        else if (e.code === 'KeyS' || key === 's' || key === 'ы') { e.preventDefault(); splitLine(); }
        else if (e.code === 'KeyM' || key === 'm' || key === 'ь') { e.preventDefault(); mergeLine(); }
        else if (e.key === 'Delete' || e.key === 'Backspace') { e.preventDefault(); removeLine(selected); }
    });

    // ======================== Сохранение ========================

    function save() {
        if (saving) return Promise.resolve(false);
        saving = true;
        var sent = JSON.stringify({ characters: characters, lines: lines });
        saveStatus.textContent = 'Сохранение…';
        return fetch(ctx + '/packs/markup?id=' + encodeURIComponent(packId), {
            method: 'POST', credentials: 'same-origin', keepalive: true,
            headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' }, body: sent
        })
            .then(function (r) { return r.json().then(function (data) { return { ok: r.ok, data: data }; }); })
            .then(function (res) {
                if (!res.ok) throw new Error(res.data.error || 'ошибка сервера');
                // если за время запроса правили ещё — изменения остаются несохранёнными
                dirty = JSON.stringify({ characters: characters, lines: lines }) !== sent;
                saveStatus.textContent = dirty ? 'Есть несохранённые изменения' : 'Сохранено в ' + res.data.savedAt;
                saveStatus.classList.remove('is-error');
                return true;
            })
            .catch(function (err) {
                saveStatus.textContent = 'Не сохранено: ' + err.message;
                saveStatus.classList.add('is-error');
                return false;
            })
            .then(function (ok) { saving = false; return ok; });
    }

    setInterval(function () { if (dirty) save(); }, 10000);   // автосохранение каждые 10 секунд
    $('[data-save]').addEventListener('click', save);
    window.addEventListener('beforeunload', function () { if (dirty) save(); });

    $('[data-rights]').addEventListener('change', renderProblems);
    $('[data-publish-form]').addEventListener('submit', function (e) {
        // перед публикацией разметка сохраняется — сервер проверяет то, что в базе
        if (dirty) {
            e.preventDefault();
            var form = e.target;
            save().then(function (ok) { if (ok) form.submit(); });
        }
    });

    window.addEventListener('resize', function () { if (wave) drawWave(); });

    renderAll();
    renderScale();
    loadWave();
    requestAnimationFrame(tick);
})();
