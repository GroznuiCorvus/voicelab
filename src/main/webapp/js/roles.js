/*
 * VoiceLab — выбор ролей в лобби, режим «По ролям» (день 18).
 * Состояние приходит от lobby.js (событие vllobby:state): персонажи пака и кто их взял (characters[].player).
 *   - игрок берёт свободную роль сам — кто первый; взяв другую, освобождает прежнюю;
 *   - ведущий отдаёт любую роль любому игроку или делает её свободной, «Случайно» раздаёт роли заново;
 *   - кто не выбрал роль, при начале игры получит свободного персонажа; кому не хватило — смотрит зрителем;
 *     персонаж без игрока звучит оригинальным голосом.
 * Решает сервер (LobbyState, RoleAssignmentService): если роль уже заняли, придёт сообщение об ошибке.
 */
(function () {
    'use strict';

    var panel = document.querySelector('[data-roles]');
    if (!panel) return;
    var $ = function (sel) { return panel.querySelector(sel); };
    var send = null;

    document.addEventListener('vllobby:state', function (e) {
        var state = e.detail.state, me = e.detail.me;
        send = e.detail.send;
        var character = state.settings.mode === 'CHARACTER' && state.settings.packId != null;
        panel.hidden = !character;
        if (!character) return;

        var host = state.hostId === me, locked = state.started;
        var players = state.players.filter(function (p) { return p.role === 'PLAYER'; });
        var byId = {};
        state.players.forEach(function (p) { byId[p.id] = p; });
        var meIsPlayer = !!byId[me] && byId[me].role === 'PLAYER';

        var list = $('[data-role-list]');
        list.replaceChildren();
        state.characters.forEach(function (c) {
            var owner = c.player == null ? null : byId[c.player];
            var li = document.createElement('li');
            li.style.setProperty('--player', c.color);
            li.className = c.player === me ? 'is-mine' : '';
            li.innerHTML = '<span class="char-dot" aria-hidden="true"></span><span class="grow"><b></b><small></small></span>'
                + '<span class="role-owner"></span><span class="role-actions"></span>';
            li.querySelector('b').textContent = c.name;
            li.querySelector('small').textContent = c.lines + ' ' + plural(c.lines, 'реплика', 'реплики', 'реплик');
            li.querySelector('.role-owner').textContent = owner ? owner.name + (owner.id === me ? ' (вы)' : '') : 'свободна — звучит оригинал';
            var actions = li.querySelector('.role-actions');

            if (host && !locked) {
                // ведущий: выбор игрока для роли
                var sel = document.createElement('select');
                sel.setAttribute('aria-label', 'Кто озвучивает: ' + c.name);
                sel.add(new Option('Свободна', ''));
                players.forEach(function (p) { sel.add(new Option(p.name, String(p.id))); });
                sel.value = c.player == null ? '' : String(c.player);
                sel.addEventListener('change', function () {
                    send({ type: 'assignRole', character: c.id, player: sel.value ? +sel.value : null });
                });
                actions.append(sel);
            } else if (meIsPlayer && !locked) {
                if (c.player == null) actions.append(button('Взять роль', function () { send({ type: 'claimRole', character: c.id }); }));
                else if (c.player === me) actions.append(button('Отказаться', function () { send({ type: 'releaseRole' }); }));
            }
            list.append(li);
        });

        var taken = state.characters.filter(function (c) { return c.player != null; }).length;
        $('[data-roles-count]').textContent = 'занято ' + taken + ' из ' + state.characters.length;
        $('[data-roles-random]').hidden = !host || locked;
        var extra = players.length - state.characters.length;
        $('[data-roles-hint]').textContent = locked ? 'Роли меняются между раундами.'
            : extra > 0 ? 'Игроков больше, чем персонажей: ' + extra + ' без роли посмотрят раунд зрителями.'
            : extra < 0 ? 'Персонажей больше, чем игроков: свободные роли прозвучат оригинальным голосом.'
            : 'Кто не выбрал роль, при начале получит свободного персонажа.';
    });

    $('[data-roles-random]').addEventListener('click', function () { if (send) send({ type: 'randomRoles' }); });

    function button(text, onClick) {
        var b = document.createElement('button');
        b.type = 'button';
        b.className = 'btn btn-sm';
        b.textContent = text;
        b.addEventListener('click', onClick);
        return b;
    }

    function plural(n, one, few, many) {
        var m10 = n % 10, m100 = n % 100;
        return m10 === 1 && m100 !== 11 ? one : m10 >= 2 && m10 <= 4 && (m100 < 10 || m100 >= 20) ? few : many;
    }
})();
