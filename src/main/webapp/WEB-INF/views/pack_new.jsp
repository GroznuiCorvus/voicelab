<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Новый пак"/>
<c:set var="nav" value="newpack"/>
<c:set var="pageScripts" value="pack-new"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Какую сцену и с какого по какой момент будем озвучивать?» — мастер создателя паков (день 11).
     Файлы загружаются скриптом pack-new.js в /upload, форма отправляет только их адреса.
     Без JavaScript работает вариант со ссылкой (YouTube, VK Видео, Rutube) и тайм-кодами числами. --%>
<div class="settings">
    <div class="title-row">
        <div>
            <h1>Новый пак</h1>
            <p class="sub">Выберите видео, вырежьте сцену до 2 минут и подпишите её. Реплики разметите на следующем шаге.</p>
        </div>
    </div>

    <ol class="stepper" aria-label="Шаги мастера" data-stepper>
        <li data-step="source" aria-current="step"><span class="num">1</span>Видео</li>
        <li data-step="clip"><span class="num">2</span>Фрагмент</li>
        <li data-step="extras"><span class="num">3</span>Превью и звук</li>
        <li data-step="details"><span class="num">4</span>Описание</li>
    </ol>

    <c:if test="${not empty errors}"><div class="notice notice-error" role="alert">Исправьте ошибки в форме</div></c:if>

    <form method="post" action="${ctx}/packs/new" novalidate data-pack-form data-ctx="${ctx}">
        <input type="hidden" name="videoUrl" value="<c:out value='${videoUrl}'/>" data-video-url>
        <input type="hidden" name="posterUrl" value="<c:out value='${posterUrl}'/>" data-poster-url>
        <input type="hidden" name="backgroundUrl" value="<c:out value='${backgroundUrl}'/>" data-background-url>

        <%-- ===== Шаг 1. Видео ===== --%>
        <section class="settings-section" id="step-source">
            <div class="settings-label">
                <h2>1. Видео</h2>
                <p>Свой файл MP4 или WebM до 100 МБ либо ссылка на ролик YouTube, VK Видео или Rutube. Загружайте только то, что можно показывать: своё видео, ролик с открытой лицензией, официальный трейлер или отрывок.</p>
            </div>
            <div class="panel">
                <fieldset class="segmented" role="radiogroup" aria-label="Источник видео">
                    <label><input type="radio" name="source" value="LOCAL" ${source != 'LINK' ? 'checked' : ''} data-source>Файл с компьютера</label>
                    <label><input type="radio" name="source" value="LINK" ${source == 'LINK' ? 'checked' : ''} data-source>Ссылка на ролик</label>
                </fieldset>

                <div class="field ${not empty errors.videoUrl ? 'has-error' : ''}" data-for-source="LOCAL">
                    <span class="label" id="videoFile-label">Видеофайл</span>
                    <%-- Своя кнопка вместо системной: у системной подписи на языке браузера («Choose File») --%>
                    <div class="file-pick">
                        <label class="btn" for="videoFile">Выбрать видео</label>
                        <input id="videoFile" class="visually-hidden" type="file" accept="video/mp4,video/webm,.mp4,.webm"
                               aria-labelledby="videoFile-label" data-upload="video">
                        <span class="faint" data-file-name="video">Файл не выбран</span>
                    </div>
                    <span class="hint">MP4 или WebM, не больше 100 МБ. Загрузка работает со включённым JavaScript.</span>
                    <div class="upload-progress" data-progress="video" hidden><span></span></div>
                    <span class="upload-status" data-status="video" role="status"></span>
                    <c:if test="${not empty errors.videoUrl}"><span class="field-error"><c:out value="${errors.videoUrl}"/></span></c:if>
                </div>

                <%-- Поиск фильма: Кинопоиск отдаёт название, год, постер и трейлеры — сами фильмы не отдаёт (VideoSourceController) --%>
                <c:choose>
                    <c:when test="${kinopoisk}">
                        <div class="field film-search" data-for-source="LINK" data-film-search>
                            <label for="filmQuery">Найти фильм на Кинопоиске</label>
                            <div class="film-search-row">
                                <input id="filmQuery" type="search" maxlength="100" placeholder="Например, Шрек" autocomplete="off" data-film-query>
                                <button type="button" class="btn" data-film-find>Найти</button>
                            </div>
                            <span class="hint">Выберите фильм и его трейлер или отрывок — ссылка и название подставятся сами.</span>
                            <span class="upload-status" data-film-status role="status"></span>
                            <ul class="film-results" data-film-results hidden></ul>
                            <ul class="film-videos" data-film-videos hidden></ul>
                        </div>
                    </c:when>
                    <c:otherwise>
                        <p class="hint" data-for-source="LINK">Поиск фильма по Кинопоиску включается ключом API на сервере (kinopoisk.apiKey в conf/voicelab.properties).</p>
                    </c:otherwise>
                </c:choose>

                <div class="field ${not empty errors.link ? 'has-error' : ''}" data-for-source="LINK">
                    <label for="link">Ссылка на ролик</label>
                    <input id="link" type="url" name="link" value="<c:out value='${link}'/>" maxlength="2000"
                           placeholder="https://www.youtube.com/watch?v=eRsGyueVLvQ" data-link>
                    <span class="hint">YouTube, VK Видео или Rutube: обычная ссылка, «Поделиться» или код встраивания. Ссылка с отметкой времени (например, &amp;t=95) сразу задаёт начало сцены.</span>
                    <span class="upload-status" data-link-status role="status"></span>
                    <c:if test="${not empty errors.link}"><span class="field-error"><c:out value="${errors.link}"/></span></c:if>
                </div>
            </div>
        </section>

        <%-- ===== Шаг 2. Фрагмент ===== --%>
        <section class="settings-section" id="step-clip">
            <div class="settings-label">
                <h2>2. Фрагмент</h2>
                <p>Сцена для озвучки — от 5 секунд до 2 минут. Перемотайте видео и задайте начало и конец ползунками или кнопками «с этого кадра».</p>
            </div>
            <div class="panel">
                <div class="clip-preview" data-clip-preview hidden>
                    <video data-video preload="metadata" playsinline controls></video>
                    <img data-link-thumb alt="Превью ролика" width="480" height="270" hidden>
                </div>
                <div class="timeline" data-timeline hidden aria-hidden="true"><span class="timeline-range" data-timeline-range></span><span class="timeline-head" data-timeline-head></span></div>

                <div class="clip-fields ${not empty errors.clip ? 'has-error' : ''}">
                    <div class="field">
                        <label for="clipStart">Начало, с</label>
                        <input id="clipStart" type="number" name="clipStart" value="<c:out value='${clipStart}'/>" min="0" step="0.1" inputmode="decimal" data-clip="start">
                        <input type="range" min="0" max="60" step="0.1" value="0" aria-label="Начало фрагмента" data-slider="start" hidden>
                        <button type="button" class="btn btn-sm" data-mark="start" hidden>С этого кадра</button>
                    </div>
                    <div class="field">
                        <label for="clipEnd">Конец, с</label>
                        <input id="clipEnd" type="number" name="clipEnd" value="<c:out value='${clipEnd}'/>" min="0" step="0.1" inputmode="decimal" data-clip="end">
                        <input type="range" min="0" max="60" step="0.1" value="60" aria-label="Конец фрагмента" data-slider="end" hidden>
                        <button type="button" class="btn btn-sm" data-mark="end" hidden>По этот кадр</button>
                    </div>
                </div>
                <p class="clip-length" data-clip-length role="status"></p>
                <c:if test="${not empty errors.clip}"><span class="field-error"><c:out value="${errors.clip}"/></span></c:if>
            </div>
        </section>

        <%-- ===== Шаг 3. Превью и фоновая дорожка ===== --%>
        <section class="settings-section" id="step-extras">
            <div class="settings-label">
                <h2>3. Превью и звук</h2>
                <p>Кадр-превью показывается в каталоге. Фоновая дорожка — музыка и шумы сцены без голосов; если её нет, во время реплик игроков оригинальный звук будет приглушаться.</p>
            </div>
            <div class="panel">
                <div class="field ${not empty errors.posterUrl ? 'has-error' : ''}" data-for-source="LOCAL">
                    <span class="label">Кадр-превью</span>
                    <div class="poster-pick">
                        <img data-poster-preview alt="Выбранный кадр" width="320" height="180" ${empty posterUrl ? 'hidden' : ''}
                             src="${empty posterUrl ? '' : ctx}<c:out value='${posterUrl}'/>">
                        <canvas data-poster-canvas hidden></canvas>
                        <button type="button" class="btn" data-poster-take disabled>Взять текущий кадр</button>
                    </div>
                    <span class="upload-status" data-status="poster" role="status"></span>
                    <c:if test="${not empty errors.posterUrl}"><span class="field-error"><c:out value="${errors.posterUrl}"/></span></c:if>
                </div>
                <p class="hint" data-for-source="LINK">Превью берётся с YouTube и Rutube; у ролика VK Видео в каталоге будет заглушка.</p>

                <div class="field ${not empty errors.backgroundUrl ? 'has-error' : ''}">
                    <span class="label" id="backgroundFile-label">Фоновая дорожка без голосов, необязательно</span>
                    <div class="file-pick">
                        <label class="btn" for="backgroundFile">Выбрать дорожку</label>
                        <input id="backgroundFile" class="visually-hidden" type="file" accept="audio/mpeg,audio/wav,.mp3,.wav"
                               aria-labelledby="backgroundFile-label" data-upload="audio">
                        <span class="faint" data-file-name="audio">Файл не выбран</span>
                    </div>
                    <span class="hint">MP3 или WAV, не больше 20 МБ.</span>
                    <div class="upload-progress" data-progress="audio" hidden><span></span></div>
                    <span class="upload-status" data-status="audio" role="status"><c:if test="${not empty backgroundUrl}">Дорожка загружена</c:if></span>
                    <c:if test="${not empty errors.backgroundUrl}"><span class="field-error"><c:out value="${errors.backgroundUrl}"/></span></c:if>
                </div>
            </div>
        </section>

        <%-- ===== Шаг 4. Описание ===== --%>
        <section class="settings-section" id="step-details">
            <div class="settings-label">
                <h2>4. Описание</h2>
                <p>Название пака и фильма видят все в каталоге. Укажите правообладателя видео и лицензию, если она есть.</p>
            </div>
            <div class="panel">
                <div class="field ${not empty errors.title ? 'has-error' : ''}">
                    <label for="title">Название пака</label>
                    <input id="title" type="text" name="title" value="<c:out value='${title}'/>" maxlength="100" placeholder="Встреча с драконом" required>
                    <c:if test="${not empty errors.title}"><span class="field-error"><c:out value="${errors.title}"/></span></c:if>
                </div>
                <div class="field ${not empty errors.film ? 'has-error' : ''}">
                    <label for="film">Фильм или ролик</label>
                    <input id="film" type="text" name="film" value="<c:out value='${film}'/>" maxlength="100" placeholder="Sintel" required>
                    <c:if test="${not empty errors.film}"><span class="field-error"><c:out value="${errors.film}"/></span></c:if>
                </div>
                <div class="field ${not empty errors.credit ? 'has-error' : ''}">
                    <label for="credit">Правообладатель и лицензия, необязательно</label>
                    <input id="credit" type="text" name="credit" value="<c:out value='${credit}'/>" maxlength="200" placeholder="Blender Foundation, лицензия CC BY">
                    <c:if test="${not empty errors.credit}"><span class="field-error"><c:out value="${errors.credit}"/></span></c:if>
                </div>
                <div class="form-actions">
                    <a class="btn btn-ghost" href="${ctx}/home?tab=mine">Отмена</a>
                    <button type="submit" class="btn btn-primary" data-submit>Создать черновик</button>
                </div>
            </div>
        </section>
    </form>
</div>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
