package com.voicelab.controllers;

import com.voicelab.util.JsonUtil;

import java.io.IOException;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import javax.websocket.ClientEndpointConfig;
import javax.websocket.CloseReason;
import javax.websocket.ContainerProvider;
import javax.websocket.Endpoint;
import javax.websocket.EndpointConfig;
import javax.websocket.MessageHandler;
import javax.websocket.Session;

/**
 * WebSocket-клиент «как браузер» для проверочных страниц (день 17): подключается с cookie сессии,
 * складывает сообщения в очередь и ждёт нужное ({"type":"round"} с условием, ошибку и т.п.).
 */
final class TestWsClient extends Endpoint {

    static final long WAIT_MS = 5000;

    private final BlockingQueue<Map<String, Object>> inbox = new LinkedBlockingQueue<>();
    private final CountDownLatch closed = new CountDownLatch(1);
    private volatile int closeCode = -1;
    private Session session;

    @SuppressWarnings("unchecked")
    static TestWsClient open(String url, String cookie) throws Exception {
        TestWsClient c = new TestWsClient();
        ClientEndpointConfig config = ClientEndpointConfig.Builder.create().configurator(new ClientEndpointConfig.Configurator() {
            @Override
            public void beforeRequest(Map<String, List<String>> headers) {
                if (cookie != null) headers.put("Cookie", Collections.singletonList(cookie));
            }
        }).build();
        c.session = ContainerProvider.getWebSocketContainer().connectToServer(c, config, new URI(url));
        return c;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void onOpen(Session s, EndpointConfig config) {
        s.addMessageHandler(new MessageHandler.Whole<String>() {
            @Override
            public void onMessage(String text) {
                inbox.add((Map<String, Object>) JsonUtil.parse(text));
            }
        });
    }

    @Override
    public void onClose(Session s, CloseReason reason) {
        closeCode = reason.getCloseCode().getCode();
        closed.countDown();
    }

    void send(String json) throws IOException {
        session.getBasicRemote().sendText(json);
    }

    /** Ждёт сообщение нужного типа, подходящее под условие (остальные пропускает). */
    Map<String, Object> await(String type, Predicate<Map<String, Object>> condition) throws InterruptedException {
        long until = System.currentTimeMillis() + WAIT_MS;
        while (System.currentTimeMillis() < until) {
            Map<String, Object> m = inbox.poll(until - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
            if (m == null) break;
            if (type.equals(m.get("type")) && condition.test(m)) return m;
        }
        return null;
    }

    /** Ждёт сообщение раунда в нужной фазе. */
    Map<String, Object> phase(String phase) throws InterruptedException {
        return await("round", m -> phase.equals(m.get("phase")));
    }

    /** Ждёт сообщение об ошибке; @return текст или null. */
    String error() throws InterruptedException {
        Map<String, Object> m = await("error", x -> true);
        return m == null ? null : (String) m.get("message");
    }

    /** Код, с которым сервер закрыл соединение (ждёт до WAIT_MS); -1 — не закрыл (день 20). */
    int closedWith() throws InterruptedException {
        closed.await(WAIT_MS, TimeUnit.MILLISECONDS);
        return closeCode;
    }

    void drain() {
        inbox.clear();
    }

    void close() {
        try {
            if (session != null && session.isOpen()) session.close();
        } catch (IOException ignored) {
            // уже закрыто
        }
    }
}
