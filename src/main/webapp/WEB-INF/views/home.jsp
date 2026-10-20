<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Главная"/>
<c:set var="nav" value="home"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «С чего начать игру?» Временная главная; на 9-й день её заменит dashboard.jsp с каталогом паков --%>
<div class="title-row">
    <div>
        <h1>Главная</h1>
        <p class="sub">
            <c:choose>
                <c:when test="${me.guest}">Вы вошли как гость: смотрите открытые комнаты и голосуйте за лучшие версии</c:when>
                <c:otherwise>Создайте комнату со сценой из YouTube или зайдите в открытую</c:otherwise>
            </c:choose>
        </p>
    </div>
    <c:if test="${me.canManageRooms()}">
        <div class="actions"><a class="btn btn-primary" href="${ctx}/rooms/new">Создать комнату</a></div>
    </c:if>
</div>

<c:if test="${param.registered != null}">
    <div class="notice notice-success">Аккаунт создан, email подтверждён</div>
</c:if>

<div class="grid">
    <section class="panel span-7" aria-labelledby="start-title">
        <header><h2 id="start-title">Перед первой игрой</h2></header>
        <div class="rows">
            <div class="row">
                <span class="grow"><b>Проверьте микрофон</b><span class="sub">Полоса уровня и пробная запись на 3 секунды</span></span>
                <a class="btn btn-sm" href="${ctx}/profile">Проверить</a>
            </div>
            <div class="row">
                <span class="grow"><b>Выберите аватар и цвет</b><span class="sub">Ими вас отмечают в лобби и в студии</span></span>
                <a class="btn btn-sm" href="${ctx}/profile">Настроить</a>
            </div>
            <div class="row">
                <span class="grow"><b>Найдите комнату</b><span class="sub">Открытые комнаты сообщества и ваши студии</span></span>
                <a class="btn btn-sm" href="${ctx}/rooms">Открыть список</a>
            </div>
        </div>
    </section>

    <section class="panel span-5" aria-labelledby="me-title">
        <header>
            <h2 id="me-title">Ваш профиль</h2>
            <a class="card-link" href="${ctx}/profile">Изменить</a>
        </header>
        <div class="person">
            <span class="avatar avatar-lg" style="--player:${me.color}"><svg aria-hidden="true"><use href="${icons}#av-${me.avatarKey}"/></svg></span>
            <span><b><c:out value="${me.username}"/></b><small><c:out value="${me.roleTitle}"/></small></span>
        </div>
        <div class="rows" style="margin-top:12px">
            <div class="row"><span class="grow muted">Email</span><span><c:out value="${me.email}"/></span></div>
            <div class="row"><span class="grow muted">Голосовые теги</span><span><c:out value="${empty me.voiceTags ? '—' : me.voiceTags}"/></span></div>
        </div>
    </section>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
