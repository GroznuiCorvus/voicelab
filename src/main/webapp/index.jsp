<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Переозвучка видео вместе"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<div class="landing">
    <section>
        <h1>Переозвучка видео с друзьями</h1>
        <p class="lead">Соберитесь в лобби по коду, озвучьте сцену из видео реплика за репликой и выберите лучшую версию голосованием. Работает в браузере, нужен только микрофон.</p>
        <div class="actions">
            <c:choose>
                <c:when test="${not empty me}">
                    <a class="btn btn-primary" href="${ctx}/rooms">Перейти к комнатам</a>
                    <a class="btn" href="${ctx}/home">Главная</a>
                </c:when>
                <c:otherwise>
                    <a class="btn btn-primary" href="${ctx}/register">Создать аккаунт</a>
                    <a class="btn" href="${ctx}/login">Войти</a>
                </c:otherwise>
            </c:choose>
        </div>
        <%@ include file="/WEB-INF/views/common/round_steps.jspf" %>
    </section>

    <%-- Проверки есть только в сборке для разработки: в итоговой (mvn -P release) пакета testpages нет (день 23) --%>
    <c:if test="${applicationScope.testPages}">
    <section class="panel" aria-labelledby="checks-title">
        <header>
            <h2 id="checks-title">Проверки для разработки</h2>
            <span class="meta">по дням практики</span>
        </header>
        <div class="rows">
            <a class="row" href="${ctx}/test/users"><span class="grow"><b>День 3</b><span class="sub">User и UserDAO</span></span><span class="muted num">10 проверок</span></a>
            <a class="row" href="${ctx}/test/rooms"><span class="grow"><b>День 4</b><span class="sub">Room, RoomDAO и MediaDAO</span></span><span class="muted num">14 проверок</span></a>
            <a class="row" href="${ctx}/test/auth"><span class="grow"><b>День 5</b><span class="sub">Регистрация, вход, код из письма</span></span><span class="muted num">30 проверок</span></a>
            <a class="row" href="${ctx}/test/roomcontroller"><span class="grow"><b>День 6</b><span class="sub">Управление комнатами и права</span></span><span class="muted num">22 проверки</span></a>
            <a class="row" href="${ctx}/ui-kit"><span class="grow"><b>День 7</b><span class="sub">Элементы интерфейса</span></span><span class="muted">образец</span></a>
            <a class="row" href="${ctx}/test/profile"><span class="grow"><b>День 8</b><span class="sub">Профиль игрока и проверка форм</span></span><span class="muted num">19 проверок</span></a>
            <a class="row" href="${ctx}/test/dashboard"><span class="grow"><b>День 9</b><span class="sub">Главная и каталог паков</span></span><span class="muted num">21 проверка</span></a>
            <a class="row" href="${ctx}/test/packs"><span class="grow"><b>День 10</b><span class="sub">Паки, раунды, дубли и голоса в базе</span></span><span class="muted num">29 проверок</span></a>
            <a class="row" href="${ctx}/test/packcreator"><span class="grow"><b>День 11</b><span class="sub">Загрузка видео, перемотка, черновик пака</span></span><span class="muted num">32 проверки</span></a>
            <a class="row" href="${ctx}/test/editor"><span class="grow"><b>День 12</b><span class="sub">Разметка реплик и публикация пака</span></span><span class="muted num">19 проверок</span></a>
            <a class="row" href="${ctx}/test/lobby"><span class="grow"><b>День 13</b><span class="sub">Лобби по коду и WebSocket</span></span><span class="muted num">30 проверок</span></a>
            <a class="row" href="${ctx}/test/studio"><span class="grow"><b>День 14</b><span class="sub">Студия записи: сценарий, роли, суфлёр</span></span><span class="muted num">14 проверок</span></a>
            <a class="row" href="${ctx}/test/takes"><span class="grow"><b>День 15</b><span class="sub">Запись реплик: дубли, перезапись, конец записи</span></span><span class="muted num">20 проверок</span></a>
            <a class="row" href="${ctx}/test/effects"><span class="grow"><b>День 16</b><span class="sub">Голосовые эффекты: сервер и звук</span></span><span class="muted num">18 проверок</span></a>
            <a class="row" href="${ctx}/test/round"><span class="grow"><b>День 17</b><span class="sub">Параллельный режим: просмотр, голосование, итоги</span></span><span class="muted num">21 проверка</span></a>
            <a class="row" href="${ctx}/test/roles"><span class="grow"><b>День 18</b><span class="sub">Режим «По ролям»: роли, очередь реплик, общая озвучка</span></span><span class="muted num">26 проверок</span></a>
            <a class="row" href="${ctx}/test/exports"><span class="grow"><b>День 19</b><span class="sub">Сведение и экспорт: файлы, «Поделиться», галерея</span></span><span class="muted num">43 проверки</span></a>
            <a class="row" href="${ctx}/test/admin"><span class="grow"><b>День 20</b><span class="sub">Администрирование, модерация, уведомления</span></span><span class="muted num">32 проверки</span></a>
            <a class="row" href="${ctx}/test/security"><span class="grow"><b>День 21</b><span class="sub">Безопасность: инъекции, XSS, права, загрузки, подбор, заголовки</span></span><span class="muted num">30 проверок</span></a>
            <a class="row" href="${ctx}/test/sync"><span class="grow"><b>День 22</b><span class="sub">Синхронизация: часы, задержка микрофона, подстройка видео, обрывы</span></span><span class="muted num">13 проверок</span></a>
            <a class="row" href="${ctx}/test/sources"><span class="grow"><b>После плана</b><span class="sub">Источники видео: VK Видео, Rutube, отметка времени, поиск на Кинопоиске</span></span><span class="muted num">29 проверок</span></a>
            <a class="row" href="${ctx}/test/speech"><span class="grow"><b>После плана</b><span class="sub">Расшифровка реплик: whisper.cpp на сервере, права, проверка звука</span></span><span class="muted num">19 проверок</span></a>
            <a class="row" href="${ctx}/test/stats"><span class="grow"><b>После плана</b><span class="sub">Статистика игрока, значки, игрок недели, субтитры .srt и в видео</span></span><span class="muted num">25 проверок</span></a>
            <a class="row" href="${ctx}/test/all"><span class="grow"><b>Все проверки</b><span class="sub">Дни 3–22, источники видео, расшифровка речи, статистика и субтитры по очереди с общим итогом</span></span><span class="muted num">все</span></a>
        </div>
    </section>
    </c:if>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
