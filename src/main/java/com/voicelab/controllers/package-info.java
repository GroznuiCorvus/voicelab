/**
 * Контроллеры — сервлеты страниц и API, WebSocket лобби и уведомлений.
 * <p>Контроллер разбирает запрос, проверяет права на сервере, вызывает DAO и сервисы и отдаёт страницу JSP или JSON.
 * Контроллеры с ответами в JSON наследуют {@link com.voicelab.controllers.BaseController} (день 23).
 * Адреса: страницы — /home, /packs/*, /lobby/*, /studio/*, /results/*, /replay/*, /admin;
 * API — /api/*; WebSocket — /ws/lobby/{код} и /ws/notifications.
 */
package com.voicelab.controllers;
