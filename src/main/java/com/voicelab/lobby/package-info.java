/**
 * Игра в реальном времени: лобби и раунды в памяти сервера.
 * <p>{@link com.voicelab.lobby.LobbyManager} хранит открытые лобби и подключения WebSocket,
 * {@link com.voicelab.lobby.LobbyState} — состав лобби, ведущего, настройки и роли,
 * {@link com.voicelab.lobby.RoundService} — фазы раунда (запись, просмотр, голосование, итоги) и очередь реплик
 * режима «По ролям». Таймера раунда нет: запись заканчивается, когда все записали свои реплики.
 */
package com.voicelab.lobby;
