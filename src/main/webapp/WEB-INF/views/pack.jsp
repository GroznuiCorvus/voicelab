<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fn" uri="http://java.sun.com/jsp/jstl/functions" %>
<c:set var="pageTitle" value="${pack.title}"/>
<c:set var="nav" value="home"/>
<c:set var="pageScripts" value="dashboard"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Подходит ли эта сцена для нашей компании?» — клип, персонажи и реплики (день 9, с 10-го дня — из базы) --%>
<div class="title-row">
    <div>
        <h1><c:out value="${pack.title}"/><c:if test="${pack.draft}"> <span class="pill">Черновик</span></c:if></h1>
        <p class="sub"><c:out value="${pack.film}"/> · <span class="num">${pack.durationText}</span> · ${pack.charactersText} · ${pack.linesText} · автор <c:out value="${pack.author}"/></p>
    </div>
    <%-- Лайк, подписка и игра — только для опубликованного пака; черновик видит лишь автор --%>
    <c:if test="${not pack.draft}">
    <div class="actions">
        <button type="button" class="btn" data-like="${pack.id}" aria-pressed="${pack.liked}" aria-label="Нравится">
            <svg class="icon" aria-hidden="true"><use href="${icons}#i-heart"/></svg><span class="num" data-like-count>${pack.likes}</span>
        </button>
        <button type="button" class="btn" data-subscribe="${pack.id}" aria-pressed="${pack.subscribed}">
            ${pack.subscribed ? 'Вы подписаны' : 'Подписаться'}
        </button>
        <c:if test="${me.canManageRooms()}">
            <form method="post" action="${ctx}/lobby/new" class="inline">
                <input type="hidden" name="packId" value="${pack.id}">
                <button type="submit" class="btn btn-primary">Играть с этим паком</button>
            </form>
        </c:if>
    </div>
    </c:if>
</div>

<c:if test="${param.published != null}">
    <div class="notice notice-success">Пак опубликован и появился в каталоге</div>
</c:if>
<c:if test="${param.created != null}">
    <div class="notice notice-success">Черновик пака создан. Теперь разметьте реплики в редакторе.</div>
</c:if>
<c:if test="${pack.draft and pack.canBeEditedBy(me)}">
    <div class="notice notice-warning draft-bar">
        <span class="grow">Это черновик: его видите только вы. В каталоге пак появится после разметки реплик и публикации.</span>
        <a class="btn btn-sm" href="${ctx}/packs/edit?id=${pack.id}">Разметить реплики</a>
        <form class="inline" method="post" action="${ctx}/packs/delete">
            <input type="hidden" name="id" value="${pack.id}">
            <button type="submit" class="btn btn-danger btn-sm" data-confirm="Удалить черновик «${fn:escapeXml(pack.title)}» вместе с загруженными файлами?">Удалить черновик</button>
        </form>
    </div>
</c:if>

<div class="grid">
    <section class="panel span-7" aria-labelledby="clip-title">
        <header><h2 id="clip-title">Сцена</h2><span class="meta num">${pack.durationText}, с ${pack.startSec} по ${pack.endSec} с ролика</span></header>
        <%-- Плеер сервиса (YouTube, VK Видео, Rutube) загружается по нажатию: страница открывается быстрее и не отдаёт cookie заранее.
             Без JavaScript ссылка ведёт на ролик с начала сцены. --%>
        <c:choose>
            <c:when test="${pack.embed}">
                <div class="video-frame">
                    <a class="video-poster" href="${pack.watchUrl}" target="_blank" rel="noopener"
                       data-embed="${pack.embedUrl}" data-embed-title="<c:out value='${pack.film}'/> — сцена пака">
                        <img src="${fn:startsWith(pack.posterUrl, '/') ? ctx : ''}${pack.posterUrl}" alt="Кадр из фильма «<c:out value='${pack.film}'/>»" width="480" height="360">
                        <span class="video-play"><svg aria-hidden="true"><use href="${icons}#i-play"/></svg>Смотреть сцену · <span class="num">${pack.durationText}</span></span>
                    </a>
                </div>
            </c:when>
            <c:otherwise>
                <%-- Свой файл: адрес /media/... отдаёт MediaServlet с перемоткой; #t=начало,конец — только сцена пака --%>
                <video class="pack-video" controls preload="metadata" playsinline
                       src="${ctx}${pack.videoUrl}#t=${pack.clipStart},${pack.clipEnd}" poster="${ctx}${pack.posterUrl}"></video>
            </c:otherwise>
        </c:choose>
        <c:if test="${not empty pack.credit}"><p class="hint">Клип: «<c:out value="${pack.film}"/>», <c:out value="${pack.credit}"/>.</p></c:if>
    </section>

    <section class="panel span-5" aria-labelledby="cast-title">
        <header><h2 id="cast-title">Персонажи</h2><span class="meta">${pack.charactersText}</span></header>
        <c:if test="${empty pack.characters}"><p class="empty">Персонажей пока нет: их добавляют при разметке реплик (12-й день).</p></c:if>
        <div class="rows">
            <c:forEach var="ch" items="${pack.characters}">
                <div class="row">
                    <span class="char-dot" style="--player:${ch.color}"></span>
                    <span class="grow"><b><c:out value="${ch.name}"/></b></span>
                    <span class="muted num">${ch.linesText}</span>
                </div>
            </c:forEach>
        </div>
    </section>

    <section class="panel span-12" aria-labelledby="lines-title">
        <header><h2 id="lines-title">Реплики</h2>
            <span class="actions"><span class="meta">по порядку в сцене</span>
                <%-- Субтитры (после плана): реплики файлом .srt для VLC и видеоредакторов, время — от начала сцены --%>
                <c:if test="${not empty pack.lines}"><a class="btn btn-sm" href="${ctx}/api/packs/${pack.id}/subtitles.srt" download data-subtitles>
                    <svg class="icon" aria-hidden="true"><use href="${icons}#i-download"/></svg>Субтитры .srt</a></c:if>
            </span>
        </header>
        <c:if test="${empty pack.lines}"><p class="empty">Реплики ещё не размечены. По разметке работают суфлёр, запись дублей и оба режима игры.</p></c:if>
        <div class="table-wrap" ${empty pack.lines ? 'hidden' : ''}>
            <table>
                <thead><tr><th scope="col" class="n">Начало</th><th scope="col" class="n">Конец</th><th scope="col">Персонаж</th><th scope="col">Текст</th></tr></thead>
                <tbody>
                <c:forEach var="ln" items="${pack.lines}">
                    <tr>
                        <td class="n num">${ln.startText}</td>
                        <td class="n num faint">${ln.endText}</td>
                        <td><span class="tag"><span class="char-dot" style="--player:${ln.color}"></span><c:out value="${ln.character}"/></span></td>
                        <td><c:out value="${ln.text}"/></td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </section>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
