/*
 * VoiceLab — WebSocket-клиент с переподключением (день 13).
 *   var socket = VLSocket(url, { onMessage: fn(obj), onStatus: fn('open'|'retry'|'lost'|'closed', detail) });
 *   socket.send({ type: 'chat', text: '…' });   socket.close();
 * При обрыве связи переподключается через 1, 2 и 4 секунды, дальше — каждые 4 секунды,
 * пока не пройдёт 60 секунд: столько сервер держит место игрока.
 * Закрытие с кодами 4401, 4403, 4404, 4409, 4410 (нет входа, исключён, нет лобби, нельзя войти,
 * лобби закрыл администратор) — окончательное.
 * Решения администратора (день 20) обрабатываются здесь же, для всех страниц: {"type":"blocked"} — аккаунт
 * заблокирован, страница уходит на вход; {"type":"closedByAdmin"} — лобби закрыто, страница уходит на главную.
 */
(function () {
    'use strict';

    var DELAYS = [1000, 2000, 4000];
    var GIVE_UP_MS = 60000;
    var FINAL = [1000, 4401, 4403, 4404, 4409, 4410];
    var ctx = document.body.getAttribute('data-ctx') || '';

    window.VLSocket = function (url, handlers) {
        var ws = null, attempt = 0, lostAt = 0, closedByUs = false, timer = 0;

        function connect() {
            ws = new WebSocket(url);
            ws.onopen = function () {
                attempt = 0;
                lostAt = 0;
                handlers.onStatus('open');
            };
            ws.onmessage = function (e) {
                var data;
                try { data = JSON.parse(e.data); } catch (err) { return; }
                if (data.type === 'blocked') { closedByUs = true; location.href = ctx + '/login?blocked'; return; }
                if (data.type === 'closedByAdmin') { closedByUs = true; location.href = ctx + '/home?lobbyClosed'; return; }
                handlers.onMessage(data);
            };
            ws.onclose = function (e) {
                if (closedByUs || FINAL.indexOf(e.code) >= 0) {
                    handlers.onStatus('closed', { code: e.code, reason: e.reason });
                    return;
                }
                if (!lostAt) lostAt = Date.now();
                if (Date.now() - lostAt >= GIVE_UP_MS) {
                    handlers.onStatus('lost');
                    return;
                }
                var delay = DELAYS[Math.min(attempt, DELAYS.length - 1)];
                attempt++;
                handlers.onStatus('retry', { delay: delay, attempt: attempt });
                timer = setTimeout(connect, delay);
            };
        }

        connect();
        return {
            send: function (obj) {
                if (ws && ws.readyState === WebSocket.OPEN) { ws.send(JSON.stringify(obj)); return true; }
                return false;
            },
            close: function () { closedByUs = true; clearTimeout(timer); if (ws) ws.close(1000); }
        };
    };

    /** Адрес WebSocket для пути приложения: http → ws, https → wss. */
    window.VLSocket.url = function (path) {
        return (location.protocol === 'https:' ? 'wss://' : 'ws://') + location.host + path;
    };
})();
