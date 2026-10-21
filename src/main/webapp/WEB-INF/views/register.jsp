<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Регистрация"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<div class="auth">
    <section class="auth-intro">
        <h1>Аккаунт для игры и озвучек</h1>
        <p>Организатор создаёт лобби и паки и озвучивает сцены. Гость смотрит, слушает и голосует. На почту придёт 6-значный код, им мы проверим email.</p>
        <%@ include file="/WEB-INF/views/common/showcase_results.jspf" %>
    </section>

    <section class="panel" aria-labelledby="register-title">
        <h2 id="register-title">Регистрация в VoiceLab</h2>
        <p>Это займёт меньше минуты</p>

        <form method="post" action="${ctx}/register" data-validate novalidate>
            <div class="field ${not empty errors.username ? 'has-error' : ''}">
                <label for="username">Логин</label>
                <input id="username" type="text" name="username" value="<c:out value='${username}'/>"
                       maxlength="50" autocomplete="username" required data-required-message="Введите логин"
                       data-rule="username" data-check="username" autofocus>
                <c:if test="${not empty errors.username}"><span class="field-error"><c:out value="${errors.username}"/></span></c:if>
            </div>

            <div class="field ${not empty errors.email ? 'has-error' : ''}">
                <label for="email">Email</label>
                <input id="email" type="email" name="email" value="<c:out value='${email}'/>" maxlength="100"
                       autocomplete="email" required data-required-message="Введите email"
                       data-rule="email" data-check="email">
                <c:if test="${not empty errors.email}"><span class="field-error"><c:out value="${errors.email}"/></span></c:if>
            </div>

            <div class="field ${not empty errors.password ? 'has-error' : ''}">
                <label for="password">Пароль</label>
                <input id="password" type="password" name="password" autocomplete="new-password"
                       required data-required-message="Придумайте пароль" data-rule="password" data-strength>
                <c:if test="${not empty errors.password}"><span class="field-error"><c:out value="${errors.password}"/></span></c:if>
            </div>

            <div class="field ${not empty errors.confirm ? 'has-error' : ''}">
                <label for="confirm">Повторите пароль</label>
                <input id="confirm" type="password" name="confirm" autocomplete="new-password"
                       required data-required-message="Повторите пароль" data-match="password">
                <c:if test="${not empty errors.confirm}"><span class="field-error"><c:out value="${errors.confirm}"/></span></c:if>
            </div>

            <div class="field">
                <label for="role">Кем вы будете</label>
                <select id="role" name="role">
                    <option value="MAIN_USER" ${role != 'GUEST' ? 'selected' : ''}>Организатор: создаю комнаты и озвучиваю</option>
                    <option value="GUEST" ${role == 'GUEST' ? 'selected' : ''}>Гость: смотрю и слушаю</option>
                </select>
            </div>

            <div class="field">
                <label for="voiceTags">Голосовые теги, необязательно</label>
                <input id="voiceTags" type="text" name="voiceTags" value="<c:out value='${voiceTags}'/>"
                       maxlength="255" placeholder="баритон, аниме">
            </div>

            <button type="submit" class="btn btn-primary btn-block">Зарегистрироваться</button>
        </form>

        <p class="form-footer">Уже есть аккаунт? <a href="${ctx}/login">Войти</a></p>
    </section>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
