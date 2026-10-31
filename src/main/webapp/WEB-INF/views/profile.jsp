<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fn" uri="http://java.sun.com/jsp/jstl/functions" %>
<c:set var="pageTitle" value="Профиль игрока"/>
<c:set var="nav" value="profile"/>
<c:set var="pageScripts" value="profile,mic-check"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Готов ли я к игре — как меня видят и слышно ли меня?» --%>
<div class="settings">
    <div class="title-row">
        <div>
            <h1>Профиль игрока</h1>
            <p class="sub"><c:out value="${me.username}"/> · <c:out value="${me.roleTitle}"/> · <c:out value="${me.email}"/></p>
        </div>
    </div>

    <c:if test="${not empty message}"><div class="notice notice-success"><c:out value="${message}"/></div></c:if>

    <%-- ===== Статистика и значки (после плана): считаются по сыгранным раундам, голосам, дублям и лайкам ===== --%>
    <section class="settings-section stats-section" aria-labelledby="stats-title" data-stats>
        <div class="settings-label">
            <h2 id="stats-title">Ваши успехи</h2>
            <p>Учитываются раунды с итогами. Победа — больше всех голосов в параллельном раунде; при равенстве побеждают все лидеры.</p>
            <dl class="stat-grid">
                <div class="stat"><dt>Раунды</dt><dd class="num" data-stat="rounds">${stats.rounds}</dd></div>
                <div class="stat"><dt>Победы</dt><dd class="num" data-stat="wins">${stats.wins}</dd></div>
                <div class="stat"><dt>Очки</dt><dd class="num" data-stat="points">${stats.points}</dd></div>
                <div class="stat"><dt>Голоса за вас</dt><dd class="num" data-stat="votes">${stats.votes}</dd></div>
                <div class="stat"><dt>Лайки</dt><dd class="num" data-stat="likes">${stats.likes}</dd></div>
                <div class="stat"><dt>Дубли</dt><dd class="num" data-stat="takes">${stats.takes}</dd></div>
            </dl>
        </div>
        <div class="panel">
            <header><h2>Значки</h2><span class="meta"><span class="num" data-earned>${stats.earnedCount}</span> из ${fn:length(stats.achievements)}</span></header>
            <ul class="badge-grid">
                <c:forEach var="b" items="${stats.achievements}">
                    <li class="badge ${b.earned ? 'is-earned' : ''}" data-badge="${b.achievement.code}">
                        <span class="badge-icon"><svg aria-hidden="true"><use href="${icons}#${b.achievement.icon}"/></svg></span>
                        <span class="badge-body">
                            <b>${b.achievement.title}</b>
                            <small>${b.achievement.description}</small>
                            <c:choose>
                                <c:when test="${b.earned}"><span class="pill pill-positive">Получен</span></c:when>
                                <c:otherwise>
                                    <span class="badge-progress" role="progressbar" aria-label="${b.achievement.title}"
                                          aria-valuemin="0" aria-valuemax="${b.achievement.goal}" aria-valuenow="${b.current}"><span style="width:${b.percent}%"></span></span>
                                    <small class="num">${b.current} из ${b.achievement.goal}</small>
                                </c:otherwise>
                            </c:choose>
                        </span>
                    </li>
                </c:forEach>
            </ul>
        </div>
    </section>

    <%-- ===== Как вас видят ===== --%>
    <form method="post" action="${ctx}/profile">
        <input type="hidden" name="action" value="profile">
        <section class="settings-section">
            <div class="settings-label">
                <h2>Как вас видят в лобби</h2>
                <p>Аватар и цвет отмечают вас в списке игроков, а цветом подсвечиваются ваши реплики в студии.</p>
                <div class="well lobby-preview" data-profile-preview aria-label="Так вы выглядите в списке лобби">
                    <div class="row">
                        <span class="avatar" style="--player:${playerColor}"><svg aria-hidden="true"><use href="${icons}#av-${avatar}"/></svg></span>
                        <span class="grow"><b><c:out value="${me.username}"/></b><span class="sub">Ведущий · готов</span></span>
                        <span class="mic-dot on" title="Микрофон включён"></span>
                    </div>
                </div>
            </div>
            <div class="panel">
                <fieldset class="field ${not empty errors.avatar ? 'has-error' : ''}">
                    <legend>Аватар</legend>
                    <div class="avatar-grid">
                        <c:forEach var="a" items="${avatars}">
                            <label class="option" title="${a.value}">
                                <input type="radio" name="avatar" value="${a.key}" ${a.key == avatar ? 'checked' : ''}>
                                <span class="avatar" style="--player:${playerColor}"><svg aria-hidden="true"><use href="${icons}#av-${a.key}"/></svg></span>
                                <span class="visually-hidden">${a.value}</span>
                            </label>
                        </c:forEach>
                    </div>
                    <c:if test="${not empty errors.avatar}"><span class="field-error"><c:out value="${errors.avatar}"/></span></c:if>
                </fieldset>

                <fieldset class="field ${not empty errors.playerColor ? 'has-error' : ''}">
                    <legend>Цвет игрока</legend>
                    <div class="color-grid">
                        <c:forEach var="col" items="${colors}">
                            <label class="option" title="${col.value}">
                                <input type="radio" name="playerColor" value="${col.key}" ${col.key == playerColor ? 'checked' : ''}>
                                <span class="swatch" style="--player:${col.key}"></span>
                                <span class="visually-hidden">${col.value}</span>
                            </label>
                        </c:forEach>
                    </div>
                    <c:if test="${not empty errors.playerColor}"><span class="field-error"><c:out value="${errors.playerColor}"/></span></c:if>
                </fieldset>

                <div class="field ${not empty errors.bio ? 'has-error' : ''}">
                    <label for="bio">О себе</label>
                    <textarea id="bio" name="bio" rows="3" maxlength="300"
                              placeholder="Какие роли любите озвучивать, какой у вас голос"><c:out value='${bio}'/></textarea>
                    <span class="hint">Расскажите другим игрокам о себе, до 300 символов</span>
                    <c:if test="${not empty errors.bio}"><span class="field-error"><c:out value="${errors.bio}"/></span></c:if>
                </div>

                <div class="form-actions"><button type="submit" class="btn btn-primary">Сохранить профиль</button></div>
            </div>
        </section>
    </form>

    <%-- ===== Микрофон ===== --%>
    <section class="settings-section" data-mic-check>
        <div class="settings-label">
            <h2>Микрофон</h2>
            <p>В студии каждая реплика записывается отдельным дублем. Говорите обычным голосом: зелёная полоса должна доходить примерно до середины.</p>
        </div>
        <div class="panel">
            <div class="field">
                <label for="micDevice">Устройство</label>
                <select id="micDevice" data-mic-device disabled>
                    <option value="">Нажмите «Проверить», чтобы увидеть список</option>
                </select>
            </div>
            <div class="mic-meter" role="img" aria-label="Уровень сигнала микрофона"><span data-mic-level></span></div>
            <div class="mic-scale" aria-hidden="true"><span>−60 дБ</span><span>−30 дБ</span><span>0 дБ</span></div>
            <p class="mic-status" data-mic-status>Микрофон выключен</p>
            <div class="form-actions">
                <button type="button" class="btn" data-mic-start>Проверить</button>
                <button type="button" class="btn btn-ghost" data-mic-stop hidden>Выключить</button>
                <button type="button" class="btn" data-mic-record>Записать 3 секунды</button>
            </div>
            <audio class="mic-playback" data-mic-playback controls hidden></audio>
        </div>
    </section>

    <%-- ===== Пароль ===== --%>
    <section class="settings-section">
        <div class="settings-label">
            <h2>Пароль</h2>
            <p>Не меньше 6 символов, хотя бы одна буква и одна цифра. Текущая сессия останется открытой.</p>
        </div>
        <div class="panel">
            <form method="post" action="${ctx}/profile" data-validate novalidate>
                <input type="hidden" name="action" value="password">
                <div class="field ${not empty passwordErrors.currentPassword ? 'has-error' : ''}">
                    <label for="currentPassword">Текущий пароль</label>
                    <input id="currentPassword" type="password" name="currentPassword" autocomplete="current-password"
                           required data-required-message="Введите текущий пароль">
                    <c:if test="${not empty passwordErrors.currentPassword}"><span class="field-error"><c:out value="${passwordErrors.currentPassword}"/></span></c:if>
                </div>
                <div class="field ${not empty passwordErrors.newPassword ? 'has-error' : ''}">
                    <label for="newPassword">Новый пароль</label>
                    <input id="newPassword" type="password" name="newPassword" autocomplete="new-password"
                           required data-required-message="Придумайте новый пароль" data-rule="password" data-strength>
                    <c:if test="${not empty passwordErrors.newPassword}"><span class="field-error"><c:out value="${passwordErrors.newPassword}"/></span></c:if>
                </div>
                <div class="field ${not empty passwordErrors.confirmPassword ? 'has-error' : ''}">
                    <label for="confirmPassword">Повторите новый пароль</label>
                    <input id="confirmPassword" type="password" name="confirmPassword" autocomplete="new-password"
                           required data-required-message="Повторите новый пароль" data-match="newPassword">
                    <c:if test="${not empty passwordErrors.confirmPassword}"><span class="field-error"><c:out value="${passwordErrors.confirmPassword}"/></span></c:if>
                </div>
                <div class="form-actions"><button type="submit" class="btn" data-confirm="Сменить пароль?">Сменить пароль</button></div>
            </form>
        </div>
    </section>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
