/*
 * VoiceLab — запросы к API сервера (день 23). Раньше каждый скрипт повторял одно и то же: fetch с cookie сессии,
 * разбор JSON, ошибка из поля error. Теперь это делает один модуль; подключается на всех страницах (footer.jsp).
 *   VLApi.get(url)          → Promise<объект JSON>
 *   VLApi.icons            → адрес спрайта иконок с версией
 *   VLApi.post(url, data)   → Promise<объект JSON>; data — объект {поле: значение} (отправится как форма),
 *                             FormData (файлы) или строка JSON
 * Ошибка — Error с текстом от сервера ({"error": "..."}) или «сервер ответил N»; в err.status — код HTTP,
 * в err.body — разобранный ответ. Адреса передаются полностью, вместе с контекстом приложения.
 */
(function () {
    'use strict';

    /**
     * Разбор ответа: JSON при любом коде, ошибка — если код не 2xx.
     * @param {Response} r ответ fetch
     * @returns {Promise<Object>} тело ответа
     */
    function handle(r) {
        return r.text().then(function (text) {
            var body = null;
            try { body = text ? JSON.parse(text) : {}; } catch (e) { body = null; }
            if (r.ok && body) return body;
            var err = new Error(body && body.error ? body.error : 'сервер ответил ' + r.status);
            err.status = r.status;
            err.body = body;
            throw err;
        });
    }

    /**
     * GET с cookie сессии.
     * @param {string} url полный адрес
     * @returns {Promise<Object>}
     */
    function get(url) {
        return fetch(url, { credentials: 'same-origin', headers: { 'Accept': 'application/json' } }).then(handle);
    }

    /**
     * POST: объект — как форма, FormData — как multipart, строка — как JSON.
     * @param {string} url полный адрес
     * @param {Object|FormData|string} [data] данные
     * @param {Object} [extra] дополнительные параметры fetch (например, keepalive)
     * @returns {Promise<Object>}
     */
    function post(url, data, extra) {
        var opt = { method: 'POST', credentials: 'same-origin', headers: { 'Accept': 'application/json' } };
        if (data instanceof FormData) {
            opt.body = data;
        } else if (typeof data === 'string') {
            opt.body = data;
            opt.headers['Content-Type'] = 'application/json';
        } else if (data) {
            opt.body = new URLSearchParams(data).toString();
            opt.headers['Content-Type'] = 'application/x-www-form-urlencoded';
        }
        for (var k in extra || {}) opt[k] = extra[k];
        return fetch(url, opt).then(handle);
    }

    // Спрайт иконок с версией статики (data-icons в header.jsp) — тот же адрес, что у иконок в разметке, из кэша браузера
    var icons = document.body.dataset.icons || (document.body.dataset.ctx || '') + '/img/icons.svg';

    window.VLApi = { get: get, post: post, icons: icons };
})();
