<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fn" uri="http://java.sun.com/jsp/jstl/functions" %>
<c:set var="pageTitle" value="Комнаты"/>
<c:set var="nav" value="rooms"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Во что сыграть сейчас?» — открытые комнаты сообщества и свои закрытые студии --%>
<div class="title-row">
    <div>
        <h1>Комнаты</h1>
        <p class="sub">
            <c:choose>
                <c:when test="${me.admin}">Все комнаты платформы, включая закрытые</c:when>
                <c:otherwise>Открытые комнаты сообщества и ваши закрытые студии</c:otherwise>
            </c:choose>
        </p>
    </div>
    <c:if test="${me.canManageRooms()}">
        <div class="actions"><a class="btn btn-primary" href="${ctx}/rooms/new">Создать комнату</a></div>
    </c:if>
</div>

<c:if test="${not empty message}"><div class="notice notice-success"><c:out value="${message}"/></div></c:if>

<%-- Вкладки по статусу: поиск и приватность сохраняются при переключении --%>
<nav class="tabs" aria-label="Статус комнат">
    <c:url var="tabAll" value="/rooms"><c:param name="q" value="${q}"/><c:param name="privacy" value="${privacy}"/></c:url>
    <c:url var="tabActive" value="/rooms"><c:param name="q" value="${q}"/><c:param name="privacy" value="${privacy}"/><c:param name="status" value="ACTIVE"/></c:url>
    <c:url var="tabFinished" value="/rooms"><c:param name="q" value="${q}"/><c:param name="privacy" value="${privacy}"/><c:param name="status" value="FINISHED"/></c:url>
    <a href="${tabAll}" ${empty status ? 'aria-current="page"' : ''}>Все</a>
    <a href="${tabActive}" ${status == 'ACTIVE' ? 'aria-current="page"' : ''}>Идёт озвучка</a>
    <a href="${tabFinished}" ${status == 'FINISHED' ? 'aria-current="page"' : ''}>Завершённые</a>
    <c:if test="${me.admin}">
        <c:url var="tabDeleted" value="/rooms"><c:param name="q" value="${q}"/><c:param name="privacy" value="${privacy}"/><c:param name="status" value="DELETED"/></c:url>
        <a href="${tabDeleted}" ${status == 'DELETED' ? 'aria-current="page"' : ''}>Удалённые</a>
    </c:if>
</nav>

<form class="toolbar" method="get" action="${ctx}/rooms" role="search">
    <input type="hidden" name="status" value="<c:out value='${status}'/>">
    <label class="visually-hidden" for="rooms-q">Поиск по названию или описанию</label>
    <input id="rooms-q" type="search" name="q" value="<c:out value='${q}'/>" placeholder="Название или описание">
    <label class="visually-hidden" for="rooms-privacy">Доступ</label>
    <select id="rooms-privacy" name="privacy">
        <option value="">Любой доступ</option>
        <option value="PUBLIC" ${privacy == 'PUBLIC' ? 'selected' : ''}>Открытые</option>
        <option value="PRIVATE" ${privacy == 'PRIVATE' ? 'selected' : ''}>По приглашению</option>
    </select>
    <button type="submit" class="btn">Найти</button>
    <span class="spacer"></span>
    <span class="count num">Комнат: ${fn:length(rooms)}</span>
</form>

<c:choose>
    <c:when test="${empty rooms}">
        <div class="empty">
            <p>По этим условиям комнат нет.</p>
            <div class="actions">
                <a class="btn" href="${ctx}/rooms">Сбросить фильтры</a>
                <c:if test="${me.canManageRooms()}"><a class="btn btn-primary" href="${ctx}/rooms/new">Создать комнату</a></c:if>
            </div>
        </div>
    </c:when>
    <c:otherwise>
        <div class="table-wrap">
            <table class="rooms-table">
                <thead>
                <tr>
                    <th scope="col">Комната</th>
                    <th scope="col">Владелец</th>
                    <th scope="col" class="n">Видео</th>
                    <th scope="col">Доступ</th>
                    <th scope="col">Статус</th>
                    <th scope="col"><span class="visually-hidden">Действия</span></th>
                </tr>
                </thead>
                <tbody>
                <c:forEach var="r" items="${rooms}">
                    <c:set var="m" value="${media[r.id]}"/>
                    <tr>
                        <td class="c-room">
                            <div class="cell-room">
                                <c:choose>
                                    <c:when test="${not empty m.thumbnailUrl}">
                                        <img class="thumb" src="${m.thumbnailUrl}" alt="" width="96" height="54" loading="lazy">
                                    </c:when>
                                    <c:otherwise>
                                        <span class="thumb thumb-empty">Без превью</span>
                                    </c:otherwise>
                                </c:choose>
                                <div class="text">
                                    <span class="title"><c:out value="${r.title}"/></span>
                                    <c:if test="${not empty r.description}"><span class="sub"><c:out value="${r.description}"/></span></c:if>
                                    <span class="mobile-meta"><c:out value="${r.ownerUsername}"/> · ${r.privacyType == 'PRIVATE' ? 'по приглашению' : 'открытая'}<c:if test="${not empty m}"> · ${m.durationText}</c:if></span>
                                </div>
                            </div>
                        </td>
                        <td class="c-owner"><c:out value="${r.ownerUsername}"/></td>
                        <td class="c-video n num">${empty m ? '—' : m.durationText}</td>
                        <td class="c-privacy">
                            <c:choose>
                                <c:when test="${r.privacyType == 'PRIVATE'}"><span class="tag"><svg class="icon" aria-hidden="true"><use href="${icons}#i-lock"/></svg>По приглашению</span></c:when>
                                <c:otherwise><span class="tag"><svg class="icon" aria-hidden="true"><use href="${icons}#i-globe"/></svg>Открытая</span></c:otherwise>
                            </c:choose>
                        </td>
                        <td class="c-status">
                            <c:choose>
                                <c:when test="${r.status == 'FINISHED'}"><span class="pill">Завершена</span></c:when>
                                <c:when test="${r.status == 'DELETED'}"><span class="pill pill-negative">Удалена</span></c:when>
                                <c:otherwise><span class="pill pill-positive">Идёт озвучка</span></c:otherwise>
                            </c:choose>
                        </td>
                        <td class="cell-actions">
                            <c:if test="${r.canBeEditedBy(me) and r.status != 'DELETED'}">
                                <a class="btn btn-sm" href="${ctx}/rooms/edit?id=${r.id}">Изменить</a>
                                <form class="inline" method="post" action="${ctx}/rooms/delete"
                                      data-confirm="Удалить комнату «${fn:escapeXml(r.title)}»? Её можно будет восстановить из резервной копии.">
                                    <input type="hidden" name="id" value="${r.id}">
                                    <button type="submit" class="btn btn-danger btn-sm">Удалить</button>
                                </form>
                            </c:if>
                        </td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </c:otherwise>
</c:choose>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
