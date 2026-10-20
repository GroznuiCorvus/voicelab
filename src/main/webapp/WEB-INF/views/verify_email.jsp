<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Подтверждение email"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<div class="auth">
    <section class="auth-intro">
        <h1>Проверьте почту</h1>
        <p>Мы отправили 6-значный код на <b><c:out value="${pending.maskedEmail}"/></b>. Код действует 10 минут, на ввод даётся 5 попыток.</p>
    </section>

    <section class="panel" aria-labelledby="verify-title">
        <h2 id="verify-title">Подтверждение email</h2>
        <p>Введите код из письма, чтобы завершить регистрацию</p>

        <c:if test="${not empty error}"><div class="notice notice-error" role="alert"><c:out value="${error}"/></div></c:if>
        <c:if test="${not empty message}"><div class="notice notice-success"><c:out value="${message}"/></div></c:if>
        <c:if test="${dev}">
            <div class="notice notice-warning">Почта не настроена: письмо не отправлено, код записан в журнал Tomcat (окно сервера или logs\catalina.*.log).</div>
        </c:if>

        <form method="post" action="${ctx}/register/verify">
            <div class="field">
                <label for="code">Код из письма</label>
                <input id="code" class="code-input" type="text" name="code" maxlength="6" inputmode="numeric"
                       autocomplete="one-time-code" required autofocus>
            </div>
            <button type="submit" class="btn btn-primary btn-block">Подтвердить</button>
        </form>

        <form method="post" action="${ctx}/register/resend" class="form-footer">
            <button type="submit" class="btn btn-block">Отправить код ещё раз</button>
        </form>

        <p class="form-footer">Ошиблись в адресе? <a href="${ctx}/register">Заполнить форму заново</a></p>
    </section>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
