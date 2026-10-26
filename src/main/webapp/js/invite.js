/*
 * VoiceLab — «Пригласить» в лобби (день 20).
 * Поиск игроков по началу логина (GET /api/users/search, от 2 символов), кнопка «Пригласить» отправляет
 * по WebSocket лобби {"type":"invite","id":…}; сервер присылает приглашённому уведомление со ссылкой на лобби.
 * Одного и того же игрока можно звать не чаще раза в 30 с — иначе придёт сообщение об ошибке (его показывает lobby.js).
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-invite]');
    if (!root) return;
    var ctx = document.body.getAttribute('data-ctx') || '';
    var $ = function (sel) { return root.querySelector(sel); };
    var input = $('[data-invite-q]'), list = $('[data-invite-list]'), status = $('[data-invite-status]');
    var send = null, members = {}, timer = 0, seq = 0;

    document.addEventListener('vllobby:state', function (e) {
        send = e.detail.send;
        members = {};
        e.detail.state.players.forEach(function (p) { members[p.id] = true; });
    });
    document.addEventListener('vllobby:message', function (e) {
        if (e.detail.type === 'invited') status.textContent = 'Приглашение отправлено: ' + e.detail.name;
    });
    $('[data-invite-form]').addEventListener('submit', function (e) { e.preventDefault(); });

    input.addEventListener('input', function () {
        clearTimeout(timer);
        var q = input.value.trim();
        if (q.length < 2) { list.replaceChildren(); status.textContent = q ? 'Введите хотя бы 2 символа' : ''; return; }
        timer = setTimeout(function () { search(q); }, 250);
    });

    function search(q) {
        var mine = ++seq;
        fetch(ctx + '/api/users/search?q=' + encodeURIComponent(q), { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
            .then(function (r) { return r.json(); })
            .then(function (res) {
                if (mine !== seq) return;                // пришёл ответ на старый запрос
                list.replaceChildren.apply(list, res.items.map(row));
                status.textContent = res.items.length ? '' : 'Игроков с таким логином нет';
            });
    }

    function row(u) {
        var li = document.createElement('li');
        li.innerHTML = '<span class="avatar"><svg aria-hidden="true"><use/></svg></span><b class="grow"></b>';
        li.querySelector('.avatar').style.setProperty('--player', u.color);
        li.querySelector('use').setAttribute('href', ctx + '/img/icons.svg#av-' + u.avatar);
        li.querySelector('b').textContent = u.name;
        if (members[u.id]) {
            var here = document.createElement('span');
            here.className = 'hint';
            here.textContent = 'уже в лобби';
            li.appendChild(here);
        } else {
            var b = document.createElement('button');
            b.type = 'button';
            b.className = 'btn btn-sm';
            b.textContent = 'Пригласить';
            b.addEventListener('click', function () { if (send) send({ type: 'invite', id: u.id }); });
            li.appendChild(b);
        }
        return li;
    }
})();
