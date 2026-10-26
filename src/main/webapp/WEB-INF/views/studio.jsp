<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Студия записи"/>
<c:set var="nav" value="home"/>
<c:set var="pageScripts" value="clock-sync,player,prompter,timeline,noise-gate,recorder,latency,effects,studio,playback,voting,turns,round"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Когда и что мне говорить?» — студия записи (день 14).
     Плеер играет только сцену пака, суфлёр показывает реплики вовремя, на своих репликах оригинал приглушается.
     Сценарий пака studio.js загружает запросом /api/packs/{id}/script. Запись реплик (день 15): recorder.js, дубли — POST /api/takes.
     День 17: та же страница ведёт весь раунд — запись, просмотр версий, голосование, итоги (round.js, фазы — от сервера по WebSocket).
     День 18, «По ролям»: запись по очереди, общий просмотр с реакциями и итоги без голосования (turns.js); блоки одного режима — data-mode. --%>
<div class="studio" data-studio data-ctx="${ctx}">
    <div class="title-row">
        <div>
            <h1><c:out value="${pack.title}"/> <span class="pill" data-phase-label>Запись</span></h1>
            <p class="sub"><c:out value="${pack.film}"/> · ${round.gameMode == 'PARALLEL' ? 'параллельный режим: озвучиваете всю сцену' : 'режим «По ролям»'}
                · <span data-my-roles></span></p>
        </div>
        <div class="actions">
            <button type="button" class="btn" data-end-recording hidden>Завершить запись</button>
            <a class="btn btn-ghost" href="${ctx}/lobby/${room.joinCode}">В лобби</a>
        </div>
    </div>

    <div class="notice notice-success" data-done-banner hidden>Все игроки записали свои реплики — запись закончена.</div>
    <p class="notice notice-error" data-round-error role="alert" hidden></p>

    <div class="grid">
        <section class="panel span-8" aria-labelledby="stage-title">
            <header><h2 id="stage-title" class="visually-hidden">Сцена</h2>
                <span class="meta" data-version-label hidden></span>
                <span class="meta" data-load-status hidden aria-live="polite"></span>
                <span class="meta num" data-clock>0:00.0</span></header>
            <div class="studio-stage">
                <c:choose>
                    <c:when test="${pack.youtube}"><div class="studio-video" id="studio-youtube"></div></c:when>
                    <c:otherwise>
                        <video class="studio-video" data-video preload="auto" playsinline src="${ctx}${pack.videoUrl}" poster="${ctx}${pack.posterUrl}"></video>
                    </c:otherwise>
                </c:choose>
                <span class="countdown num" data-countdown hidden aria-live="assertive"></span>
                <div class="reaction-layer" data-reaction-layer aria-hidden="true"></div>
            </div>

            <%-- Суфлёр: текущая реплика крупно, следующая бледнее; своя реплика заливается цветом игрока --%>
            <div class="prompter-panel" data-prompter aria-live="polite">
                <p class="prompter-who" data-prompter-who></p>
                <p class="prompter-now"><span class="karaoke" data-prompter-now></span></p>
                <p class="prompter-next" data-prompter-next></p>
            </div>

            <%-- ===== Запись (день 15) ===== --%>
            <div data-screen="record">
                <%-- «По ролям»: чей сейчас ход (день 18) --%>
                <div class="turn-panel" data-turn hidden>
                    <p class="turn-now"><span class="char-dot" data-turn-dot aria-hidden="true"></span><b data-turn-who></b><span class="meta num" data-turn-count></span></p>
                    <p class="hint" data-turn-status role="status"></p>
                    <button type="button" class="btn btn-sm" data-skip-line hidden>Пропустить реплику</button>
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
            </div>

            <%-- ===== Просмотр версий (день 17) ===== --%>
            <div data-screen="review" hidden>
                <p class="review-note" data-mode="PARALLEL" data-screen="review">Смотрим версии по очереди — у всех одновременно. Имена авторов скрыты до итогов.</p>
                <p class="review-note" data-mode="CHARACTER" data-screen="review">Смотрим общую озвучку вместе — у всех одновременно. Реагируйте значками: их увидят все.</p>
                <div class="editor-controls">
                    <button type="button" class="btn" data-next-version hidden>Следующая версия</button>
                </div>
            </div>
        </section>

        <div class="span-4 side-stack">
        <section class="panel" aria-labelledby="players-title">
            <header><h2 id="players-title">Игроки</h2><span class="meta" data-done-count></span></header>
            <ul class="studio-players" data-players></ul>
        </section>

        <section class="panel" aria-labelledby="mic-title" data-mic-panel data-screen="record">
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

        <%-- ===== Очередь реплик «По ролям» (день 18) ===== --%>
        <section class="panel span-12" aria-labelledby="queue-title" data-screen="record" data-mode="CHARACTER" hidden>
            <header><h2 id="queue-title">Очередь реплик</h2><span class="meta" data-queue-meta></span></header>
            <ol class="turn-queue" data-turn-queue></ol>
            <p class="hint">Реплики идут по порядку диалога. Свою реплику можно переписать, пока не нажали «Дальше». Персонажи без игрока и пропущенные реплики звучат оригиналом.</p>
        </section>

        <section class="panel span-12" aria-labelledby="timeline-title" data-screen="record">
            <header><h2 id="timeline-title">Мои реплики</h2><span class="meta" data-timeline-meta></span></header>
            <div class="studio-timeline" data-timeline></div>
            <div class="wave-scale num" data-scale aria-hidden="true"></div>
            <ol class="my-lines" data-my-lines></ol>
        </section>

        <%-- ===== Голосование (день 17) ===== --%>
        <section class="panel span-12" aria-labelledby="voting-title" data-screen="voting" hidden>
            <header><h2 id="voting-title">Какая версия лучше?</h2><span class="meta" data-voted-count></span></header>
            <p class="hint">Один голос; за свою версию голосовать нельзя. Голос можно поменять, пока идёт голосование.</p>
            <div class="vote-grid" data-vote-grid></div>
            <div class="form-actions">
                <button type="button" class="btn" data-end-voting hidden>Подвести итоги</button>
            </div>
        </section>

        <%-- ===== Итоги (день 17) ===== --%>
        <%-- ===== Реакции на совместном просмотре и в итогах «По ролям» (день 18) ===== --%>
        <section class="panel span-12" aria-label="Реакции" data-screen="review" data-mode="CHARACTER" hidden>
            <div class="reaction-bar" data-reactions></div>
        </section>
        <section class="panel span-7" aria-labelledby="dub-title" data-screen="results" data-mode="CHARACTER" hidden>
            <header><h2 id="dub-title">Общая озвучка</h2><span class="meta" data-cast-meta></span></header>
            <ol class="results-list" data-cast></ol>
            <div class="reaction-sum" data-reaction-sum></div>
            <div class="form-actions">
                <button type="button" class="btn" data-rewatch>Посмотреть ещё раз</button>
                <button type="button" class="btn btn-primary" data-save-dub aria-pressed="false" hidden>Сохранить в мои озвучки</button>
            </div>
            <p class="hint" data-save-status role="status"></p>
            <p class="hint">Голосования нет — озвучка общая. Очко получает каждый, кто озвучил все реплики своего персонажа.</p>
        </section>
        <section class="panel span-7" aria-labelledby="results-title" data-screen="results" data-mode="PARALLEL" hidden>
            <header><h2 id="results-title">Итоги раунда</h2></header>
            <ol class="podium-steps" data-podium></ol>
            <ol class="results-list" data-results-list></ol>
            <p class="hint">Очки: 3 / 2 / 1 за места по голосам и ещё 1 — тому, кто записал все свои реплики.</p>
        </section>
        <section class="panel span-5" aria-labelledby="board-title" data-screen="results" hidden>
            <header><h2 id="board-title">Таблица лидеров лобби</h2><span class="meta">за все раунды</span></header>
            <ol class="leaderboard" data-leaderboard></ol>
            <div class="form-actions" data-host-finish hidden>
                <button type="button" class="btn" data-finish-game>Завершить игру</button>
                <button type="button" class="btn btn-primary" data-next-round>Следующий раунд</button>
            </div>
            <p class="hint" data-wait-host hidden>Ведущий выбирает: следующий раунд с другим паком или конец игры.</p>
        </section>
    </div>
</div>

<%-- Роли и отметки «записано» — от сервера; JsonUtil экранирует < > & --%>
<script type="application/json" id="studio-data">${studioJson}</script>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
