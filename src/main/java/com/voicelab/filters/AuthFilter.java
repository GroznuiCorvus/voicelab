package com.voicelab.filters;

import com.voicelab.controllers.AuthController;
import com.voicelab.models.User;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Контроль доступа к закрытым страницам.
 * Без входа — перенаправление на /login (после входа пользователь вернётся обратно).
 * Раздел /admin — только для роли ADMIN, остальным ошибка 403.
 */
@WebFilter(urlPatterns = {"/home", "/profile", "/rooms/*", "/packs/*", "/api/packs", "/api/packs/*", "/upload", "/media/*", "/lobby", "/lobby/*", "/api/takes", "/api/takes/*", "/api/rounds/*", "/results/*", "/api/latency", "/studio/*", "/admin/*"})
public class AuthFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        User user = AuthController.currentUser(req);
        if (user == null) {
            String target = req.getRequestURI().substring(req.getContextPath().length());
            if (req.getQueryString() != null) {
                target += "?" + req.getQueryString();
            }
            resp.sendRedirect(req.getContextPath() + "/login?redirect="
                    + URLEncoder.encode(target, StandardCharsets.UTF_8.name()));
            return;
        }

        if (req.getServletPath().startsWith("/admin") && !user.isAdmin()) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Раздел доступен только администратору");
            return;
        }

        // Закрытые страницы не кешируются: после выхода кнопка «Назад» их не покажет
        resp.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }
}
