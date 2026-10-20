<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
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

                <div class="field ${not empty errors.voiceTags ? 'has-error' : ''}">
                    <label for="voiceTags">Голосовые теги</label>
                    <input id="voiceTags" type="text" name="voiceTags" value="<c:out value='${voiceTags}'/>"
                           maxlength="255" placeholder="баритон, аниме, злодей">
                    <span class="hint">По ним организаторы подбирают актёров на роли</span>
                    <c:if test="${not empty errors.voiceTags}"><span class="field-error"><c:out value="${errors.voiceTags}"/></span></c:if>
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
