<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>
<c:set var="pageTitle" value="Итоги игры"/>
<c:set var="nav" value="home"/>
<c:if test="${not empty cast}"><c:set var="pageScripts" value="player,effects,playback,dub-replay"/></c:if>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Кто победил?» — итоги последнего раунда и таблица лидеров лобби за все раунды (день 17).
     Собирается на сервере из RoundService.resultsJson; числа из JSON — дробные, выводятся целыми через fmt.
     «По ролям» (день 18): вместо пьедестала — общая озвучка: пересмотр (dub-replay.js), кто кого озвучивал, реакции,
     «Сохранить в мои озвучки». Сюда же ведёт карточка во вкладке «Мои озвучки». --%>
<div class="title-row">
    <div>
        <h1>Итоги игры</h1>
        <p class="sub">Последний раунд: <c:out value="${pack.title}"/> · лобби <span class="num">${room.joinCode}</span>
            · ${room.status == 'FINISHED' ? 'игра завершена' : 'игра продолжается'}</p>
    </div>
    <div class="actions"><a class="btn btn-primary" href="${ctx}/home">На главную</a></div>
</div>

<div class="grid">
    <c:choose>
    <c:when test="${not empty cast}">
    <section class="panel span-7" aria-labelledby="dub-title" data-dub-replay data-ctx="${ctx}" data-pack="${pack.id}" data-round="${round.id}">
        <header><h2 id="dub-title">Общая озвучка «<c:out value="${pack.title}"/>»</h2><span class="meta" data-replay-status>Загрузка сцены…</span></header>
        <div class="studio-stage">
            <c:choose>
                <c:when test="${pack.youtube}"><div class="studio-video" id="replay-youtube"></div></c:when>
                <c:otherwise><video class="studio-video" data-video preload="auto" playsinline src="${ctx}${pack.videoUrl}" poster="${ctx}${pack.posterUrl}"></video></c:otherwise>
            </c:choose>
        </div>
        <div class="form-actions">
            <button type="button" class="btn" data-replay disabled>Смотреть озвучку</button>
            <button type="button" class="btn ${saved ? '' : 'btn-primary'}" data-save-dub aria-pressed="${saved}">${saved ? 'Сохранено в «Мои озвучки»' : 'Сохранить в мои озвучки'}</button>
        </div>
        <ol class="results-list">
            <c:forEach var="c" items="${cast}">
                <li style="--player:${c.color}">
                    <span class="char-dot" aria-hidden="true"></span>
                    <span class="grow"><b><c:out value="${c.character}"/></b>
                        <small><c:choose>
                            <c:when test="${not empty c.player}">озвучивал(а) <c:out value="${c.player.name}"/> · <fmt:formatNumber value="${c.voiced}" maxFractionDigits="0"/> из <fmt:formatNumber value="${c.lines}" maxFractionDigits="0"/> реплик</c:when>
                            <c:otherwise>без игрока — оригинальный голос</c:otherwise>
                        </c:choose></small></span>
                </li>
            </c:forEach>
        </ol>
        <p class="hint">Реакции на просмотре:
            <c:forEach var="r" items="${reactions}"> <span class="pill"><svg class="icon" aria-hidden="true"><use href="${icons}#r-${r.key}"/></svg><fmt:formatNumber value="${r.value}" maxFractionDigits="0"/></span></c:forEach>
            <c:if test="${empty reactions}">не было.</c:if></p>
    </section>
    <script type="application/json" id="dub-data">${dubJson}</script>
    </c:when>
    <c:otherwise>
    <section class="panel span-7" aria-labelledby="podium-title">
        <header><h2 id="podium-title">Раунд «<c:out value="${pack.title}"/>»</h2></header>
        <ol class="results-list">
            <c:forEach var="p" items="${podium}">
                <li>
                    <span class="avatar" style="--player:${p.color}"><svg aria-hidden="true"><use href="${icons}#av-${p.avatar}"/></svg></span>
                    <span class="grow"><b><c:out value="${p.name}"/></b>
                        <small><fmt:formatNumber value="${p.place}" maxFractionDigits="0"/> место · <fmt:formatNumber value="${p.votes}" maxFractionDigits="0"/> гол.${p.complete ? ' · записал все реплики' : ''}</small></span>
                    <span class="num points">+<fmt:formatNumber value="${p.points}" maxFractionDigits="0"/></span>
                </li>
            </c:forEach>
        </ol>
    </section>
    </c:otherwise>
    </c:choose>
    <section class="panel span-5" aria-labelledby="board-title">
        <header><h2 id="board-title">Таблица лидеров лобби</h2><span class="meta">за все раунды</span></header>
        <ol class="leaderboard">
            <c:forEach var="p" items="${leaderboard}" varStatus="s">
                <li>
                    <span class="avatar" style="--player:${p.color}"><svg aria-hidden="true"><use href="${icons}#av-${p.avatar}"/></svg></span>
                    <span class="grow"><b><c:out value="${p.name}"/></b><small>раундов: <fmt:formatNumber value="${p.rounds}" maxFractionDigits="0"/></small></span>
                    <span class="num points"><fmt:formatNumber value="${p.total}" maxFractionDigits="0"/> оч.</span>
                </li>
            </c:forEach>
        </ol>
    </section>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
