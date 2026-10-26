<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fn" uri="http://java.sun.com/jsp/jstl/functions" %>
<c:set var="pageTitle" value="Администрирование"/>
<c:set var="nav" value="admin"/>
<c:set var="pageScripts" value="admin"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Что требует решения модератора?» — пользователи, жалобы на паки, открытые лобби и журнал (день 20).
     Действия — обычные формы POST; admin.js открывает окно блокировки и спрашивает подтверждение. --%>
<div class="title-row">
    <div>
        <h1>Администрирование</h1>
        <p class="sub">Новых жалоб: <span class="num">${reportCount}</span> · открытых лобби: <span class="num">${lobbyCount}</span></p>
    </div>
</div>

<c:if test="${not empty flash}">
    <div class="notice ${fn:startsWith(flash, 'ok:') ? 'notice-success' : 'notice-error'}" role="status"><c:out value="${fn:substringAfter(flash, ':')}"/></div>
</c:if>

<nav class="tabs" aria-label="Разделы администрирования">
    <a href="${ctx}/admin?tab=users" ${tab == 'users' ? 'aria-current="page"' : ''}>Пользователи</a>
    <a href="${ctx}/admin?tab=packs" ${tab == 'packs' ? 'aria-current="page"' : ''}>Паки и жалобы <span class="tab-count num">${reportCount}</span></a>
    <a href="${ctx}/admin?tab=lobbies" ${tab == 'lobbies' ? 'aria-current="page"' : ''}>Лобби <span class="tab-count num">${lobbyCount}</span></a>
    <a href="${ctx}/admin?tab=log" ${tab == 'log' ? 'aria-current="page"' : ''}>Журнал</a>
</nav>

<c:choose>
<%-- ======================== Пользователи ======================== --%>
<c:when test="${tab == 'users'}">
    <form class="toolbar" action="${ctx}/admin" method="get" role="search">
        <input type="hidden" name="tab" value="users">
        <label class="visually-hidden" for="admin-q">Логин или email</label>
        <input id="admin-q" type="search" name="q" value="<c:out value='${q}'/>" placeholder="Логин или email">
        <label class="visually-hidden" for="admin-role">Роль</label>
        <select id="admin-role" name="role">
            <option value="">Все роли</option>
            <option value="ADMIN" ${role == 'ADMIN' ? 'selected' : ''}>Администраторы</option>
            <option value="MAIN_USER" ${role == 'MAIN_USER' ? 'selected' : ''}>Организаторы</option>
            <option value="GUEST" ${role == 'GUEST' ? 'selected' : ''}>Гости</option>
        </select>
        <label class="check"><input type="checkbox" name="blocked" value="1" ${blocked ? 'checked' : ''}>Только заблокированные</label>
        <button type="submit" class="btn">Найти</button>
        <span class="spacer"></span>
        <span class="count">Найдено: <span class="num">${fn:length(users)}</span></span>
    </form>
    <div class="table-wrap">
        <table class="admin-table">
            <thead><tr><th scope="col">Пользователь</th><th scope="col">Роль</th><th scope="col">Состояние</th><th scope="col"><span class="visually-hidden">Действия</span></th></tr></thead>
            <tbody>
            <c:forEach var="u" items="${users}">
                <tr>
                    <td>
                        <div class="cell-user">
                            <span class="avatar" style="--player:${u.color}"><svg aria-hidden="true"><use href="${icons}#av-${u.avatarKey}"/></svg></span>
                            <span><b><c:out value="${u.username}"/></b><span class="sub"><c:out value="${u.email}"/></span></span>
                        </div>
                    </td>
                    <td>
                        <c:choose>
                            <c:when test="${u.id == me.id}">${u.roleTitle} <span class="sub">это вы</span></c:when>
                            <c:otherwise>
                                <form method="post" action="${ctx}/admin/users/role" class="role-form">
                                    <input type="hidden" name="userId" value="${u.id}">
                                    <label class="visually-hidden" for="role-${u.id}">Роль <c:out value="${u.username}"/></label>
                                    <select id="role-${u.id}" name="role" data-autosubmit>
                                        <option value="MAIN_USER" ${u.roleType == 'MAIN_USER' ? 'selected' : ''}>Организатор</option>
                                        <option value="GUEST" ${u.roleType == 'GUEST' ? 'selected' : ''}>Гость</option>
                                        <option value="ADMIN" ${u.roleType == 'ADMIN' ? 'selected' : ''}>Администратор</option>
                                    </select>
                                    <button type="submit" class="btn btn-sm" data-no-js>Сменить</button>
                                </form>
                            </c:otherwise>
                        </c:choose>
                    </td>
                    <td>
                        <c:choose>
                            <c:when test="${u.blocked}"><span class="pill pill-negative">Заблокирован ${u.blockedText}</span><span class="sub"><c:out value="${u.blockReason}"/></span></c:when>
                            <c:otherwise><span class="pill">Активен</span></c:otherwise>
                        </c:choose>
                    </td>
                    <td class="cell-actions">
                        <c:if test="${u.id != me.id}">
                            <c:choose>
                                <c:when test="${u.blocked}">
                                    <form method="post" action="${ctx}/admin/users/unblock" class="inline">
                                        <input type="hidden" name="userId" value="${u.id}">
                                        <button type="submit" class="btn btn-sm">Разблокировать</button>
                                    </form>
                                </c:when>
                                <c:when test="${not u.admin}">
                                    <button type="button" class="btn btn-sm btn-danger" data-block="${u.id}" data-name="<c:out value='${u.username}'/>">Заблокировать</button>
                                </c:when>
                            </c:choose>
                        </c:if>
                    </td>
                </tr>
            </c:forEach>
            </tbody>
        </table>
    </div>

    <%-- Окно блокировки: причину и срок увидит пользователь на странице входа --%>
    <dialog class="dialog" id="block-dialog" aria-labelledby="block-title" data-block-dialog>
        <form method="post" action="${ctx}/admin/users/block">
            <h2 id="block-title">Заблокировать <span data-block-name></span></h2>
            <p class="hint">Пользователь сразу выйдет из всех сессий и лобби и не сможет войти до конца срока.</p>
            <input type="hidden" name="userId" data-block-id>
            <div class="field">
                <label for="block-days">Срок</label>
                <select id="block-days" name="days">
                    <option value="1">1 день</option>
                    <option value="7" selected>7 дней</option>
                    <option value="30">30 дней</option>
                    <option value="0">Навсегда</option>
                </select>
            </div>
            <div class="field">
                <label for="block-reason">Причина</label>
                <textarea id="block-reason" name="reason" rows="3" maxlength="300" required placeholder="Например: оскорбления в чате лобби"></textarea>
            </div>
            <div class="form-actions">
                <button type="button" class="btn" data-dialog-close>Отмена</button>
                <button type="submit" class="btn btn-primary">Заблокировать</button>
            </div>
        </form>
    </dialog>
</c:when>

<%-- ======================== Паки и жалобы ======================== --%>
<c:when test="${tab == 'packs'}">
    <c:if test="${empty queue}"><p class="empty">Новых жалоб нет, скрытых паков нет.</p></c:if>
    <div class="moderation-list">
        <c:forEach var="p" items="${queue}">
            <section class="panel" aria-labelledby="mod-${p.id}">
                <header>
                    <h2 id="mod-${p.id}"><a href="${ctx}/packs/${p.id}"><c:out value="${p.title}"/></a></h2>
                    <span class="meta"><c:out value="${p.film}"/> · автор <c:out value="${p.author}"/>
                        · <span class="pill ${p.status == 'HIDDEN' ? 'pill-negative' : ''}">${p.status == 'HIDDEN' ? 'Скрыт' : 'В каталоге'}</span></span>
                </header>
                <c:if test="${not empty p.reports}">
                    <ul class="report-list">
                        <c:forEach var="r" items="${p.reports}">
                            <li><span class="pill pill-warning"><c:out value="${r.reason}"/></span>
                                <span class="grow"><c:out value="${empty r.comment ? 'без пояснения' : r.comment}"/></span>
                                <small><c:out value="${r.user}"/> · ${r.time}</small></li>
                        </c:forEach>
                    </ul>
                </c:if>
                <c:choose>
                    <c:when test="${p.status == 'HIDDEN'}">
                        <p class="hint">Причина скрытия: <c:out value="${p.hiddenReason}"/></p>
                        <form method="post" action="${ctx}/admin/packs/restore" class="mod-actions">
                            <input type="hidden" name="packId" value="${p.id}">
                            <button type="submit" class="btn">Восстановить в каталоге</button>
                        </form>
                    </c:when>
                    <c:otherwise>
                        <form method="post" action="${ctx}/admin/packs/hide" class="mod-actions">
                            <input type="hidden" name="packId" value="${p.id}">
                            <label class="visually-hidden" for="hide-${p.id}">Причина скрытия</label>
                            <input id="hide-${p.id}" class="input" type="text" name="reason" maxlength="300" required placeholder="Причина — её увидит автор">
                            <button type="submit" class="btn btn-danger">Скрыть пак</button>
                        </form>
                        <form method="post" action="${ctx}/admin/packs/reject" class="mod-actions">
                            <input type="hidden" name="packId" value="${p.id}">
                            <button type="submit" class="btn" data-confirm="Отклонить жалобы? Пак останется в каталоге.">Отклонить жалобы</button>
                        </form>
                    </c:otherwise>
                </c:choose>
            </section>
        </c:forEach>
    </div>
</c:when>

<%-- ======================== Лобби ======================== --%>
<c:when test="${tab == 'lobbies'}">
    <c:choose>
        <c:when test="${empty lobbies}"><p class="empty">Сейчас открытых лобби нет.</p></c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="admin-table">
                    <thead><tr><th scope="col">Лобби</th><th scope="col">Пак и режим</th><th scope="col">Игроки</th><th scope="col">Сейчас</th><th scope="col"><span class="visually-hidden">Действия</span></th></tr></thead>
                    <tbody>
                    <c:forEach var="l" items="${lobbies}">
                        <tr>
                            <td><b class="num">${l.code}</b><span class="sub">ведущий <c:out value="${empty l.host ? '—' : l.host}"/></span></td>
                            <td><c:out value="${empty l.pack ? 'пак не выбран' : l.pack}"/><span class="sub">${l.mode}</span></td>
                            <td><c:forEach var="n" items="${l.players}" varStatus="s"><c:out value="${n}"/>${s.last ? '' : ', '}</c:forEach>
                                <span class="sub">на связи ${l.online} из ${fn:length(l.players)}</span></td>
                            <td>${l.started ? '<span class="pill pill-positive">Идёт раунд</span>' : '<span class="pill">В лобби</span>'}</td>
                            <td class="cell-actions">
                                <form method="post" action="${ctx}/admin/lobbies/close" class="inline">
                                    <input type="hidden" name="code" value="${l.code}">
                                    <button type="submit" class="btn btn-sm btn-danger" data-confirm="Закрыть лобби ${l.code}? Все игроки выйдут, раунд завершится.">Закрыть</button>
                                </form>
                            </td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </c:otherwise>
    </c:choose>
</c:when>

<%-- ======================== Журнал ======================== --%>
<c:otherwise>
    <form class="toolbar" action="${ctx}/admin" method="get" role="search">
        <input type="hidden" name="tab" value="log">
        <label class="visually-hidden" for="log-q">Кто или над чем</label>
        <input id="log-q" type="search" name="q" value="<c:out value='${q}'/>" placeholder="Администратор, логин, пак или код">
        <label class="visually-hidden" for="log-action">Действие</label>
        <select id="log-action" name="action">
            <option value="">Все действия</option>
            <c:forEach var="a" items="${actions}"><option value="${a.name}" ${action == a.name ? 'selected' : ''}>${a.title}</option></c:forEach>
        </select>
        <button type="submit" class="btn">Показать</button>
        <span class="spacer"></span>
        <span class="count">Записей: <span class="num">${fn:length(log)}</span></span>
    </form>
    <c:choose>
        <c:when test="${empty log}"><p class="empty">Действий пока не было.</p></c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="admin-table">
                    <thead><tr><th scope="col">Когда</th><th scope="col">Кто</th><th scope="col">Что</th><th scope="col">Над чем</th><th scope="col">Подробности</th></tr></thead>
                    <tbody>
                    <c:forEach var="e" items="${log}">
                        <tr>
                            <td class="num">${e.time}</td>
                            <td><c:out value="${e.admin}"/></td>
                            <td>${e.actionTitle}</td>
                            <td><c:out value="${e.targetName}"/><span class="sub">${e.target == 'USER' ? 'пользователь' : e.target == 'PACK' ? 'пак' : 'лобби'} #${e.targetId}</span></td>
                            <td><c:out value="${empty e.details ? '—' : e.details}"/></td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </c:otherwise>
    </c:choose>
</c:otherwise>
</c:choose>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
