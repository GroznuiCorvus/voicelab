<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Просмотр озвучки"/>
<c:set var="nav" value="home"/>
<c:set var="pageScripts" value="${export.video ? 'replay' : 'player,replay'}"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Как получилось?» — готовая озвучка (день 19). Адрес /replay/{id} — для вошедших с правом смотреть,
     /replay/s/{ключ} — ссылка «Поделиться», открывается без входа. Видео WebM играет само; звуковой файл звучит
     поверх клипа пака (replay.js): у своего клипа видео идёт без звука, у YouTube ролик приглушается на репликах. --%>
<div class="title-row">
    <div>
        <h1>«<c:out value="${export.packTitle}"/>»</h1>
        <p class="sub">${export.joint ? 'Общая озвучка «По ролям»' : 'Версия игрока'} · сохранил(а) <c:out value="${export.ownerName}"/>
            · <span class="num">${export.durationText}</span> · ${export.video ? 'видео WebM' : export.format}</p>
    </div>
    <div class="actions">
        <a class="btn" href="${downloadUrl}"><svg class="icon" aria-hidden="true"><use href="${icons}#i-download"/></svg>Скачать</a>
        <c:if test="${not empty me}"><a class="btn btn-primary" href="${ctx}/home">На главную</a></c:if>
        <c:if test="${empty me}"><a class="btn btn-primary" href="${ctx}/register">Сыграть самому</a></c:if>
    </div>
</div>

<div class="grid" data-replay-page data-ctx="${ctx}" data-id="${export.id}">
    <section class="panel span-8" aria-labelledby="stage-title">
        <header><h2 id="stage-title" class="visually-hidden">Озвучка</h2></header>
        <div class="studio-stage">
            <c:choose>
                <c:when test="${export.video}"><video class="studio-video" controls playsinline preload="metadata" src="${fileUrl}" data-export-video></video></c:when>
                <c:when test="${pack.youtube}"><div class="studio-video" id="replay-youtube"></div></c:when>
                <c:otherwise><video class="studio-video" data-video preload="auto" playsinline muted></video></c:otherwise>
            </c:choose>
        </div>
        <c:if test="${not export.video}">
            <audio data-audio preload="auto" src="${fileUrl}"></audio>
            <div class="form-actions replay-controls">
                <span class="hint grow" data-replay-time>0:00 / ${export.durationText}</span>
                <button type="button" class="btn btn-primary" data-play disabled><svg class="icon" aria-hidden="true"><use href="${icons}#i-play"/></svg>Смотреть</button>
            </div>
        </c:if>
        <c:if test="${not empty pack.credit}"><p class="hint">Видео: <c:out value="${pack.credit}"/></p></c:if>
    </section>

    <section class="panel span-4" aria-labelledby="cast-title">
        <header><h2 id="cast-title">Кто озвучивал</h2></header>
        <ol class="results-list">
            <c:forEach var="c" items="${cast}">
                <li style="--player:${c.color}">
                    <span class="char-dot" aria-hidden="true"></span>
                    <span class="grow"><b><c:out value="${c.character}"/></b>
                        <small><c:choose><c:when test="${not empty c.player}"><c:out value="${c.player}"/></c:when><c:otherwise>оригинальный голос</c:otherwise></c:choose></small></span>
                </li>
            </c:forEach>
        </ol>

        <div class="replay-likes">
            <c:choose>
                <c:when test="${canLike}">
                    <button type="button" class="btn" data-like aria-pressed="${export.liked}" aria-label="Нравится">
                        <svg class="icon" aria-hidden="true"><use href="${icons}#i-heart"/></svg><span class="num" data-likes>${export.likes}</span></button>
                </c:when>
                <c:otherwise>
                    <span class="likes num"><svg class="icon" aria-hidden="true"><use href="${icons}#i-heart"/></svg>${export.likes}</span>
                    <span class="hint">${empty me ? 'Лайк ставят вошедшие игроки' : 'Свою озвучку лайкнуть нельзя'}</span>
                </c:otherwise>
            </c:choose>
        </div>

        <c:if test="${canManage}">
            <div class="replay-owner">
                <h3>Поделиться</h3>
                <p class="hint">Ссылка со случайным ключом откроется без входа — у кого она есть, тот и посмотрит.</p>
                <div class="share-row" data-share-row ${empty shareUrl ? 'hidden' : ''}>
                    <label class="visually-hidden" for="share-url">Ссылка на озвучку</label>
                    <input id="share-url" class="input" type="text" readonly value="<c:out value='${shareUrl}'/>" data-share-url>
                    <button type="button" class="btn" data-copy>Копировать</button>
                </div>
                <button type="button" class="btn" data-share ${empty shareUrl ? '' : 'hidden'}><svg class="icon" aria-hidden="true"><use href="${icons}#i-share"/></svg>Поделиться</button>
                <label class="check"><input type="checkbox" data-public ${export.publicInGallery ? 'checked' : ''}> Показывать в галерее на главной</label>
                <button type="button" class="btn btn-danger" data-delete><svg class="icon" aria-hidden="true"><use href="${icons}#i-trash"/></svg>Удалить файл</button>
                <p class="hint" data-owner-status role="status"></p>
            </div>
        </c:if>
    </section>
</div>
<script type="application/json" id="replay-data">${replayJson}</script>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
