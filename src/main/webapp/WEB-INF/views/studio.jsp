<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Студия записи"/>
<c:set var="nav" value="home"/>
<c:set var="pageScripts" value="player,prompter,timeline,studio"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Когда и что мне говорить?» — студия записи (день 14).
     Плеер играет только сцену пака, суфлёр показывает реплики вовремя, на своих репликах оригинал приглушается.
     Сценарий пака studio.js загружает запросом /api/packs/{id}/script. Сама запись голоса — 15-й день. --%>
<div class="studio" data-studio data-ctx="${ctx}">
    <div class="title-row">
        <div>
            <h1><c:out value="${pack.title}"/></h1>
            <p class="sub"><c:out value="${pack.film}"/> · ${round.gameMode == 'PARALLEL' ? 'параллельный режим: озвучиваете всю сцену' : 'режим «По ролям»'}
                · <span data-my-roles></span></p>
        </div>
        <div class="actions">
            <a class="btn btn-ghost" href="${ctx}/lobby/${room.joinCode}">В лобби</a>
        </div>
    </div>

    <div class="grid">
        <section class="panel span-8" aria-labelledby="stage-title">
            <header><h2 id="stage-title" class="visually-hidden">Сцена</h2>
                <span class="meta num" data-clock>0:00.0</span></header>
            <div class="studio-stage">
                <c:choose>
                    <c:when test="${pack.youtube}"><div class="studio-video" id="studio-youtube"></div></c:when>
                    <c:otherwise>
                        <video class="studio-video" data-video preload="auto" playsinline src="${ctx}${pack.videoUrl}" poster="${ctx}${pack.posterUrl}"></video>
                    </c:otherwise>
                </c:choose>
                <span class="countdown num" data-countdown hidden aria-live="assertive"></span>
            </div>

            <%-- Суфлёр: текущая реплика крупно, следующая бледнее; своя реплика заливается цветом игрока --%>
            <div class="prompter-panel" data-prompter aria-live="polite">
                <p class="prompter-who" data-prompter-who></p>
                <p class="prompter-now"><span class="karaoke" data-prompter-now></span></p>
                <p class="prompter-next" data-prompter-next></p>
            </div>

            <div class="editor-controls">
                <button type="button" class="btn btn-primary" data-play><svg class="icon" aria-hidden="true"><use href="${icons}#i-play"/></svg><span>Играть сцену</span></button>
                <button type="button" class="btn" data-prev>← Моя реплика</button>
                <button type="button" class="btn" data-next>Моя реплика →</button>
                <button type="button" class="btn" disabled aria-describedby="rec-hint">Записать</button>
                <span class="hint" id="rec-hint">Запись голоса появится на 15-й день. Пробел — пауза.</span>
            </div>
        </section>

        <section class="panel span-4" aria-labelledby="players-title">
            <header><h2 id="players-title">Игроки</h2><span class="meta" data-done-count></span></header>
            <ul class="studio-players" data-players></ul>
        </section>

        <section class="panel span-12" aria-labelledby="timeline-title">
            <header><h2 id="timeline-title">Мои реплики</h2><span class="meta" data-timeline-meta></span></header>
            <div class="studio-timeline" data-timeline></div>
            <div class="wave-scale num" data-scale aria-hidden="true"></div>
            <ol class="my-lines" data-my-lines></ol>
        </section>
    </div>
</div>

<%-- Роли и отметки «записано» — от сервера; JsonUtil экранирует < > & --%>
<script type="application/json" id="studio-data">${studioJson}</script>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
