<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Лобби ${room.joinCode}"/>
<c:set var="nav" value="home"/>
<c:set var="pageScripts" value="ws-client,lobby"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Все в сборе и готовы?» — лобби по коду (день 13).
     Всё содержимое приходит по WebSocket (/ws/lobby/{код}) и рисуется скриптом lobby.js;
     сервер рассылает состояние лобби после каждого изменения. --%>
<div class="lobby" data-lobby data-ctx="${ctx}" data-code="${room.joinCode}" data-me="${me.id}" data-guest="${me.guest}">

    <div class="title-row">
        <div>
            <p class="eyebrow">Лобби</p>
            <div class="lobby-code">
                <span class="code-value num" data-code-value aria-live="polite">${room.joinCode}</span>
                <button type="button" class="btn btn-sm" data-code-reveal hidden>Показать код</button>
            </div>
            <p class="sub">Друзья входят по коду на главной или по ссылке-приглашению.</p>
        </div>
        <div class="actions">
            <span class="pill" data-connection role="status">Подключение…</span>
            <button type="button" class="btn" data-copy>Скопировать приглашение</button>
            <button type="button" class="btn btn-ghost" data-leave>Выйти из лобби</button>
        </div>
    </div>
    <p class="notice notice-error" data-error role="alert" hidden></p>

    <div class="grid">
        <%-- ===== Игроки ===== --%>
        <section class="panel span-7" aria-labelledby="players-title">
            <header><h2 id="players-title">Игроки</h2><span class="meta num" data-player-count></span></header>
            <ul class="lobby-players" data-players aria-live="polite"></ul>
            <div class="lobby-actions">
                <button type="button" class="btn" data-ready aria-pressed="false" hidden>Готов</button>
                <button type="button" class="btn btn-primary" data-start disabled hidden>Начать</button>
                <span class="hint" data-start-hint></span>
            </div>
        </section>

        <%-- ===== Настройки ведущего ===== --%>
        <section class="panel span-5" aria-labelledby="settings-title">
            <header><h2 id="settings-title">Настройки</h2><span class="meta" data-settings-who></span></header>
            <form class="lobby-settings" data-settings novalidate>
                <fieldset class="segmented" role="radiogroup" aria-label="Режим игры">
                    <label><input type="radio" name="mode" value="PARALLEL" checked>Параллельный</label>
                    <label><input type="radio" name="mode" value="CHARACTER">По ролям</label>
                </fieldset>
                <p class="hint" data-mode-hint></p>
                <div class="field">
                    <label for="lobby-pack">Пак</label>
                    <select id="lobby-pack" name="packId">
                        <option value="">Выберите пак</option>
                        <c:forEach var="p" items="${packs}">
                            <option value="${p.id}"><c:out value="${p.title}"/> — <c:out value="${p.film}"/>, ${p.charactersText}, ${p.durationText}</option>
                        </c:forEach>
                    </select>
                </div>
                <div class="field-row">
                    <div class="field">
                        <label for="lobby-timer">Таймер раунда</label>
                        <select id="lobby-timer" name="roundSeconds">
                            <c:forEach var="m" begin="1" end="10"><option value="${m * 60}">${m} мин</option></c:forEach>
                        </select>
                    </div>
                    <div class="field">
                        <label for="lobby-rounds">Раундов</label>
                        <select id="lobby-rounds" name="roundCount">
                            <c:forEach var="n" begin="1" end="10"><option value="${n}">${n}</option></c:forEach>
                        </select>
                    </div>
                </div>
                <label class="check"><input type="checkbox" name="streamerMode">Режим стримера: код лобби скрыт точками</label>
            </form>
        </section>

        <%-- ===== Чат ===== --%>
        <section class="panel span-12" aria-labelledby="chat-title">
            <header><h2 id="chat-title">Чат лобби</h2></header>
            <ol class="lobby-chat" data-chat aria-live="polite"></ol>
            <form class="chat-form" data-chat-form>
                <label class="visually-hidden" for="chat-text">Сообщение</label>
                <input id="chat-text" type="text" maxlength="300" autocomplete="off" placeholder="Сообщение для лобби">
                <button type="submit" class="btn">Отправить</button>
            </form>
        </section>
    </div>
    <div class="notice notice-success" data-started hidden>Игра началась! Студия записи появится на 14-й день практики.</div>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
