/*
 * VoiceLab — ход раунда в студии (день 17). Фазы присылает сервер по WebSocket лобби ({"type":"round",...}):
 *   RECORDING — запись (studio.js); ведущий может «Завершить запись», если кто-то не успевает;
 *   REVIEW    — версии по очереди у всех одновременно (playback.js), авторы скрыты; ведущий может пропустить версию;
 *   VOTING    — голос за лучшую версию (voting.js), за свою нельзя; ведущий может подвести итоги досрочно;
 *   RESULTS   — пьедестал, очки и таблица лидеров; ведущий выбирает «Следующий раунд» или «Завершить игру»;
 *   FINISHED  — все переходят в лобби (следующий раунд) или на страницу итогов игры.
 * Браузер только показывает фазу и обратный отсчёт; решает всё сервер (RoundService).
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-studio]');
    if (!root) return;
    var $ = function (sel) { return root.querySelector(sel); };
    var LABEL = { RECORDING: 'Запись', REVIEW: 'Просмотр версий', VOTING: 'Голосование', RESULTS: 'Итоги', FINISHED: 'Раунд окончен' };

    function whenStudio(fn) {
        if (window.VLStudio) fn(window.VLStudio);
        else document.addEventListener('vlstudio:ready', function () { fn(window.VLStudio); }, { once: true });
    }

    whenStudio(function (studio) {
        var ctx = studio.data.ctx = root.getAttribute('data-ctx') || '';
        var round = null, playing = null, playingIndex = -1, offset = 0;

        var socket = VLSocket(VLSocket.url(ctx + '/ws/lobby/' + encodeURIComponent(studio.data.lobbyCode)), {
            onMessage: function (msg) {
                if (msg.type === 'round' && msg.roundId === studio.data.roundId) apply(msg);
                else if (msg.type === 'error') showError(msg.message);
            },
            onStatus: function () { /* статус связи показывает лобби; студия переподключается сама */ }
        });
        var send = function (obj) { if (!socket.send(obj)) showError('Нет связи с сервером — идёт переподключение'); };

        function showError(text) {
            var el = $('[data-round-error]');
            el.textContent = text;
            el.hidden = false;
            setTimeout(function () { el.hidden = true; }, 5000);
        }

        function screens(phase) {
            var show = { record: phase === 'RECORDING', review: phase === 'REVIEW', voting: phase === 'VOTING', results: phase === 'RESULTS' };
            root.querySelectorAll('[data-screen]').forEach(function (el) { el.hidden = !show[el.getAttribute('data-screen')]; });
            if (studio.data.role !== 'PLAYER') $('[data-mic-panel]').hidden = true;
            $('[data-phase-label]').textContent = LABEL[phase] || phase;
            $('[data-done-banner]').hidden = phase !== 'REVIEW' || !round || round.versions < 2;
            root.setAttribute('data-phase', phase);
        }

        function apply(msg) {
            offset = msg.serverNow - Date.now();
            var host = msg.host === studio.data.me;
            var prev = round;
            round = msg;
            screens(msg.phase);
            $('[data-end-recording]').hidden = !(host && msg.phase === 'RECORDING');
            $('[data-next-version]').hidden = !host;
            $('[data-end-voting]').hidden = !host;
            $('[data-host-finish]').hidden = !host;
            $('[data-wait-host]').hidden = host;

            if (msg.phase !== 'RECORDING') studio.stopRecording();
            if (msg.phase === 'REVIEW') review(msg);
            else stopVersion();

            if (msg.phase === 'VOTING') {
                $('[data-voted-count]').textContent = 'проголосовали ' + msg.voted + ' из ' + msg.voters;
                VLVoting.renderVotes($('[data-vote-grid]'), msg, send);
            }
            if (msg.phase === 'RESULTS') VLVoting.renderResults(studio, msg, root);
            if (msg.phase === 'FINISHED') {
                location.href = msg.gameOver ? ctx + '/results/' + msg.roundId : ctx + '/lobby/' + studio.data.lobbyCode;
            }
            return prev;
        }

        // ===== Просмотр: версия у всех одновременно =====
        function review(msg) {
            if (msg.index === playingIndex || msg.index < 0) return;
            stopVersion();
            playingIndex = msg.index;
            var version = msg.takes[msg.index];
            var startLocal = msg.startAt - offset;
            $('[data-version-label]').hidden = false;
            $('[data-version-label]').textContent = 'Версия ' + (msg.index + 1) + ' из ' + msg.versions + (msg.mine === msg.index ? ' — ваша' : '');
            studio.mine.length = 0;                     // в просмотре своих реплик нет — суфлёр без заливки
            playing = VLPlayback.play(studio, version, startLocal);
            studio.duck = function (t) {
                studio.countdown = Date.now() < startLocal;
                if (studio.countdown) $('[data-countdown]').textContent = String(Math.ceil((startLocal - Date.now()) / 1000));
                return playing && playing.activeAt(t);
            };
            var next = msg.takes[msg.index + 1];
            if (next) VLPlayback.preload(studio, next);  // дубли следующей версии — заранее
        }

        function stopVersion() {
            if (playing) playing.stop();
            playing = null;
            playingIndex = -1;
            studio.duck = null;
            studio.countdown = false;
            $('[data-version-label]').hidden = true;
        }

        // ===== Кнопки ведущего =====
        $('[data-end-recording]').addEventListener('click', function () {
            if (confirm('Завершить запись для всех? Кто не успел, попадёт в просмотр с тем, что записал.')) send({ type: 'endRecording' });
        });
        $('[data-next-version]').addEventListener('click', function () { send({ type: 'nextVersion' }); });
        $('[data-end-voting]').addEventListener('click', function () { send({ type: 'endVoting' }); });
        $('[data-next-round]').addEventListener('click', function () { send({ type: 'nextRound' }); });
        $('[data-finish-game]').addEventListener('click', function () {
            if (confirm('Завершить игру? Лобби закроется, останется таблица лидеров.')) send({ type: 'finishGame' });
        });
    });
})();
