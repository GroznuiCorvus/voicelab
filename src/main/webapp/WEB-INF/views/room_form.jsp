<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="isEdit" value="${mode == 'edit'}"/>
<c:set var="pageTitle" value="${isEdit ? 'Редактирование комнаты' : 'Новая комната'}"/>
<c:set var="nav" value="rooms"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<div class="settings">
    <div class="title-row">
        <div>
            <h1>${isEdit ? 'Редактирование комнаты' : 'Новая комната'}</h1>
            <p class="sub">Студия для совместной озвучки видео с YouTube</p>
        </div>
    </div>

    <c:if test="${not empty errors}"><div class="notice notice-error" role="alert">Исправьте ошибки в форме</div></c:if>

    <form method="post" action="${ctx}/rooms/${isEdit ? 'edit' : 'new'}" novalidate>
        <c:if test="${isEdit}"><input type="hidden" name="id" value="${id}"></c:if>

        <section class="settings-section">
            <div class="settings-label">
                <h2>Сцена</h2>
                <p>Название видят все в списке комнат. В описании напишите, что озвучиваете и сколько ролей.</p>
            </div>
            <div class="panel">
                <div class="field ${not empty errors.title ? 'has-error' : ''}">
                    <label for="title">Название</label>
                    <input id="title" type="text" name="title" value="<c:out value='${title}'/>" maxlength="100"
                           placeholder="Озвучка аниме, серия 2" required autofocus>
                    <c:if test="${not empty errors.title}"><span class="field-error"><c:out value="${errors.title}"/></span></c:if>
                </div>
                <div class="field ${not empty errors.description ? 'has-error' : ''}">
                    <label for="description">Описание, необязательно</label>
                    <textarea id="description" name="description" rows="3" maxlength="1000"
                              placeholder="Три персонажа, сцена в зоопарке"><c:out value="${description}"/></textarea>
                    <c:if test="${not empty errors.description}"><span class="field-error"><c:out value="${errors.description}"/></span></c:if>
                </div>
            </div>
        </section>

        <section class="settings-section">
            <div class="settings-label">
                <h2>Видео</h2>
                <p>Подойдёт любая ссылка YouTube: обычная, короткая youtu.be, Shorts или встроенный плеер. В базе она сохранится в одном виде.</p>
            </div>
            <div class="panel">
                <div class="field ${not empty errors.videoUrl ? 'has-error' : ''}">
                    <label for="videoUrl">Ссылка на видео YouTube</label>
                    <input id="videoUrl" type="url" name="videoUrl" value="<c:out value='${videoUrl}'/>" maxlength="500"
                           placeholder="https://www.youtube.com/watch?v=dQw4w9WgXcQ" required>
                    <c:if test="${not empty errors.videoUrl}"><span class="field-error"><c:out value="${errors.videoUrl}"/></span></c:if>
                </div>
            </div>
        </section>

        <section class="settings-section">
            <div class="settings-label">
                <h2>Доступ</h2>
                <p>Открытую комнату видят все игроки. Комнату по приглашению — только вы и те, кому вы дадите ссылку.</p>
            </div>
            <div class="panel">
                <div class="field">
                    <label for="privacy">Кто видит комнату</label>
                    <select id="privacy" name="privacy">
                        <option value="PUBLIC" ${privacy != 'PRIVATE' ? 'selected' : ''}>Все игроки</option>
                        <option value="PRIVATE" ${privacy == 'PRIVATE' ? 'selected' : ''}>Только по приглашению</option>
                    </select>
                </div>
                <c:if test="${isEdit}">
                    <div class="field">
                        <label for="status">Статус</label>
                        <select id="status" name="status">
                            <option value="ACTIVE" ${status != 'FINISHED' ? 'selected' : ''}>Идёт озвучка</option>
                            <option value="FINISHED" ${status == 'FINISHED' ? 'selected' : ''}>Завершена</option>
                        </select>
                    </div>
                </c:if>
                <div class="form-actions">
                    <a class="btn btn-ghost" href="${ctx}/rooms">Отмена</a>
                    <c:choose>
                        <c:when test="${isEdit}"><button type="submit" class="btn btn-primary" data-confirm="Сохранить изменения?">Сохранить</button></c:when>
                        <c:otherwise><button type="submit" class="btn btn-primary">Создать комнату</button></c:otherwise>
                    </c:choose>
                </div>
            </div>
        </section>
    </form>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
