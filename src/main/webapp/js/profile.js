/*
 * VoiceLab — предпросмотр аватара и цвета игрока в профиле (день 8).
 * Меняет строку «Как вас видят в лобби» сразу при выборе, до сохранения;
 * цвет перекрашивает и сетку аватаров.
 */
(function () {
    'use strict';

    var previews = document.querySelectorAll('[data-profile-preview] .avatar');
    if (!previews.length) return;
    var tinted = document.querySelectorAll('[data-profile-preview] .avatar, .avatar-grid .avatar');

    document.querySelectorAll('input[name="avatar"]').forEach(function (radio) {
        radio.addEventListener('change', function () {
            previews.forEach(function (a) {
                var use = a.querySelector('use');
                var href = use.getAttribute('href') || '';
                use.setAttribute('href', href.replace(/#av-[a-z]+$/, '#av-' + radio.value));
            });
        });
    });

    document.querySelectorAll('input[name="playerColor"]').forEach(function (radio) {
        radio.addEventListener('change', function () {
            // Значение — из фиксированного списка цветов (#rrggbb), формат проверяем на всякий случай
            if (/^#[0-9a-f]{6}$/i.test(radio.value)) {
                tinted.forEach(function (a) { a.style.setProperty('--player', radio.value); });
            }
        });
    });
})();
