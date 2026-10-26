package com.voicelab.controllers;

import java.io.IOException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Время сервера для сверки часов (день 22): GET /api/time → {"now": миллисекунды}.
 * Клиент (clock-sync.js) спрашивает его несколько раз и вычисляет поправку своих часов: команды «играть с момента T»
 * от RoundService приходят во времени сервера, а часы телефона или другого компьютера могут спешить на секунды.
 * Ответ крошечный и не кешируется; вход не нужен — время не секрет.
 */
@WebServlet("/api/time")
public class TimeServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        long now = System.currentTimeMillis();
        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write("{\"now\":" + now + "}");
    }
}
