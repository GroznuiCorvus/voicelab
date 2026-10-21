/*
 * VoiceLab — главная страница и страница пака (день 9; с 10-го дня данные из базы, добавлен лайк).
 *  - каталог: поиск, фильтры и вкладки без перезагрузки (fetch /api/packs), адрес страницы обновляется;
 *  - вход по коду: проверка формата (6 символов без похожих 0/O и 1/I);
 *  - подписка на пак и лайк (POST /api/packs/{id}/subscribe и /like).
 * Без JavaScript всё работает обычными ссылками и формой.
 */
(function () {
    'use strict';

    var ctx = document.body.getAttribute('data-ctx') || '';

    // ======================== Вход по коду лобби ========================

    var join = document.querySelector('[data-join]');
    var joinMessage = document.querySelector('[data-join-message]');
    if (join) {
        var code = join.querySelector('input');
        code.addEventListener('input', function () {
            code.value = code.value.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 6);
        });
        join.addEventListener('submit', function (e) {
            e.preventDefault();
            var ok = /^[A-HJ-NP-Z2-9]{6}$/.test(code.value);
            joinMessage.classList.toggle('is-error', !ok);
            joinMessage.textContent = ok
                ? 'Код ' + code.value + ' записан. Вход в лобби заработает на 13-й день практики.'
                : 'Код лобби — 6 символов: латинские буквы и цифры, без 0, O, 1 и I.';
            if (!ok) code.focus();
        });
    }

    // ======================== Подписка на пак ========================

    document.querySelectorAll('[data-subscribe]').forEach(function (btn) {
        btn.addEventListener('click', function () {
            btn.disabled = true;
            fetch(ctx + '/api/packs/' + encodeURIComponent(btn.getAttribute('data-subscribe')) + '/subscribe',
                { method: 'POST', credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
                .then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
                .then(function (data) {
                    btn.setAttribute('aria-pressed', String(data.subscribed));
                    btn.textContent = data.subscribed ? 'Вы подписаны' : 'Подписаться';
                })
                .catch(function () { btn.textContent = 'Не удалось, попробуйте ещё раз'; })
                .then(function () { btn.disabled = false; });
        });
    });

    document.querySelectorAll('[data-like]').forEach(function (btn) {
        btn.addEventListener('click', function () {
            btn.disabled = true;
            fetch(ctx + '/api/packs/' + encodeURIComponent(btn.getAttribute('data-like')) + '/like',
                { method: 'POST', credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
                .then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
                .then(function (data) {
                    btn.setAttribute('aria-pressed', String(data.liked));
                    btn.querySelector('[data-like-count]').textContent = data.likes;
                })
                .catch(function () { btn.title = 'Не удалось, попробуйте ещё раз'; })
                .then(function () { btn.disabled = false; });
        });
    });

    // ======================== Каталог без перезагрузки ========================

    var form = document.querySelector('[data-catalog-form]');
    var grid = document.querySelector('[data-pack-grid]');
    if (!form || !grid) return;

    var template = document.getElementById('pack-card-template');
    var empty = document.querySelector('[data-empty]');
    var emptyText = document.querySelector('[data-empty-text]');
    var total = document.querySelector('[data-total] .num');
    var tabInput = form.querySelector('input[name="tab"]');
    var EMPTY = {
        all: 'По этим условиям паков нет. Измените поиск или фильтры.',
        mine: 'У вас пока нет своих паков. Загрузите видео или вставьте ссылку YouTube — сцену можно сделать за пару минут.',
        subs: 'Вы ещё ни на что не подписаны. Откройте пак и нажмите «Подписаться».',
        dubs: 'Озвучки появятся после первой игры: здесь будут сохранённые раунды.'
    };
    var seq = 0;
    var timer = 0;

    form.querySelectorAll('[data-no-js]').forEach(function (b) { b.hidden = true; });

    function params() {
        var p = new URLSearchParams(new FormData(form));
        Array.from(p.keys()).forEach(function (k) { if (!p.get(k)) p.delete(k); });
        return p;
    }

    function card(item) {
        var node = template.content.firstElementChild.cloneNode(true);
        node.href = item.url;
        node.querySelector('img').src = item.thumbnail;
        node.querySelector('.pack-duration').textContent = item.duration;
        node.querySelector('.pack-title .t').textContent = item.title; // textContent — без вставки HTML
        if (item.draft || item.fresh) {
            var pill = document.createElement('span');
            pill.className = item.draft ? 'pill' : 'pill pill-positive';
            pill.textContent = item.draft ? 'Черновик' : 'Новый';
            node.querySelector('.pack-title').append(' ', pill);
        }
        node.querySelector('.pack-meta').textContent =
            item.film + ' · ' + item.characters + ' перс. · ' + item.linesText;
        node.querySelector('.pack-foot .faint').textContent = 'автор ' + item.author;
        node.querySelector('.likes .n').textContent = item.likes;
        return node;
    }

    function load() {
        var p = params();
        var mySeq = ++seq;
        grid.setAttribute('aria-busy', 'true');
        fetch(ctx + '/api/packs?' + p.toString(), { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
            .then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
            .then(function (data) {
                if (mySeq !== seq) return; // пришёл ответ на устаревший запрос
                grid.replaceChildren.apply(grid, data.items.map(card));
                Object.keys(data.counts).forEach(function (k) {
                    var el = document.querySelector('[data-count="' + k + '"]');
                    if (el) el.textContent = data.counts[k];
                });
                total.textContent = data.total;
                empty.hidden = data.total > 0;
                emptyText.textContent = EMPTY[data.tab] || EMPTY.all;
                history.replaceState(null, '', ctx + '/home' + (p.toString() ? '?' + p.toString() : ''));
            })
            .catch(function () {
                emptyText.textContent = 'Не удалось загрузить каталог. Обновите страницу.';
                empty.hidden = false;
            })
            .then(function () { grid.removeAttribute('aria-busy'); });
    }

    form.addEventListener('submit', function (e) { e.preventDefault(); load(); });
    form.addEventListener('change', load);
    form.querySelector('input[type="search"]').addEventListener('input', function () {
        clearTimeout(timer);
        timer = setTimeout(load, 250);
    });

    document.querySelectorAll('[data-tab]').forEach(function (a) {
        a.addEventListener('click', function (e) {
            e.preventDefault();
            tabInput.value = a.getAttribute('data-tab');
            document.querySelectorAll('[data-tab]').forEach(function (t) {
                if (t === a) t.setAttribute('aria-current', 'page'); else t.removeAttribute('aria-current');
            });
            load();
        });
    });
})();

/* Плеер пака: по нажатию на превью вместо него вставляется плеер YouTube (без cookie, только сцена) */
(function () {
    'use strict';
    document.querySelectorAll('[data-embed]').forEach(function (poster) {
        poster.addEventListener('click', function (e) {
            e.preventDefault();
            var frame = document.createElement('iframe');
            frame.src = poster.getAttribute('data-embed');
            frame.title = poster.getAttribute('data-embed-title');
            frame.allow = 'autoplay; encrypted-media; picture-in-picture';
            frame.allowFullscreen = true;
            poster.replaceWith(frame);
        });
    });
})();
