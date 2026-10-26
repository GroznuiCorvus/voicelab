/*
 * VoiceLab — страница лобби (день 13).
 * Получает состояние лобби по WebSocket (ws-client.js) и рисует его: игроки, ведущий, «Готов», настройки, чат.
 * Права проверяет сервер: если не ведущий всё-таки отправит настройки, придёт сообщение об ошибке.
 * Всё, что пишут игроки (ники, чат), выводится через textContent — HTML из сообщений не выполняется.
 * Панель ролей режима «По ролям» рисует roles.js (день 18) — по событию vllobby:state после каждой отрисовки.
 */
(function () {
    'use strict';

    var root = document.querySelector('[data-lobby]');
    if (!root) return;
    var ctx = root.getAttribute('data-ctx') || '';
    var code = root.getAttribute('data-code');
    var me = +root.getAttribute('data-me');
    var icons = ctx + '/img/icons.svg';
    var $ = function (sel) { return root.querySelector(sel); };
    var state = null, revealed = false, errorTimer = 0, applying = false;

    var MODE_HINT = {
        PARALLEL: 'Все озвучивают одну сцену, не слыша друг друга, потом смотрят все версии и голосуют за лучшую.',
        CHARACTER: 'Каждый берёт персонажа и озвучивает его по очереди, как в диалоге, — получается одна общая озвучка сцены, без голосования.'
    };

    var socket = VLSocket(VLSocket.url(ctx + '/ws/lobby/' + encodeURIComponent(code)), {
        onMessage: function (msg) {
            if (msg.type === 'state') {
                // игра только что началась — все переходят в студию записи; кто вернулся в лобби позже, видит ссылку
                var justStarted = state && !state.started && msg.started && msg.roundId;
                state = msg;
                render();
                if (justStarted) location.href = ctx + '/studio/' + msg.roundId;
            }
            else if (msg.type === 'error') showError(msg.message);
            else if (msg.type === 'kicked') showError('Ведущий исключил вас из лобби');
            else document.dispatchEvent(new CustomEvent('vllobby:message', { detail: msg }));   // например, «invited» (день 20)
        },
        onStatus: function (status, detail) {
            var pill = $('[data-connection]');
            pill.className = 'pill' + (status === 'open' ? ' pill-positive' : status === 'retry' ? ' pill-warning' : ' pill-negative');
            pill.textContent = status === 'open' ? 'На связи'
                : status === 'retry' ? 'Нет связи, повтор через ' + detail.delay / 1000 + ' с'
                : status === 'lost' ? 'Связь потеряна — обновите страницу'
                : detail && detail.reason ? detail.reason : 'Отключено';
            if (status === 'closed' && detail && detail.code === 1000 && detail.reason === 'Вы вышли из лобби') location.href = ctx + '/home';
        }
    });

    function send(obj) {
        if (!socket.send(obj)) showError('Нет связи с сервером — подождите, идёт переподключение');
    }

    function showError(text) {
        var el = $('[data-error]');
        el.textContent = text;
        el.hidden = false;
        clearTimeout(errorTimer);
        errorTimer = setTimeout(function () { el.hidden = true; }, 5000);
    }

    // ======================== Отрисовка состояния ========================

    function render() {
        var s = state.settings, host = state.hostId === me;
        var mine = state.players.filter(function (p) { return p.id === me; })[0];

        // Код: в режиме стримера — точками, пока не нажать «Показать код»
        var hide = s.streamerMode && !revealed;
        $('[data-code-value]').textContent = hide ? '••••••' : state.code;
        $('[data-code-reveal]').hidden = !s.streamerMode;
        $('[data-code-reveal]').textContent = revealed ? 'Скрыть код' : 'Показать код';

        // Игроки
        var list = $('[data-players]');
        list.replaceChildren();
        state.players.forEach(function (p) {
            var li = document.createElement('li');
            li.style.setProperty('--player', p.color);
            li.className = p.connected ? '' : 'is-away';
            li.innerHTML = '<span class="avatar"><svg aria-hidden="true"><use href="' + icons + '#av-' + p.avatar + '"/></svg></span>'
                + '<span class="grow"><b></b><small></small></span><span class="badges"></span>';
            li.querySelector('.avatar').style.setProperty('--player', p.color);   // у .avatar свой цвет по умолчанию
            li.querySelector('b').textContent = p.name + (p.id === me ? ' (вы)' : '');
            li.querySelector('small').textContent = p.role === 'SPECTATOR' ? 'зритель — смотрит и голосует'
                : !p.connected ? 'переподключается…' : (p.ready ? 'готов' : 'не готов') + roleOf(p.id);
            var badges = li.querySelector('.badges');
            if (p.host) badges.append(pill('Ведущий', ''));
            if (p.role === 'PLAYER') badges.append(pill(p.ready ? 'Готов' : 'Ждём', p.ready ? 'pill-positive' : ''));
            if (host && p.id !== me) {
                var kick = document.createElement('button');
                kick.type = 'button';
                kick.className = 'btn btn-ghost btn-sm';
                kick.textContent = 'Исключить';
                kick.addEventListener('click', function () {
                    if (confirm('Исключить ' + p.name + ' из лобби? Вернуться он не сможет.')) send({ type: 'kick', id: p.id });
                });
                badges.append(kick);
            }
            list.append(li);
        });
        var players = state.players.filter(function (p) { return p.role === 'PLAYER'; }).length;
        var viewers = state.players.length - players;
        $('[data-player-count]').textContent = players + ' из ' + s.maxPlayers + (viewers ? ', зрителей: ' + viewers : '');

        // Кнопки «Готов» и «Начать»
        var ready = $('[data-ready]');
        ready.hidden = !mine || mine.role !== 'PLAYER' || state.started;
        if (mine) {
            ready.setAttribute('aria-pressed', String(mine.ready));
            ready.textContent = mine.ready ? 'Отменить «Готов»' : 'Готов';
        }
        var start = $('[data-start]');
        start.hidden = !host || state.started;
        start.disabled = !state.canStart;
        $('[data-start-hint]').textContent = state.started ? '' : state.canStart ? (host ? 'Все готовы — можно начинать' : 'Все готовы — ведущий начинает игру')
            : state.startProblem || '';

        // Настройки: ведущий меняет, остальные видят
        var form = $('[data-settings]');
        applying = true;
        form.querySelectorAll('input, select').forEach(function (el) { el.disabled = !host || state.started; });
        form.querySelector('[name=mode][value=' + s.mode + ']').checked = true;
        form.querySelector('[name=packId]').value = s.packId == null ? '' : String(s.packId);
        form.querySelector('[name=streamerMode]').checked = s.streamerMode;
        applying = false;
        $('[data-mode-hint]').textContent = MODE_HINT[s.mode];
        var hostName = (state.players.filter(function (p) { return p.host; })[0] || {}).name;
        $('[data-settings-who]').textContent = host ? 'вы ведущий' : hostName ? 'выбирает ' + hostName : '';

        // Чат
        var chat = $('[data-chat]'), atBottom = chat.scrollTop + chat.clientHeight >= chat.scrollHeight - 4;
        chat.replaceChildren();
        state.chat.forEach(function (m) {
            var li = document.createElement('li');
            if (m.system) {
                li.className = 'is-system';
                li.textContent = m.text;
            } else {
                li.style.setProperty('--player', m.color);
                var who = document.createElement('b');
                who.textContent = m.name;
                var text = document.createElement('span');
                text.textContent = m.text;          // textContent: «<script>» в чате останется текстом
                li.append(who, ' ', text);
            }
            var time = document.createElement('time');
            time.textContent = m.time;
            li.prepend(time);
            chat.append(li);
        });
        if (atBottom) chat.scrollTop = chat.scrollHeight;

        $('[data-started]').hidden = !state.started;
        if (state.roundId) $('[data-started] a').href = ctx + '/studio/' + state.roundId;
        document.dispatchEvent(new CustomEvent('vllobby:state', { detail: { state: state, me: me, send: send } }));
    }

    /** «По ролям»: какого персонажа взял игрок. */
    function roleOf(id) {
        if (state.settings.mode !== 'CHARACTER') return '';
        var c = state.characters.filter(function (x) { return x.player === id; })[0];
        return c ? ' · ' + c.name : ' · без роли';
    }

    function pill(text, cls) {
        var s = document.createElement('span');
        s.className = 'pill ' + cls;
        s.textContent = text;
        return s;
    }

    // ======================== Действия ========================

    $('[data-ready]').addEventListener('click', function () {
        var mine = state && state.players.filter(function (p) { return p.id === me; })[0];
        if (mine) send({ type: 'ready', ready: !mine.ready });
    });
    $('[data-start]').addEventListener('click', function () { send({ type: 'start' }); });
    $('[data-leave]').addEventListener('click', function () {
        if (confirm('Выйти из лобби? Место освободится.')) send({ type: 'leave' });
    });
    $('[data-code-reveal]').addEventListener('click', function () { revealed = !revealed; render(); });
    $('[data-copy]').addEventListener('click', function () {
        var link = location.origin + ctx + '/lobby/' + code;
        var done = function () { $('[data-copy]').textContent = 'Ссылка скопирована'; setTimeout(function () { $('[data-copy]').textContent = 'Скопировать приглашение'; }, 2000); };
        if (navigator.clipboard) navigator.clipboard.writeText(link).then(done, function () { prompt('Ссылка-приглашение:', link); });
        else prompt('Ссылка-приглашение:', link);
    });

    $('[data-settings]').addEventListener('change', function () {
        if (applying) return;
        var f = $('[data-settings]');
        send({
            type: 'settings',
            mode: f.querySelector('[name=mode]:checked').value,
            packId: f.querySelector('[name=packId]').value ? +f.querySelector('[name=packId]').value : null,
            streamerMode: f.querySelector('[name=streamerMode]').checked
        });
    });

    $('[data-chat-form]').addEventListener('submit', function (e) {
        e.preventDefault();
        var input = $('#chat-text');
        if (!input.value.trim()) return;
        send({ type: 'chat', text: input.value });
        input.value = '';
    });
})();
