/*
 * VoiceLab — голосование и итоги раунда (день 17).
 *   VLVoting.renderVotes(container, round, send)    — кнопки «Версия N»; своя отмечена и недоступна
 *   VLVoting.renderResults(studio, round)            — пьедестал из трёх мест, список и таблица лидеров лобби
 * Голос отправляется по WebSocket ({"type":"vote","version":N}); за себя сервер всё равно не примет.
 * Имена выводятся через textContent.
 */
(function () {
    'use strict';

    function renderVotes(grid, round, send) {
        grid.replaceChildren();
        for (var i = 0; i < round.versions; i++) {
            var b = document.createElement('button');
            b.type = 'button';
            b.className = 'vote-card' + (round.myVote === i ? ' is-chosen' : '');
            b.setAttribute('aria-pressed', String(round.myVote === i));
            var own = round.mine === i;
            b.disabled = own;
            b.innerHTML = '<span class="vote-num num"></span><span class="vote-text"></span>';
            b.querySelector('.vote-num').textContent = String(i + 1);
            b.querySelector('.vote-text').textContent = own ? 'Ваша версия' : round.myVote === i ? 'Ваш голос' : 'Версия ' + (i + 1);
            (function (n) { b.addEventListener('click', function () { send({ type: 'vote', version: n }); }); })(i);
            grid.append(b);
        }
    }

    function person(studio, p, extra) {
        var li = document.createElement('li');
        li.innerHTML = '<span class="avatar"><svg aria-hidden="true"><use href="' + studio.data.ctx + '/img/icons.svg#av-' + p.avatar + '"/></svg></span>'
            + '<span class="grow"><b></b><small></small></span><span class="num points"></span>';
        li.querySelector('.avatar').style.setProperty('--player', p.color);
        li.querySelector('b').textContent = p.name + (p.id === studio.data.me ? ' (вы)' : '');
        li.querySelector('small').textContent = extra.sub;
        li.querySelector('.points').textContent = extra.points;
        return li;
    }

    function plural(n, one, few, many) {
        var m10 = n % 10, m100 = n % 100;
        return n + ' ' + (m10 === 1 && m100 !== 11 ? one : m10 >= 2 && m10 <= 4 && (m100 < 10 || m100 >= 20) ? few : many);
    }

    function renderResults(studio, round, root) {
        var res = round.results, podium = root.querySelector('[data-podium]'), list = root.querySelector('[data-results-list]');
        podium.replaceChildren();
        list.replaceChildren();
        // пьедестал: второе место слева, первое в центре, третье справа
        var top = res.podium.filter(function (p) { return p.place <= 3; }).slice(0, 3);
        [1, 0, 2].forEach(function (i, k) {
            var p = top[i];
            if (!p) return;
            var li = document.createElement('li');
            li.className = 'step step-' + p.place;
            li.style.setProperty('--player', p.color);
            li.style.animationDelay = (k * 0.25) + 's';
            li.innerHTML = '<span class="avatar avatar-lg"><svg aria-hidden="true"><use href="' + studio.data.ctx + '/img/icons.svg#av-' + p.avatar + '"/></svg></span>'
                + '<b></b><small></small><span class="block num"></span>';
            li.querySelector('.avatar').style.setProperty('--player', p.color);
            li.querySelector('b').textContent = p.name;
            li.querySelector('small').textContent = 'версия ' + p.version + ' · ' + plural(p.votes, 'голос', 'голоса', 'голосов');
            li.querySelector('.block').textContent = p.place;
            podium.append(li);
        });
        res.podium.forEach(function (p) {
            list.append(person(studio, p, {
                sub: p.place + ' место · версия ' + p.version + ' · ' + plural(p.votes, 'голос', 'голоса', 'голосов') + (p.complete ? ' · записал все реплики' : ''),
                points: '+' + p.points
            }));
        });
        var board = root.querySelector('[data-leaderboard]');
        board.replaceChildren();
        res.leaderboard.forEach(function (p) {
            board.append(person(studio, p, { sub: plural(p.rounds, 'раунд', 'раунда', 'раундов'), points: plural(p.total, 'очко', 'очка', 'очков') }));
        });
    }

    window.VLVoting = { renderVotes: renderVotes, renderResults: renderResults };
})();
