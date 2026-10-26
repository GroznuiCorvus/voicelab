/*
 * VoiceLab — сверка часов с сервером (день 22).
 * Сервер назначает моменты «играть с момента T» в своём времени (startAt). Часы игроков расходятся с ним:
 * у телефона или другого компьютера — на секунды. Поэтому при открытии студии клиент 5 раз запрашивает время
 * сервера (GET /api/time), для каждого ответа считает поправку с учётом пути туда и обратно:
 *   поправка = время сервера − (момент отправки + момент ответа) / 2,
 * и берёт медиану — один медленный ответ (сеть дёрнулась) её не сдвигает. Раз в минуту сверка повторяется.
 * Половина пути верна, только если путь туда и обратно одинаковый. Поэтому поправка ещё и зажимается в границы,
 * которые точно верны при любой сети (как в NTP):
 *   сверху — время сервера не могло быть отмечено раньше, чем ушёл запрос: поправка ≤ время сервера − момент отправки;
 *   снизу — сообщение лобби со временем сервера (serverNow) не могло прийти раньше, чем его отправили:
 *           поправка ≥ serverNow − момент получения (VLClock.hint, вызывает round.js).
 *   VLClock.ready()   → Promise: первая сверка закончена
 *   VLClock.now()     → время сервера по часам этого компьютера, мс
 *   VLClock.offset()  → поправка, мс (время сервера − Date.now())
 *   VLClock.rtt()     → медиана времени запроса туда и обратно, мс
 *   VLClock.hint(serverNow) — время сервера из пришедшего сообщения
 */
(function () {
    'use strict';

    var SAMPLES = 5, RESYNC_MS = 60000;
    var ctx = (document.body && document.body.getAttribute('data-ctx')) || '';
    var middle = null, rtt = null, low = -Infinity, hinted = -Infinity, high = Infinity, done = null;

    function median(list) {
        var s = list.slice().sort(function (a, b) { return a - b; });
        return s[Math.floor(s.length / 2)];
    }

    function probe() {
        var sent = Date.now();
        return fetch(ctx + '/api/time', { cache: 'no-store', credentials: 'same-origin' })
            .then(function (r) { return r.json(); })
            .then(function (j) {
                var got = Date.now();
                return { offset: j.now - (sent + got) / 2, rtt: got - sent, high: j.now - sent, low: j.now - got };
            });
    }

    /** Пять запросов по очереди (не одновременно — иначе они мешали бы друг другу в сети). */
    function sync() {
        var results = [];
        var chain = Promise.resolve();
        for (var i = 0; i < SAMPLES; i++) {
            chain = chain.then(probe).then(function (r) { results.push(r); }, function () { /* пропущенный ответ */ });
        }
        return chain.then(function () {
            if (!results.length) return offset();
            middle = median(results.map(function (r) { return r.offset; }));
            rtt = Math.round(median(results.map(function (r) { return r.rtt; })));
            high = Math.min.apply(null, results.map(function (r) { return r.high; }));
            low = Math.max.apply(null, results.map(function (r) { return r.low; }));
            return offset();
        });
    }

    /** Медиана, зажатая в верные границы; противоречивые границы (часы компьютера перевели) не используются. */
    function offset() {
        if (middle === null) return 0;
        var floor = Math.max(low, hinted);
        if (floor > high) return Math.round(middle);
        return Math.round(Math.min(high, Math.max(floor, middle)));
    }

    done = sync();
    setInterval(sync, RESYNC_MS);

    window.VLClock = {
        ready: function () { return done; },
        synced: function () { return middle !== null; },
        offset: offset,
        rtt: function () { return rtt; },
        now: function () { return Date.now() + offset(); },
        toLocal: function (serverMs) { return serverMs - offset(); },
        hint: function (serverNow) { if (typeof serverNow === 'number') hinted = Math.max(hinted, serverNow - Date.now()); },
        sync: sync
    };
})();
