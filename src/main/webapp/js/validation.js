/*
 * VoiceLab — проверка форм при вводе (день 8).
 * Правила и тексты ошибок совпадают с Validator.java; сервер всё равно проверяет данные сам.
 *
 * Атрибуты полей:
 *   required                 — поле обязательно (текст ошибки — data-required-message)
 *   data-rule="username|email|password" — проверка формата
 *   data-check="username|email"         — проверка занятости через /api/check
 *   data-match="id"          — значение должно совпасть с полем id (повтор пароля)
 *   data-strength            — индикатор надёжности пароля
 * Форма с атрибутом data-validate не отправляется, пока есть ошибки.
 */
(function () {
    'use strict';

    var ctx = document.body.getAttribute('data-ctx') || '';
    var CHECK_DELAY_MS = 400;

    var RULES = {
        username: {
            test: function (v) { return /^[A-Za-z\p{Script=Cyrillic}0-9_]{3,50}$/u.test(v); }, // латиница, кириллица, цифры, _
            message: 'Логин: от 3 до 50 символов — буквы, цифры и знак _'
        },
        email: {
            test: function (v) { return v.length <= 100 && /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(v); },
            message: 'Введите корректный email, например name@mail.com'
        },
        password: {
            test: function (v) {
                return v.length >= 6 && v.length <= 100 && /\p{L}/u.test(v) && /\p{Nd}/u.test(v);
            },
            message: 'Пароль: не меньше 6 символов, хотя бы одна буква и одна цифра'
        }
    };

    var OK_TEXT = { username: 'Логин свободен', email: 'Email свободен' };

    // ======================== Отображение ошибок ========================

    function box(input) {
        return input.closest('.field') || input.parentElement;
    }

    function setState(input, state, message) {
        var field = box(input);
        field.classList.toggle('has-error', state === 'error');
        field.classList.toggle('is-ok', state === 'ok');
        field.querySelectorAll('.field-error, .field-ok').forEach(function (el) { el.remove(); });
        if (state && message) {
            var span = document.createElement('span');
            span.className = state === 'error' ? 'field-error' : 'field-ok';
            span.textContent = message; // textContent — без вставки HTML
            var meter = field.querySelector('.strength');
            field.insertBefore(span, meter ? meter.nextSibling : null);
        }
    }

    // ======================== Проверка одного поля ========================

    /** Текст ошибки или пустая строка (без запроса к серверу). */
    function localError(input) {
        var value = input.type === 'password' ? input.value : input.value.trim();
        if (input.required && value === '') {
            return input.getAttribute('data-required-message') || 'Заполните это поле';
        }
        if (value === '') {
            return '';
        }
        var rule = RULES[input.getAttribute('data-rule')];
        if (rule && !rule.test(value)) {
            return rule.message;
        }
        var matchId = input.getAttribute('data-match');
        if (matchId) {
            var other = document.getElementById(matchId);
            if (other && other.value !== input.value) {
                return 'Пароли не совпадают';
            }
        }
        if (input._remoteError && input._remoteValue === value) {
            return input._remoteError;
        }
        return '';
    }

    function validate(input) {
        var error = localError(input);
        if (error) {
            setState(input, 'error', error);
        } else if (input._remoteOk && input._remoteValue === input.value.trim()) {
            setState(input, 'ok', input._remoteOk);
        } else {
            setState(input, null);
        }
        return !error;
    }

    // ======================== Занятость логина и email ========================

    function scheduleCheck(input) {
        clearTimeout(input._timer);
        var field = input.getAttribute('data-check');
        var value = input.value.trim();
        if (localError(input) || value === '') {
            return;
        }
        input._timer = setTimeout(function () {
            var seq = (input._seq || 0) + 1;
            input._seq = seq;
            fetch(ctx + '/api/check?field=' + encodeURIComponent(field) + '&value=' + encodeURIComponent(value),
                { headers: { 'Accept': 'application/json' }, credentials: 'same-origin' })
                .then(function (r) { return r.ok ? r.json() : null; })
                .then(function (data) {
                    // Пока шёл запрос, пользователь мог изменить значение — старый ответ не нужен
                    if (!data || seq !== input._seq || input.value.trim() !== value) {
                        return;
                    }
                    input._remoteValue = value;
                    input._remoteError = data.valid && !data.available ? data.message : '';
                    input._remoteOk = data.valid && data.available ? OK_TEXT[field] : '';
                    validate(input);
                })
                .catch(function () {
                    // Сеть недоступна — не мешаем, сервер проверит при отправке
                });
        }, CHECK_DELAY_MS);
    }

    // ======================== Надёжность пароля ========================

    function strength(value) {
        if (!value) return 0;
        var score = 0;
        if (value.length >= 8) score++;
        if (value.length >= 12) score++;
        if (/\p{Ll}/u.test(value) && /\p{Lu}/u.test(value)) score++;
        if (/\p{Nd}/u.test(value)) score++;
        if (/[^\p{L}\p{Nd}]/u.test(value)) score++;
        return score <= 2 ? 1 : score === 3 ? 2 : 3;
    }

    var STRENGTH_TEXT = ['', 'Слабый пароль', 'Средний пароль', 'Надёжный пароль'];

    function attachMeter(input) {
        var meter = document.createElement('div');
        meter.className = 'strength';
        meter.innerHTML = '<span></span><span></span><span></span><small></small>';
        input.insertAdjacentElement('afterend', meter);
        var update = function () {
            var level = strength(input.value);
            meter.setAttribute('data-level', String(level));
            meter.querySelector('small').textContent = STRENGTH_TEXT[level];
        };
        input.addEventListener('input', update);
        update();
    }

    // ======================== Подключение к полям ========================

    var inputs = document.querySelectorAll('[data-rule], [data-check], [data-match], form[data-validate] [required]');

    inputs.forEach(function (input) {
        input.addEventListener('blur', function () {
            input._touched = true;
            validate(input);
        });
        input.addEventListener('input', function () {
            if (input._touched || box(input).classList.contains('has-error')) {
                validate(input);
            }
            if (input.hasAttribute('data-check')) {
                scheduleCheck(input);
            }
            // Повтор пароля перепроверяется, когда меняется сам пароль
            document.querySelectorAll('[data-match="' + input.id + '"]').forEach(function (m) {
                if (m.value) validate(m);
            });
        });
        if (input.hasAttribute('data-strength')) {
            attachMeter(input);
        }
    });

    document.querySelectorAll('form[data-validate]').forEach(function (form) {
        form.addEventListener('submit', function (e) {
            var firstBad = null;
            form.querySelectorAll('[data-rule], [data-check], [data-match], [required]').forEach(function (input) {
                input._touched = true;
                if (!validate(input) && !firstBad) {
                    firstBad = input;
                }
            });
            if (firstBad) {
                e.preventDefault();
                firstBad.focus();
            }
        });
    });
})();
