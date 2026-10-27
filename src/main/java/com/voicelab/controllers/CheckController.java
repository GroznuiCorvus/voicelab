package com.voicelab.controllers;

import com.voicelab.dao.UserDAO;
import com.voicelab.util.JsonUtil;
import com.voicelab.util.Validator;

import java.io.IOException;
import java.sql.SQLException;
import java.util.logging.Logger;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Проверка логина и email при вводе на форме регистрации (день 8).
 *   {@code GET /api/check?field=username&value=VoiceMaster}
 *   → {"field":"username","valid":true,"available":false,"message":"Такой логин уже занят"}
 * Сначала проверяется формат (те же правила, что в Validator), и только верное значение ищется в БД.
 * Окончательная проверка всё равно выполняется в AuthController при отправке формы.
 */
@WebServlet("/api/check")
public class CheckController extends HttpServlet {

    private static final Logger LOG = Logger.getLogger(CheckController.class.getName());

    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");

        String field = Validator.clean(req.getParameter("field"));
        String value = Validator.clean(req.getParameter("value"));
        try {
            switch (field) {
                case "username": {
                    boolean valid = Validator.isValidUsername(value);
                    boolean available = valid && !userDAO.existsByUsername(value);
                    write(resp, field, valid, available,
                            !valid ? Validator.USERNAME_RULE : available ? "" : Validator.USERNAME_TAKEN);
                    break;
                }
                case "email": {
                    value = value.toLowerCase(); // email хранится в нижнем регистре
                    boolean valid = Validator.isValidEmail(value);
                    boolean available = valid && !userDAO.existsByEmail(value);
                    write(resp, field, valid, available,
                            !valid ? Validator.EMAIL_RULE : available ? "" : Validator.EMAIL_TAKEN);
                    break;
                }
                default:
                    resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    resp.getWriter().write("{\"error\":" + JsonUtil.quote("Неизвестное поле") + "}");
            }
        } catch (SQLException e) {
            LOG.warning("[VoiceLab] /api/check: " + e);
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":" + JsonUtil.quote("Ошибка базы данных") + "}");
        }
    }

    private static void write(HttpServletResponse resp, String field, boolean valid, boolean available,
                              String message) throws IOException {
        resp.getWriter().write("{\"field\":" + JsonUtil.quote(field)
                + ",\"valid\":" + valid
                + ",\"available\":" + available
                + ",\"message\":" + JsonUtil.quote(message) + "}");
    }
}
