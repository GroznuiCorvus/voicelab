/*
 * VoiceLab — уведомления (день 20): колокольчик со счётчиком непрочитанных в шапке и всплывающие сообщения.
 * Список — GET /api/notifications; новые приходят сразу по WebSocket /ws/notifications (ws-client.js).
 * Нажатие на уведомление отмечает его прочитанным и открывает ссылку (лобби, пак, озвучка).
 * Текст уведомлений выводится через textContent — HTML из него не выполнится.
 */
(function () {
    'use strict';

    var bell = document.querySelector('[data-bell]');
    if (!bell) return;
    var ctx = document.body.getAttribute('data-ctx') || '';
    var $ = function (sel) { return bell.querySelector(sel); };
    var toggle = $('[data-bell-toggle]'), panel = $('[data-bell-panel]'), list = $('[data-bell-list]');
    var toasts = document.querySelector('[data-toasts]');
    var TOAST_MS = 6000;

    function count(n) {
        var badge = $('[data-bell-count]');
        badge.textContent = n > 99 ? '99+' : n;
        badge.hidden = !n;
        toggle.setAttribute('aria-label', n ? 'Уведомления, непрочитанных: ' + n : 'Уведомления');
    }

    function item(n) {
        var li = document.createElement('li');
        li.className = n.read ? '' : 'is-unread';
        var a = document.createElement(n.link ? 'a' : 'div');
        if (n.link) a.href = ctx + n.link;
        a.className = 'bell-item';
        a.innerHTML = '<span class="bell-text"></span><small></small>';
        a.querySelector('.bell-text').textContent = n.text;
        a.querySelector('small').textContent = n.time;
        a.addEventListener('click', function () { if (!n.read) read(n.id); });
        li.appendChild(a);
        return li;
    }

    function render(items) {
        list.replaceChildren.apply(list, items.map(item));
        $('[data-bell-empty]').hidden = items.length > 0;
    }

    function read(id) {
        return fetch(ctx + '/api/notifications/read', { method: 'POST', credentials: 'same-origin',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: id ? 'id=' + id : '', keepalive: true })
            .then(function (r) { return r.json(); })
            .then(function (res) {
                count(res.unread);
                if (!id) list.querySelectorAll('.is-unread').forEach(function (li) { li.classList.remove('is-unread'); });
            });
    }

    function toast(n) {
        if (!toasts) return;
        var t = document.createElement(n.link ? 'a' : 'div');
        t.className = 'toast';
        if (n.link) t.href = ctx + n.link;
        t.innerHTML = '<svg class="icon" aria-hidden="true"><use href="' + ctx + '/img/icons.svg#i-bell"/></svg><span></span>';
        t.querySelector('span').textContent = n.text;
        t.addEventListener('click', function () { read(n.id); });
        toasts.appendChild(t);
        setTimeout(function () { t.classList.add('is-hiding'); setTimeout(function () { t.remove(); }, 400); }, TOAST_MS);
    }

    // ===== Панель =====
    function open(on) {
        panel.hidden = !on;
        toggle.setAttribute('aria-expanded', String(on));
    }
    toggle.addEventListener('click', function (e) { e.stopPropagation(); open(panel.hidden); });
    document.addEventListener('click', function (e) { if (!bell.contains(e.target)) open(false); });
    document.addEventListener('keydown', function (e) { if (e.key === 'Escape' && !panel.hidden) { open(false); toggle.focus(); } });
    $('[data-bell-read]').addEventListener('click', function () { read(0); });

    fetch(ctx + '/api/notifications', { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
        .then(function (r) { return r.ok ? r.json() : null; })
        .then(function (res) { if (res) { count(res.unread); render(res.items); } });

    // ===== Новые — сразу =====
    VLSocket(VLSocket.url(ctx + '/ws/notifications'), {
        onMessage: function (msg) {
            if (msg.type === 'unread') count(msg.unread);
            if (msg.type === 'notification') {
                count(msg.unread);
                list.prepend(item(msg.item));
                $('[data-bell-empty]').hidden = true;
                toast(msg.item);
            }
        },
        onStatus: function () { /* колокольчик переподключается сам */ }
    });
})();
