<%@ page pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%-- Общая шапка всех страниц. Перед подключением страница задаёт:
     pageTitle — название экрана (вкладка браузера и строка навигации), nav — пункт меню (home / rooms / profile).
     Вошедший пользователь видит каркас приложения: боковая панель + верхняя строка + холст.
     Гость — строку с логотипом и колонку по центру. --%>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<c:set var="me" value="${sessionScope.user}"/>
<%-- Версия статики (StaticCacheFilter): файлы с ?v= браузер хранит год, после изменения файлов адрес другой --%>
<c:set var="v" value="?v=${applicationScope.assetVersion}"/>
<c:set var="icons" value="${ctx}/img/icons.svg${v}"/>
<!DOCTYPE html>
<html lang="ru">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><c:out value="${empty pageTitle ? 'VoiceLab' : pageTitle.concat(' — VoiceLab')}"/></title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600&display=swap">
    <link rel="stylesheet" href="${ctx}/css/style.css${v}">
    <%-- Тема подключается до отрисовки страницы, иначе светлая тема «мигала» бы тёмной --%>
    <script src="${ctx}/js/theme.js${v}"></script>
</head>
<body data-ctx="${ctx}" data-icons="${icons}" class="${empty me ? 'guest' : 'signed-in'}">
<c:choose>
<c:when test="${not empty me}">
<div class="app">
    <aside class="sidebar" id="sidebar" aria-label="Разделы">
        <a class="wordmark" href="${ctx}/home">
            <span class="wordmark-mark"><svg aria-hidden="true"><use href="${icons}#i-mark"/></svg></span>
            VoiceLab
        </a>

        <p class="group-label">Игра</p>
        <a class="nav-item" href="${ctx}/home" ${nav == 'home' ? 'aria-current="page"' : ''}>
            <svg class="icon" aria-hidden="true"><use href="${icons}#i-home"/></svg>Главная
        </a>
        <a class="nav-item" href="${ctx}/rooms" ${nav == 'rooms' ? 'aria-current="page"' : ''}>
            <svg class="icon" aria-hidden="true"><use href="${icons}#i-rooms"/></svg>Комнаты
        </a>
        <c:if test="${me.canManageRooms()}">
            <a class="nav-item" href="${ctx}/packs/new" ${nav == 'newpack' ? 'aria-current="page"' : ''}>
                <svg class="icon" aria-hidden="true"><use href="${icons}#i-plus"/></svg>Новый пак
            </a>
        </c:if>

        <c:if test="${me.admin}">
            <p class="group-label">Модерация</p>
            <a class="nav-item" href="${ctx}/admin" ${nav == 'admin' ? 'aria-current="page"' : ''}>
                <svg class="icon" aria-hidden="true"><use href="${icons}#i-shield"/></svg>Администрирование
            </a>
        </c:if>

        <p class="group-label">Аккаунт</p>
        <a class="nav-item" href="${ctx}/profile" ${nav == 'profile' ? 'aria-current="page"' : ''}>
            <svg class="icon" aria-hidden="true"><use href="${icons}#i-user"/></svg>Профиль игрока
        </a>

        <div class="bottom">
            <%-- Цвет и аватар берутся только из списков ProfileOptions, поэтому их можно выводить в style и href --%>
            <a class="person" href="${ctx}/profile">
                <span class="avatar" style="--player:${me.color}"><svg aria-hidden="true"><use href="${icons}#av-${me.avatarKey}"/></svg></span>
                <span><b><c:out value="${me.username}"/></b><small><c:out value="${me.roleTitle}"/></small></span>
            </a>
            <a class="nav-item" href="${ctx}/logout">
                <svg class="icon" aria-hidden="true"><use href="${icons}#i-logout"/></svg>Выйти
            </a>
        </div>
    </aside>

    <div class="main">
        <header class="topbar">
            <button type="button" class="btn btn-ghost btn-icon menu-toggle" data-menu-toggle aria-controls="sidebar" aria-expanded="false" aria-label="Открыть меню">
                <svg class="icon" aria-hidden="true"><use href="${icons}#i-menu"/></svg>
            </button>
            <nav class="crumbs" aria-label="Где вы">
                <a href="${ctx}/home">VoiceLab</a><span aria-hidden="true">/</span><b><c:out value="${empty pageTitle ? 'Главная' : pageTitle}"/></b>
            </nav>
            <div class="topbar-right">
                <button type="button" class="btn btn-ghost btn-icon theme-toggle" data-theme-toggle title="Сменить тему" aria-label="Сменить тему">
                    <svg class="icon" aria-hidden="true"><use href="${icons}#i-sun"/></svg>
                </button>
                <%-- Колокольчик уведомлений (день 20): список и счётчик заполняет notifications.js --%>
                <div class="bell" data-bell>
                    <button type="button" class="btn btn-ghost btn-icon" data-bell-toggle aria-expanded="false" aria-controls="bell-panel" aria-label="Уведомления">
                        <svg class="icon" aria-hidden="true"><use href="${icons}#i-bell"/></svg>
                        <span class="bell-count num" data-bell-count hidden>0</span>
                    </button>
                    <div class="bell-panel" id="bell-panel" data-bell-panel hidden>
                        <header><b>Уведомления</b><button type="button" class="btn btn-ghost btn-sm" data-bell-read>Прочитать все</button></header>
                        <ul class="bell-list" data-bell-list></ul>
                        <p class="hint" data-bell-empty>Уведомлений пока нет</p>
                    </div>
                </div>
                <span class="topbar-divider" aria-hidden="true"></span>
                <a class="person" href="${ctx}/profile" title="Профиль игрока">
                    <span class="avatar" style="--player:${me.color}"><svg aria-hidden="true"><use href="${icons}#av-${me.avatarKey}"/></svg></span>
                    <span class="person-text"><b><c:out value="${me.username}"/></b><small><c:out value="${me.roleTitle}"/></small></span>
                </a>
            </div>
        </header>

        <main class="canvas">
</c:when>
<c:otherwise>
<div class="main">
    <header class="topbar">
        <a class="wordmark" href="${ctx}/">
            <span class="wordmark-mark"><svg aria-hidden="true"><use href="${icons}#i-mark"/></svg></span>
            VoiceLab
        </a>
        <div class="topbar-right">
            <button type="button" class="btn btn-ghost btn-icon theme-toggle" data-theme-toggle title="Сменить тему" aria-label="Сменить тему">
                <svg class="icon" aria-hidden="true"><use href="${icons}#i-sun"/></svg>
            </button>
            <a class="btn btn-ghost" href="${ctx}/login">Войти</a>
            <a class="btn btn-primary" href="${ctx}/register">Регистрация</a>
        </div>
    </header>

    <main class="canvas">
</c:otherwise>
</c:choose>
