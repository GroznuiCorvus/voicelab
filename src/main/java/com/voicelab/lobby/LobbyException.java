package com.voicelab.lobby;

/** Действие в лобби нарушает правила; текст сообщения показывается игроку как есть. */
public class LobbyException extends RuntimeException {

    public LobbyException(String message) {
        super(message);
    }
}
