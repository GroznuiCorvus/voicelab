<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Вход"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<div class="auth">
    <section class="auth-intro">
        <h1>Озвучивайте видео с друзьями</h1>
        <p>Соберитесь в лобби по коду, озвучьте сцену из фильма реплика за репликой и выберите лучшую версию голосованием. Раунд занимает 5–10 минут.</p>
        <%@ include file="/WEB-INF/views/common/showcase_lobby.jspf" %>
    </section>

    <section class="panel" aria-labelledby="login-title">
        <h2 id="login-title">Вход в VoiceLab</h2>
        <p>По логину или email</p>

        <c:if test="${not empty error}"><div class="notice notice-error" role="alert"><c:out value="${error}"/></div></c:if>
        <c:if test="${not empty message}"><div class="notice notice-success"><c:out value="${message}"/></div></c:if>

        <form method="post" action="${ctx}/login" data-validate novalidate>
            <input type="hidden" name="redirect" value="<c:out value='${redirect}'/>">
            <div class="field">
                <label for="login">Логин или email</label>
                <input id="login" type="text" name="login" value="<c:out value='${login}'/>" autocomplete="username"
                       required data-required-message="Введите логин или email" autofocus>
            </div>
            <div class="field">
                <label for="password">Пароль</label>
                <input id="password" type="password" name="password" autocomplete="current-password"
                       required data-required-message="Введите пароль">
            </div>
            <button type="submit" class="btn btn-primary btn-block">Войти</button>
        </form>

        <p class="form-footer">Нет аккаунта? <a href="${ctx}/register">Зарегистрироваться</a></p>
    </section>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
