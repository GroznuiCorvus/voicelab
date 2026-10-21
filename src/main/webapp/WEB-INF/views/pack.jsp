<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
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
    <div class="actions">
        <button type="button" class="btn" data-like="${pack.id}" aria-pressed="${pack.liked}" aria-label="Нравится">
            <svg class="icon" aria-hidden="true"><use href="${icons}#i-heart"/></svg><span class="num" data-like-count>${pack.likes}</span>
        </button>
        <button type="button" class="btn" data-subscribe="${pack.id}" aria-pressed="${pack.subscribed}">
            ${pack.subscribed ? 'Вы подписаны' : 'Подписаться'}
        </button>
        <button type="button" class="btn btn-primary" disabled aria-describedby="play-hint">Играть с этим паком</button>
    </div>
</div>
<p class="join-message" id="play-hint">Игра с паком начнётся из лобби — они появятся на 13-й день.</p>

<div class="grid">
    <section class="panel span-7" aria-labelledby="clip-title">
        <header><h2 id="clip-title">Сцена</h2><span class="meta num">${pack.durationText}, с ${pack.startSec} по ${pack.endSec} с ролика</span></header>
        <%-- Плеер YouTube загружается по нажатию: страница открывается быстрее и не отдаёт cookie заранее.
             Без JavaScript ссылка ведёт на ролик с начала сцены. --%>
        <div class="video-frame">
            <a class="video-poster" href="${pack.watchUrl}" target="_blank" rel="noopener"
               data-embed="${pack.embedUrl}" data-embed-title="<c:out value='${pack.film}'/> — сцена пака">
                <img src="${pack.posterUrl}" alt="Кадр из фильма «<c:out value='${pack.film}'/>»" width="480" height="360">
                <span class="video-play"><svg aria-hidden="true"><use href="${icons}#i-play"/></svg>Смотреть сцену · <span class="num">${pack.durationText}</span></span>
            </a>
        </div>
        <c:if test="${not empty pack.credit}"><p class="hint">Клип: «<c:out value="${pack.film}"/>», <c:out value="${pack.credit}"/>.</p></c:if>
    </section>

    <section class="panel span-5" aria-labelledby="cast-title">
        <header><h2 id="cast-title">Персонажи</h2><span class="meta">${pack.charactersText}</span></header>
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
        <header><h2 id="lines-title">Реплики</h2><span class="meta">по порядку в сцене</span></header>
        <div class="table-wrap">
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
