/*
 * VoiceLab — светлая и тёмная тема (день 8).
 * Подключается в <head> без defer: тема ставится на <html> до отрисовки страницы.
 * Выбор хранится в localStorage; по умолчанию — тёмная тема.
 */
(function () {
    'use strict';

    var KEY = 'voicelab.theme';
    var root = document.documentElement;

    function stored() {
        try {
            return localStorage.getItem(KEY);
        } catch (e) {
            return null; // хранилище может быть запрещено (приватный режим)
        }
    }

    function apply(theme) {
        root.setAttribute('data-theme', theme === 'light' ? 'light' : 'dark');
    }

    apply(stored());

    document.addEventListener('DOMContentLoaded', function () {
        var buttons = document.querySelectorAll('[data-theme-toggle]');

        function refreshIcons() {
            var light = root.getAttribute('data-theme') === 'light';
            buttons.forEach(function (b) {
                // Значок показывает тему, на которую переключит кнопка: луна — тёмная, солнце — светлая
                var use = b.querySelector('use');
                if (use) {
                    var href = use.getAttribute('href') || '';
                    use.setAttribute('href', href.replace(/#i-(sun|moon)$/, light ? '#i-moon' : '#i-sun'));
                }
                b.title = light ? 'Тёмная тема' : 'Светлая тема';
                b.setAttribute('aria-label', b.title);
            });
        }

        buttons.forEach(function (b) {
            b.addEventListener('click', function () {
                var next = root.getAttribute('data-theme') === 'light' ? 'dark' : 'light';
                apply(next);
                try {
                    localStorage.setItem(KEY, next);
                } catch (e) {
                    // тема переключится, но не запомнится
                }
                refreshIcons();
            });
        });
        refreshIcons();
    });
})();
