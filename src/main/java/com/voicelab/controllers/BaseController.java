package com.voicelab.controllers;

import com.voicelab.models.User;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.Validator;

import java.io.IOException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Общая основа контроллеров с ответами в JSON (день 23): текущий пользователь, разбор числовых параметров,
 * ответ JSON и ошибка в виде {"error": "текст"}. Раньше эти методы были скопированы в каждый контроллер.
 * Права по-прежнему проверяет каждый контроллер сам — здесь только общие инструменты.
 */
public abstract class BaseController extends HttpServlet {

    private static final long serialVersionUID = 1L;

    /**
     * Пользователь из сессии с учётом решений администратора.
     * @param req запрос
     * @return вошедший пользователь или null
     */
    protected static User currentUser(HttpServletRequest req) {
        return AuthController.currentUser(req);
    }

    /**
     * Положительный ID из параметра запроса (1–9 цифр).
     * @param value значение параметра, может быть null
     * @return число или null, если это не ID
     */
    protected static Integer id(String value) {
        String v = Validator.clean(value);
        return v.matches("\\d{1,9}") ? Integer.valueOf(v) : null;
    }

    /**
     * Ответ JSON с кодом 200; ответы API не кешируются.
     * @param resp ответ
     * @param body готовый JSON
     * @throws IOException ошибка записи ответа
     */
    protected static void json(HttpServletResponse resp, String body) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(body);
    }

    /**
     * Ошибка для страницы: код HTTP и {"error": "текст для человека"}.
     * @param resp ответ
     * @param status код HTTP (400, 403, 404, 409…)
     * @param message текст ошибки по-русски
     * @throws IOException ошибка записи ответа
     */
    protected static void error(HttpServletResponse resp, int status, String message) throws IOException {
        resp.setStatus(status);
        json(resp, "{\"error\":" + JsonUtil.quote(message) + "}");
    }
}
