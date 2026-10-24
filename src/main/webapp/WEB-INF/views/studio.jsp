<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Студия записи"/>
<c:set var="nav" value="home"/>
<c:set var="pageScripts" value="player,prompter,timeline,noise-gate,recorder,latency,effects,studio"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Когда и что мне говорить?» — студия записи (день 14).
     Плеер играет только сцену пака, суфлёр показывает реплики вовремя, на своих репликах оригинал приглушается.
     Сценарий пака studio.js загружает запросом /api/packs/{id}/script. Запись реплик (день 15): recorder.js, дубли — POST /api/takes. --%>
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

    <div class="notice notice-success" data-done-banner hidden>Все игроки записали свои реплики — запись закончена. Просмотр версий и голосование появятся на 17-й день.</div>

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
                <button type="button" class="btn btn-record" data-record><span class="rec-dot" aria-hidden="true"></span><span>Записать реплику</span></button>
                <label class="effect-pick">Эффект
                    <select data-effect aria-describedby="effect-hint"></select>
                </label>
            </div>
            <p class="hint" id="effect-hint" data-effect-status>Эффект выбирается для каждой реплики; дубль хранится без обработки, поэтому эффект можно сменить без перезаписи.</p>
            <p class="record-status" data-record-status role="status"></p>
            <div class="review-row" data-review hidden>
                <button type="button" class="btn" data-listen>Прослушать дубль</button>
                <button type="button" class="btn" data-rerecord>Перезаписать</button>
                <button type="button" class="btn btn-primary" data-next-line>Дальше</button>
                <span class="hint" data-take-hint></span>
            </div>
            <p class="hint">R — записать выбранную реплику, пробел — пауза. Наденьте наушники: иначе микрофон запишет и звук фильма.</p>
        </section>

        <div class="span-4 side-stack">
        <section class="panel" aria-labelledby="players-title">
            <header><h2 id="players-title">Игроки</h2><span class="meta" data-done-count></span></header>
            <ul class="studio-players" data-players></ul>
        </section>

        <section class="panel" aria-labelledby="mic-title" data-mic-panel>
            <header><h2 id="mic-title">Микрофон</h2><span class="meta" data-latency-value></span></header>
            <div class="field">
                <label for="mic-device">Устройство</label>
                <select id="mic-device" data-mic-device><option value="">Микрофон по умолчанию</option></select>
            </div>
            <div class="mic-meter" aria-hidden="true"><span data-mic-level></span></div>
            <p class="hint" data-mic-hint>Микрофон включится при первой записи</p>
            <label class="check"><input type="checkbox" data-gate checked>Шумоподавление между фразами</label>
            <label class="check"><input type="checkbox" data-monitor>Слышать себя с эффектом</label>
            <p class="hint">Только в наушниках: из колонок микрофон услышит сам себя, и появится свист.</p>
            <div class="form-actions">
                <button type="button" class="btn btn-sm" data-calibrate>Калибровка задержки</button>
            </div>
            <p class="hint" data-calibrate-status></p>
        </section>
        </div>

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
