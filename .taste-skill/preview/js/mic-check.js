/*
 * VoiceLab — проверка микрофона в профиле (день 8).
 * Выбор устройства, индикатор уровня громкости (AnalyserNode), запись 3 секунд и прослушивание.
 * Выбранный микрофон запоминается (localStorage) — его возьмёт студия записи.
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-mic-check]');
    if (!root) return;

    var KEY = 'voicelab.micId';
    var RECORD_MS = 3000;

    var select = root.querySelector('[data-mic-device]');
    var startBtn = root.querySelector('[data-mic-start]');
    var stopBtn = root.querySelector('[data-mic-stop]');
    var recordBtn = root.querySelector('[data-mic-record]');
    var bar = root.querySelector('[data-mic-level]');
    var status = root.querySelector('[data-mic-status]');
    var playback = root.querySelector('[data-mic-playback]');

    var stream = null;
    var audioCtx = null;
    var raf = 0;
    var playbackUrl = null;

    function say(text, kind) {
        status.textContent = text;
        status.className = 'mic-status' + (kind ? ' is-' + kind : '');
    }

    function savedId() {
        try { return localStorage.getItem(KEY); } catch (e) { return null; }
    }

    function saveId(id) {
        try { localStorage.setItem(KEY, id); } catch (e) { /* не запомнится */ }
    }

    function setRunning(running) {
        startBtn.hidden = running;
        stopBtn.hidden = !running;
        select.disabled = !running && select.options.length === 0;
    }

    // ======================== Включение и выключение ========================

    function start() {
        if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
            say('Браузер не поддерживает доступ к микрофону', 'error');
            return Promise.resolve(false);
        }
        if (!window.isSecureContext) {
            say('Микрофон доступен только по HTTPS или на localhost', 'error');
            return Promise.resolve(false);
        }
        stop();
        var id = select.value || savedId();
        var audio = { echoCancellation: true, noiseSuppression: true, autoGainControl: true };
        if (id) audio.deviceId = { exact: id };

        say('Запрашиваем доступ к микрофону…');
        return navigator.mediaDevices.getUserMedia({ audio: audio })
            .then(function (s) {
                stream = s;
                var current = s.getAudioTracks()[0].getSettings().deviceId;
                if (current) saveId(current);
                return listDevices(current);
            })
            .then(function () {
                meter();
                setRunning(true);
                say('Говорите — полоска должна двигаться');
                return true;
            })
            .catch(function (err) {
                if (err && err.name === 'NotAllowedError') {
                    say('Доступ к микрофону запрещён. Разрешите его в настройках сайта (значок замка в адресной строке)', 'error');
                } else if (err && (err.name === 'NotFoundError' || err.name === 'OverconstrainedError')) {
                    try { localStorage.removeItem(KEY); } catch (e) { /* ничего */ }
                    say('Микрофон не найден. Подключите его и нажмите «Проверить» ещё раз', 'error');
                } else {
                    say('Не удалось включить микрофон: ' + (err && err.message ? err.message : err), 'error');
                }
                setRunning(false);
                return false;
            });
    }

    function stop() {
        cancelAnimationFrame(raf);
        if (stream) {
            stream.getTracks().forEach(function (t) { t.stop(); });
            stream = null;
        }
        if (audioCtx) {
            audioCtx.close();
            audioCtx = null;
        }
        bar.style.width = '0%';
        setRunning(false);
    }

    // ======================== Список устройств ========================

    function listDevices(currentId) {
        return navigator.mediaDevices.enumerateDevices().then(function (devices) {
            var mics = devices.filter(function (d) { return d.kind === 'audioinput'; });
            select.innerHTML = '';
            mics.forEach(function (d, i) {
                var opt = document.createElement('option');
                opt.value = d.deviceId;
                opt.textContent = d.label || ('Микрофон ' + (i + 1)); // textContent — без вставки HTML
                opt.selected = d.deviceId === currentId;
                select.appendChild(opt);
            });
            select.disabled = mics.length === 0;
        });
    }

    // ======================== Индикатор уровня ========================

    function meter() {
        var Ctx = window.AudioContext || window.webkitAudioContext;
        audioCtx = new Ctx();
        var analyser = audioCtx.createAnalyser();
        analyser.fftSize = 1024;
        audioCtx.createMediaStreamSource(stream).connect(analyser);
        var data = new Float32Array(analyser.fftSize);
        var quietFrames = 0;

        (function loop() {
            analyser.getFloatTimeDomainData(data);
            var sum = 0;
            for (var i = 0; i < data.length; i++) sum += data[i] * data[i];
            var rms = Math.sqrt(sum / data.length);
            // Громкость в дБ (от -60 до 0) переводим в долю полоски 0..1
            var db = 20 * Math.log10(rms || 1e-8);
            var level = Math.min(1, Math.max(0, (db + 60) / 60));
            bar.style.width = Math.round(level * 100) + '%';
            bar.classList.toggle('is-loud', level > 0.92);

            quietFrames = level < 0.1 ? quietFrames + 1 : 0;
            if (level > 0.92) {
                say('Слишком громко — отодвиньтесь от микрофона', 'warning');
            } else if (quietFrames > 180) { // около 3 секунд тишины
                say('Сигнала почти нет — проверьте, тот ли микрофон выбран', 'warning');
            } else if (level > 0.25) {
                say('Микрофон работает', 'ok');
            }
            raf = requestAnimationFrame(loop);
        })();
    }

    // ======================== Пробная запись ========================

    function record() {
        if (typeof MediaRecorder === 'undefined') {
            say('Браузер не поддерживает запись звука', 'error');
            return;
        }
        var ready = stream ? Promise.resolve(true) : start();
        ready.then(function (ok) {
            if (!ok) return;
            var chunks = [];
            var rec = new MediaRecorder(stream);
            rec.ondataavailable = function (e) { if (e.data.size) chunks.push(e.data); };
            rec.onstop = function () {
                if (playbackUrl) URL.revokeObjectURL(playbackUrl);
                playbackUrl = URL.createObjectURL(new Blob(chunks, { type: rec.mimeType }));
                playback.src = playbackUrl;
                playback.hidden = false;
                recordBtn.disabled = false;
                recordBtn.textContent = 'Записать 3 секунды';
                say('Готово — послушайте, как вас слышно', 'ok');
            };
            rec.start();
            recordBtn.disabled = true;
            var left = RECORD_MS / 1000;
            recordBtn.textContent = 'Запись… ' + left;
            var timer = setInterval(function () {
                left--;
                if (left > 0) {
                    recordBtn.textContent = 'Запись… ' + left;
                } else {
                    clearInterval(timer);
                    rec.stop();
                }
            }, 1000);
        });
    }

    startBtn.addEventListener('click', start);
    stopBtn.addEventListener('click', stop);
    recordBtn.addEventListener('click', record);
    select.addEventListener('change', function () {
        saveId(select.value);
        if (stream) start();
    });
    window.addEventListener('pagehide', stop); // освобождаем микрофон при уходе со страницы
    setRunning(false);
})();
