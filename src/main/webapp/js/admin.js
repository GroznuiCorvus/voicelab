/*
 * VoiceLab — панель администратора (день 20).
 *   - «Заблокировать» открывает окно со сроком и причиной (<dialog>), форма уходит на /admin/users/block;
 *   - смена роли отправляется сразу при выборе в списке (без скрипта — кнопкой «Сменить»);
 *   - опасные действия (закрыть лобби, отклонить жалобы) спрашивают подтверждение.
 * Права проверяет сервер: раздел /admin открыт только администратору.
 */
(function () {
    'use strict';

    var dialog = document.querySelector('[data-block-dialog]');
    document.querySelectorAll('[data-block]').forEach(function (b) {
        b.addEventListener('click', function () {
            dialog.querySelector('[data-block-id]').value = b.getAttribute('data-block');
            dialog.querySelector('[data-block-name]').textContent = b.getAttribute('data-name');
            dialog.querySelector('textarea').value = '';
            dialog.showModal();
            dialog.querySelector('textarea').focus();
        });
    });
    if (dialog) dialog.querySelector('[data-dialog-close]').addEventListener('click', function () { dialog.close(); });

    document.querySelectorAll('[data-autosubmit]').forEach(function (sel) {
        var form = sel.form;
        form.querySelector('[data-no-js]').hidden = true;
        sel.addEventListener('change', function () { form.submit(); });
    });

    document.querySelectorAll('[data-confirm]').forEach(function (b) {
        b.addEventListener('click', function (e) {
            if (!window.confirm(b.getAttribute('data-confirm'))) e.preventDefault();
        });
    });
})();
