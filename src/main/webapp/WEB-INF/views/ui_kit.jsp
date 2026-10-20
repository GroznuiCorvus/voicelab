<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%-- Страница-образец /ui-kit: все элементы интерфейса в одном месте — справочник для следующих страниц --%>
<c:set var="pageTitle" value="Элементы интерфейса"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<div class="title-row">
    <div>
        <h1>Элементы интерфейса</h1>
        <p class="sub">Чистый чёрный фон, слои отличаются светлотой, цвет только на данных: зелёный уровня микрофона</p>
    </div>
</div>

<div class="grid">
    <section class="panel span-7" aria-labelledby="kit-colors">
        <header><h2 id="kit-colors">Цвета</h2><span class="meta">токены style.css</span></header>
        <div class="token-list">
            <span class="token"><i style="background:var(--ground)"></i>--ground</span>
            <span class="token"><i style="background:var(--surface)"></i>--surface</span>
            <span class="token"><i style="background:var(--raised)"></i>--raised</span>
            <span class="token"><i style="background:var(--text)"></i>--text</span>
            <span class="token"><i style="background:var(--muted)"></i>--muted</span>
            <span class="token"><i style="background:var(--accent)"></i>--accent</span>
            <span class="token"><i style="background:var(--negative)"></i>--negative</span>
            <span class="token"><i style="background:var(--warning)"></i>--warning</span>
        </div>
    </section>

    <section class="panel span-5" aria-labelledby="kit-buttons">
        <header><h2 id="kit-buttons">Кнопки</h2></header>
        <div class="actions">
            <button class="btn btn-primary" type="button">Создать комнату</button>
            <button class="btn" type="button">Найти</button>
            <button class="btn btn-ghost" type="button">Отмена</button>
            <button class="btn btn-danger" type="button">Удалить</button>
            <button class="btn" type="button" disabled>Недоступно</button>
        </div>
    </section>

    <section class="panel span-7" aria-labelledby="kit-fields">
        <header><h2 id="kit-fields">Поля формы</h2></header>
        <div class="field">
            <label for="kit-title">Название комнаты</label>
            <input id="kit-title" type="text" placeholder="Озвучка аниме, серия 2">
            <span class="hint">Подсказка под полем</span>
        </div>
        <div class="field has-error">
            <label for="kit-email">Email</label>
            <input id="kit-email" type="email" value="actor1@">
            <span class="field-error">Введите корректный email, например name@mail.com</span>
        </div>
        <div class="field">
            <label for="kit-privacy">Кто видит комнату</label>
            <select id="kit-privacy"><option>Все игроки</option><option>Только по приглашению</option></select>
        </div>
    </section>

    <div class="stack span-5">
        <section class="panel" aria-labelledby="kit-status">
            <header><h2 id="kit-status">Статусы</h2></header>
            <div class="actions">
                <span class="pill pill-positive">Идёт озвучка</span>
                <span class="pill">Завершена</span>
                <span class="pill pill-negative">Удалена</span>
                <span class="pill pill-warning">Ждёт подтверждения</span>
            </div>
        </section>
        <section class="panel" aria-labelledby="kit-mic">
            <header><h2 id="kit-mic">Уровень микрофона</h2></header>
            <div class="mic-meter"><span style="width:56%"></span></div>
            <div class="mic-scale"><span>−60 дБ</span><span>−30 дБ</span><span>0 дБ</span></div>
        </section>
    </div>

    <section class="panel span-12" aria-labelledby="kit-messages">
        <header><h2 id="kit-messages">Сообщения</h2></header>
        <div class="notice notice-success">Комната создана</div>
        <div class="notice notice-error">Неверный логин или пароль</div>
        <div class="notice notice-warning">Почта не настроена: код записан в журнал Tomcat</div>
        <div class="notice">Сессия начнётся через 15 минут</div>
    </section>

    <section class="panel span-12" aria-labelledby="kit-cast">
        <header><h2 id="kit-cast">Игроки и роли</h2><span class="meta">сцена «Me at the zoo», 0:19</span></header>
        <div class="table-wrap">
            <table>
                <thead><tr><th scope="col">Персонаж</th><th scope="col">Актёр</th><th scope="col" class="n">Тайм-код</th><th scope="col" class="n">Микрофон</th></tr></thead>
                <tbody>
                <tr>
                    <td>Рассказчик</td>
                    <td><span class="person"><span class="avatar" style="--player:#5b9dff"><svg aria-hidden="true"><use href="${icons}#av-headphones"/></svg></span><b>VoiceMaster</b></span></td>
                    <td class="n num">0:01 – 0:08</td>
                    <td class="n"><span class="mic-dot on" title="Включён"></span></td>
                </tr>
                <tr>
                    <td>Посетитель зоопарка</td>
                    <td><span class="person"><span class="avatar" style="--player:#5ee6a8"><svg aria-hidden="true"><use href="${icons}#av-star"/></svg></span><b>Viewer_01</b></span></td>
                    <td class="n num">0:09 – 0:16</td>
                    <td class="n"><span class="mic-dot" title="Выключен"></span></td>
                </tr>
                </tbody>
            </table>
        </div>
    </section>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
