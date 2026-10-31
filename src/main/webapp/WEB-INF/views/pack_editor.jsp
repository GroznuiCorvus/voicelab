<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="pageTitle" value="Разметка реплик"/>
<c:set var="nav" value="newpack"/>
<c:set var="pageScripts" value="player,waveform,pack-editor"/>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<%-- Вопрос экрана: «Кто, когда и что говорит в этой сцене?» — редактор разметки пака (день 12).
     Разметка хранится в pack_characters и pack_lines; скрипт pack-editor.js сохраняет её сам каждые 10 секунд. --%>
<div class="editor" data-editor data-ctx="${ctx}" data-pack-id="${pack.id}"
     data-clip-start="${pack.clipStart}" data-clip-end="${pack.clipEnd}"
     data-source="${pack.sourceType}"
     data-video-src="${pack.embed ? pack.videoUrl : ctx.concat(pack.videoUrl)}"
     data-background="${empty pack.backgroundUrl ? '' : ctx.concat(pack.backgroundUrl)}">

    <div class="title-row">
        <div>
            <h1>Разметка: <c:out value="${pack.title}"/> <span class="pill">Черновик</span></h1>
            <p class="sub"><c:out value="${pack.film}"/> · фрагмент <span class="num">${pack.durationText}</span> · реплики отсчитываются от начала фрагмента</p>
        </div>
        <div class="actions">
            <span class="save-status" data-save-status role="status">Изменений нет</span>
            <button type="button" class="btn" data-save>Сохранить</button>
            <a class="btn btn-ghost" href="${ctx}/packs/${pack.id}">К паку</a>
        </div>
    </div>

    <div class="grid">
        <%-- ===== Плеер и суфлёр ===== --%>
        <section class="panel span-8" aria-labelledby="scene-title">
            <header><h2 id="scene-title">Сцена</h2><span class="meta num" data-clock>0:00.0 / ${pack.durationText}</span></header>
            <div class="editor-stage">
                <c:choose>
                    <c:when test="${pack.embed}"><div class="editor-video" id="youtube-player"></div></c:when>
                    <c:otherwise>
                        <video class="editor-video" data-video preload="auto" playsinline src="${ctx}${pack.videoUrl}"
                               poster="${ctx}${pack.posterUrl}"></video>
                    </c:otherwise>
                </c:choose>
                <div class="prompter-overlay" data-prompter-overlay hidden aria-live="polite">
                    <span class="prompter-who" data-prompter-who></span>
                    <span class="prompter-line" data-prompter-line></span>
                    <span class="prompter-next faint" data-prompter-next></span>
                </div>
            </div>
            <div class="editor-controls">
                <button type="button" class="btn" data-play><svg class="icon" aria-hidden="true"><use href="${icons}#i-play"/></svg><span>Пуск</span></button>
                <button type="button" class="btn" data-preview aria-pressed="false">Предпросмотр с суфлёром</button>
                <span class="hint">Пробел — пауза, N — новая реплика, S — разделить, M — объединить со следующей, Delete — удалить</span>
            </div>
        </section>

        <%-- ===== Персонажи ===== --%>
        <section class="panel span-4" aria-labelledby="cast-title">
            <header><h2 id="cast-title">Персонажи</h2><span class="meta" data-cast-count></span></header>
            <ul class="cast-list" data-cast></ul>
            <button type="button" class="btn btn-sm" data-add-character><svg class="icon" aria-hidden="true"><use href="${icons}#i-plus"/></svg>Добавить персонажа</button>
            <p class="hint">До 8 персонажей, у каждого свой цвет — им подсвечиваются реплики в суфлёре и на таймлайне.</p>
        </section>

        <%-- ===== Таймлайн со звуковой волной ===== --%>
        <section class="panel span-12" aria-labelledby="timeline-title">
            <header>
                <h2 id="timeline-title">Таймлайн</h2>
                <span class="meta" data-wave-status>Звуковая волна загружается…</span>
            </header>
            <div class="timeline-tools">
                <label class="threshold">Порог громкости
                    <input type="range" min="-40" max="-4" step="1" value="-16" data-threshold aria-describedby="threshold-value">
                    <span class="num" id="threshold-value" data-threshold-value>−16 дБ</span>
                </label>
                <button type="button" class="btn btn-sm" data-detect disabled>Найти реплики по звуку</button>
                <%-- Расшифровка речи на сервере (whisper.cpp): только у пака из своего видео и если сервер настроен --%>
                <c:if test="${speech and not pack.embed}">
                    <label class="visually-hidden" for="speech-lang">Язык речи в сцене</label>
                    <select id="speech-lang" data-speech-lang>
                        <option value="ru">Русский</option>
                        <option value="en">Английский</option>
                        <option value="auto">Определить</option>
                    </select>
                    <label class="visually-hidden" for="speech-quality">Точность распознавания</label>
                    <select id="speech-quality" data-speech-quality>
                        <c:if test="${speechAccurate}"><option value="accurate">Точно (~2 с на 1 с сцены)</option></c:if>
                        <option value="fast">Быстро (~0,7 с на 1 с сцены)</option>
                    </select>
                    <button type="button" class="btn btn-sm" data-transcribe disabled>Расшифровать речь</button>
                </c:if>
                <span class="spacer"></span>
                <button type="button" class="btn btn-sm" data-new-line>Новая реплика</button>
                <button type="button" class="btn btn-sm" data-split>Разделить</button>
                <button type="button" class="btn btn-sm" data-merge>Объединить</button>
                <button type="button" class="btn btn-sm btn-danger" data-remove>Удалить</button>
            </div>
            <div class="wave-track" data-track>
                <canvas data-wave aria-label="Звуковая волна фрагмента"></canvas>
                <div class="wave-blocks" data-blocks></div>
                <span class="wave-head" data-head></span>
            </div>
            <div class="wave-scale num" data-scale aria-hidden="true"></div>
        </section>

        <%-- ===== Таблица реплик ===== --%>
        <section class="panel span-12" aria-labelledby="lines-title">
            <header><h2 id="lines-title">Реплики</h2><span class="meta" data-lines-count></span></header>
            <div class="table-wrap">
                <table class="lines-table">
                    <thead><tr><th scope="col" class="n">№</th><th scope="col">Начало, с</th><th scope="col">Конец, с</th><th scope="col">Персонаж</th><th scope="col">Текст для суфлёра</th><th scope="col"><span class="visually-hidden">Удалить</span></th></tr></thead>
                    <tbody data-lines></tbody>
                </table>
            </div>
            <p class="empty" data-lines-empty hidden>Реплик пока нет. Нажмите «Найти реплики по звуку» или N в нужный момент видео.</p>
        </section>

        <%-- ===== Публикация ===== --%>
        <section class="panel span-12" aria-labelledby="publish-title">
            <header><h2 id="publish-title">Публикация</h2></header>
            <c:if test="${publishFailed}"><div class="notice notice-error" role="alert">Пак не опубликован — исправьте разметку</div></c:if>
            <ul class="checklist" data-problems>
                <c:forEach var="p" items="${problems}"><li class="is-bad"><c:out value="${p}"/></li></c:forEach>
                <c:if test="${empty problems}"><li class="is-ok">Разметка готова к публикации</li></c:if>
            </ul>
            <form method="post" action="${ctx}/packs/publish" data-publish-form>
                <input type="hidden" name="id" value="${pack.id}">
                <label class="check"><input type="checkbox" name="rights" data-rights>У меня есть права на это видео, или оно распространяется под свободной лицензией</label>
                <div class="form-actions">
                    <button type="submit" class="btn btn-primary" data-publish>Опубликовать в каталоге</button>
                </div>
            </form>
        </section>
    </div>
</div>

<%-- Разметка и палитра для скрипта; JsonUtil экранирует < > &, поэтому текст реплик не может закрыть тег script --%>
<script type="application/json" id="markup-data">${markupJson}</script>
<script type="application/json" id="colors-data">${colorsJson}</script>

<%@ include file="/WEB-INF/views/common/footer.jsp" %>
