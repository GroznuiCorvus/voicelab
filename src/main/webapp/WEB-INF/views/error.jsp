<%@ page contentType="text/html;charset=UTF-8" language="java" isErrorPage="true" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fn" uri="http://java.sun.com/jsp/jstl/functions" %>
<%-- Страница ошибок 403, 404, 405, 429 (с 21-го дня — подбор кода лобби), 500 (подключена в web.xml) --%>
<c:set var="code" value="${requestScope['javax.servlet.error.status_code']}"/>
<c:set var="reason" value="${requestScope['javax.servlet.error.message']}"/>
<c:choose>
    <c:when test="${code == 403}"><c:set var="heading" value="Доступ запрещён"/></c:when>
    <c:when test="${code == 404}"><c:set var="heading" value="Страница не найдена"/></c:when>
    <c:when test="${code == 405}"><c:set var="heading" value="Действие недоступно"/></c:when>
    <c:when test="${code == 429}"><c:set var="heading" value="Слишком много попыток"/></c:when>
    <c:otherwise><c:set var="heading" value="Что-то пошло не так"/></c:otherwise>
</c:choose>
<c:set var="pageTitle" value="${heading}"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<section class="error-block">
    <span class="code">Ошибка ${empty code ? 500 : code}</span>
    <h1><c:out value="${heading}"/></h1>
    <p>
        <c:choose>
            <%-- Для 500 текст исключения не показываем: он нужен разработчику, а не пользователю --%>
            <c:when test="${code == 500 or empty code}">На сервере произошла ошибка. Попробуйте ещё раз через минуту.</c:when>
            <c:when test="${code == 404 and (empty reason or fn:startsWith(reason, '/'))}">Такой страницы нет. Проверьте адрес.</c:when>
            <c:otherwise><c:out value="${reason}"/></c:otherwise>
        </c:choose>
    </p>
    <div class="actions">
        <c:choose>
            <c:when test="${not empty me}">
                <a class="btn btn-primary" href="${ctx}/rooms">К списку комнат</a>
                <a class="btn" href="${ctx}/home">На главную</a>
            </c:when>
            <c:otherwise><a class="btn btn-primary" href="${ctx}/">На главную</a></c:otherwise>
        </c:choose>
    </div>
</section>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
