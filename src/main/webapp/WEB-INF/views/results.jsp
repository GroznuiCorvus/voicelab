<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>
<c:set var="pageTitle" value="Итоги игры"/>
<c:set var="nav" value="home"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Кто победил?» — итоги последнего раунда и таблица лидеров лобби за все раунды (день 17).
     Собирается на сервере из RoundService.resultsJson; числа из JSON — дробные, выводятся целыми через fmt. --%>
<div class="title-row">
    <div>
        <h1>Итоги игры</h1>
        <p class="sub">Последний раунд: <c:out value="${pack.title}"/> · лобби <span class="num">${room.joinCode}</span>
            · ${room.status == 'FINISHED' ? 'игра завершена' : 'игра продолжается'}</p>
    </div>
    <div class="actions"><a class="btn btn-primary" href="${ctx}/home">На главную</a></div>
</div>

<div class="grid">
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
