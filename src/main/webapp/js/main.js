/*
 * VoiceLab — общий скрипт всех страниц (подключается в footer.jsp).
 *  - data-confirm: подтверждение перед удалением и сохранением;
 *  - меню на телефоне: боковая панель открывается на весь экран;
 *  - автоскрытие сообщений об успехе.
 */
(function () {
    'use strict';

    // Форма с data-confirm спрашивает подтверждение перед отправкой
    document.querySelectorAll('form[data-confirm]').forEach(function (form) {
        form.addEventListener('submit', function (e) {
            if (!window.confirm(form.getAttribute('data-confirm'))) {
                e.preventDefault();
            }
        });
    });

    // Кнопка или ссылка с data-confirm (не внутри формы с data-confirm)
    document.querySelectorAll('button[data-confirm], a[data-confirm]').forEach(function (el) {
        el.addEventListener('click', function (e) {
            if (!window.confirm(el.getAttribute('data-confirm'))) {
                e.preventDefault();
            }
        });
    });

    // Меню на телефоне: кнопка в верхней строке открывает боковую панель, Esc и ссылка закрывают
    var sidebar = document.getElementById('sidebar');
    var toggle = document.querySelector('[data-menu-toggle]');
    if (sidebar && toggle) {
        var setOpen = function (open) {
            sidebar.classList.toggle('open', open);
            toggle.setAttribute('aria-expanded', String(open));
            document.body.style.overflow = open ? 'hidden' : '';
        };
        toggle.addEventListener('click', function () { setOpen(!sidebar.classList.contains('open')); });
        sidebar.addEventListener('click', function (e) { if (e.target.closest('a')) setOpen(false); });
        document.addEventListener('keydown', function (e) { if (e.key === 'Escape') setOpen(false); });
        // Кнопка закрытия внутри открытого меню
        var close = document.createElement('button');
        close.type = 'button';
        close.className = 'btn btn-ghost btn-icon menu-toggle sidebar-close';
        close.setAttribute('aria-label', 'Закрыть меню');
        close.innerHTML = toggle.innerHTML.replace('#i-menu', '#i-close');
        close.addEventListener('click', function () { setOpen(false); });
        sidebar.insertBefore(close, sidebar.firstChild);
    }

    // Сообщения об успехе плавно скрываются через 4 секунды
    // Только видимые при загрузке: скрытые блоки (конец записи в студии, «Игра началась» в лобби) показывает и прячет скрипт страницы
    document.querySelectorAll('.notice-success:not([hidden])').forEach(function (notice) {
        setTimeout(function () {
            notice.classList.add('is-hiding');
            setTimeout(function () { notice.remove(); }, 400);
        }, 4000);
    });
})();

/* Суфлёр во фрагменте игры на входе и регистрации: реплики подсвечиваются по очереди (без движения — если система просит) */
(function () {
    'use strict';
    var reduce = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    document.querySelectorAll('[data-prompter]').forEach(function (list) {
        var items = list.querySelectorAll('li');
        if (reduce || items.length < 2) return;
        var i = Array.prototype.findIndex.call(items, function (li) { return li.classList.contains('is-current'); });
        setInterval(function () {
            items[i].classList.remove('is-current');
            i = (i + 1) % items.length;
            items[i].classList.add('is-current');
        }, 2600);
    });
})();
