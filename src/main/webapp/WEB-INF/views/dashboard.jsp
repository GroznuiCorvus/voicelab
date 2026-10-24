<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fn" uri="http://java.sun.com/jsp/jstl/functions" %>
<c:set var="pageTitle" value="Главная"/>
<c:set var="nav" value="home"/>
<c:set var="pageScripts" value="dashboard"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Во что сыграть сейчас?» — каталог паков и вход в игру (день 9, с 10-го дня — из базы) --%>
<div class="title-row">
    <div>
        <h1>Главная</h1>
        <p class="sub">Выберите сцену и соберите друзей в лобби. Паков в каталоге: <span class="num">${catalogSize}</span></p>
    </div>
    <div class="actions">
        <%-- Вход по коду (день 13): скрипт проверяет формат, сервер приводит код к заглавным буквам --%>
        <form class="join-form" action="${ctx}/lobby" method="get" data-join novalidate>
            <label class="visually-hidden" for="join-code">Код лобби</label>
            <input id="join-code" name="code" type="text" inputmode="text" autocomplete="off" maxlength="6"
                   placeholder="Код лобби" pattern="[A-HJ-NP-Z2-9]{6}" required>
            <button type="submit" class="btn">Войти по коду</button>
        </form>
        <c:choose>
            <c:when test="${me.canManageRooms()}">
                <form method="post" action="${ctx}/lobby/new" class="inline"><button type="submit" class="btn btn-primary">Создать лобби</button></form>
            </c:when>
            <c:otherwise><button type="button" class="btn btn-primary" disabled aria-describedby="lobby-hint">Создать лобби</button></c:otherwise>
        </c:choose>
    </div>
</div>
<p class="join-message ${param.lobby == 'bad' ? 'is-error' : ''}" id="lobby-hint" data-join-message role="status">
    <c:choose>
        <c:when test="${param.lobby == 'bad'}">Код лобби — 6 символов: латинские буквы и цифры, без 0, O, 1 и I.</c:when>
        <c:when test="${not me.canManageRooms()}">Гость входит в лобби по коду зрителем: смотрит и голосует.</c:when>
        <c:otherwise>Создайте лобби и пригласите друзей кодом или войдите в чужое лобби по коду.</c:otherwise>
    </c:choose>
</p>

<c:if test="${param.deleted != null}">
    <div class="notice notice-success">Черновик пака удалён вместе с файлами</div>
</c:if>
<c:if test="${param.registered != null}">
    <div class="notice notice-success">Аккаунт создан, email подтверждён</div>
</c:if>

<%-- Вкладки: число паков считается с теми же поиском и фильтрами --%>
<nav class="tabs" aria-label="Разделы каталога" data-tabs>
    <c:forEach var="t" items="all,mine,subs,dubs">
        <c:set var="label" value="${t == 'all' ? 'Все паки' : t == 'mine' ? 'Мои паки' : t == 'subs' ? 'Подписки' : 'Мои озвучки'}"/>
        <c:url var="tabUrl" value="/home"><c:param name="tab" value="${t}"/><c:param name="q" value="${q}"/><c:param name="characters" value="${characters}"/><c:param name="sort" value="${sort}"/></c:url>
        <a href="${tabUrl}" data-tab="${t}" ${tab == t ? 'aria-current="page"' : ''}>${label} <span class="tab-count num" data-count="${t}">${counts[t]}</span></a>
    </c:forEach>
</nav>

<form class="toolbar" action="${ctx}/home" method="get" role="search" data-catalog-form>
    <input type="hidden" name="tab" value="<c:out value='${tab}'/>">
    <label class="visually-hidden" for="catalog-q">Поиск по названию пака или фильма</label>
    <input id="catalog-q" type="search" name="q" value="<c:out value='${q}'/>" placeholder="Название пака или фильма">
    <label class="visually-hidden" for="catalog-characters">Персонажей</label>
    <select id="catalog-characters" name="characters">
        <option value="">Любое число персонажей</option>
        <option value="1" ${characters == '1' ? 'selected' : ''}>1 персонаж</option>
        <option value="2" ${characters == '2' ? 'selected' : ''}>2 персонажа</option>
        <option value="3" ${characters == '3' ? 'selected' : ''}>3 и больше</option>
    </select>
    <label class="visually-hidden" for="catalog-sort">Порядок</label>
    <select id="catalog-sort" name="sort">
        <option value="popular" ${sort != 'new' ? 'selected' : ''}>Сначала популярные</option>
        <option value="new" ${sort == 'new' ? 'selected' : ''}>Сначала новые</option>
    </select>
    <button type="submit" class="btn" data-no-js>Найти</button>
    <span class="spacer"></span>
    <span class="count" data-total>Найдено: <span class="num">${counts[tab]}</span></span>
</form>

<%-- Сетка паков: первая отрисовка — здесь, дальше dashboard.js перерисовывает её из /api/packs --%>
<div class="pack-grid" data-pack-grid aria-live="polite">
    <c:forEach var="p" items="${packs}">
        <a class="pack-card" href="${ctx}/packs/${p.id}">
            <span class="pack-thumb">
                <%-- Превью с YouTube — полный адрес, своё — /media/... внутри приложения --%>
                <img src="${fn:startsWith(p.thumbnailUrl, '/') ? ctx : ''}${p.thumbnailUrl}" alt="" width="320" height="180" loading="lazy">
                <span class="pack-duration num">${p.durationText}</span>
            </span>
            <span class="pack-body">
                <span class="pack-title"><c:out value="${p.title}"/><c:if test="${p.draft}"> <span class="pill">Черновик</span></c:if><c:if test="${p.fresh and not p.draft}"> <span class="pill pill-positive">Новый</span></c:if></span>
                <span class="pack-meta"><c:out value="${p.film}"/> · ${p.characterCount} перс. · ${p.linesText}</span>
                <span class="pack-foot">
                    <span class="faint">автор <c:out value="${p.author}"/></span>
                    <span class="likes num"><svg class="icon" aria-hidden="true"><use href="${icons}#i-heart"/></svg>${p.likes}</span>
                </span>
            </span>
        </a>
    </c:forEach>
</div>

<div class="empty" data-empty ${empty packs ? '' : 'hidden'}>
    <p data-empty-text>
        <c:choose>
            <c:when test="${tab == 'mine'}">У вас пока нет своих паков. Загрузите видео или вставьте ссылку YouTube — сцену можно сделать за пару минут.</c:when>
            <c:when test="${tab == 'subs'}">Вы ещё ни на что не подписаны. Откройте пак и нажмите «Подписаться».</c:when>
            <c:when test="${tab == 'dubs'}">Озвучки появятся после первой игры: здесь будут сохранённые раунды.</c:when>
            <c:otherwise>По этим условиям паков нет. Измените поиск или фильтры.</c:otherwise>
        </c:choose>
    </p>
    <a class="btn" href="${ctx}/home">Показать все паки</a>
    <c:if test="${tab == 'mine' and me.canManageRooms()}"><a class="btn" href="${ctx}/packs/new">Создать пак</a></c:if>
</div>

<template id="pack-card-template">
    <a class="pack-card">
        <span class="pack-thumb"><img alt="" width="320" height="180" loading="lazy"><span class="pack-duration num"></span></span>
        <span class="pack-body">
            <span class="pack-title"><span class="t"></span></span>
            <span class="pack-meta"></span>
            <span class="pack-foot"><span class="faint"></span><span class="likes num"><svg class="icon" aria-hidden="true"><use href="${icons}#i-heart"/></svg><span class="n"></span></span></span>
        </span>
    </a>
</template>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
