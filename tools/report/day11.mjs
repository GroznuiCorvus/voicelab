// VoiceLab — день 11 (ПР № 18): скриншоты и отчёт «отчеты/Отчет_ПР_18.docx».
//   node tools/report/day11.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs)
// Видео для примера — трейлер Sintel (Blender Foundation, CC BY): C:\dev\samples\sintel_trailer-480p.mp4,
// скачивается с https://download.blender.org/durian/trailer/sintel_trailer-480p.mp4
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const SAMPLE = 'C:/dev/samples/sintel_trailer-480p.mp4';
const UPLOADS = 'C:/dev/tomcat9/voicelab-uploads';
const { browser, page } = await start();
page.on('dialog', d => d.accept());
const S = {};

// ---------- Структура проекта ----------
const tree = `VOICELAB
  src/main/java/com/voicelab
    controllers
      MediaServlet.java +
      PackController.java +
      PackCreatorTestServlet.java +
      UploadServlet.java +
      PackApiServlet.java *
    filters
      AuthFilter.java *
    util
      FileSignature.java +
      UploadStorage.java +
  src/main/webapp
    css/style.css *
    js
      pack-new.js +
      dashboard.js *
    WEB-INF/views
      pack_new.jsp +
      pack.jsp *  dashboard.jsp *
      common/header.jsp *
    index.jsp *
  sync-claude.ps1 *  restore-claude.ps1 *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day11.txt'), tree);
S.tree = await code(page, 'd11_tree', '.shots/tree_day11.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const US = 'src/main/java/com/voicelab/util/UploadStorage.java';
S.storage = await code(page, 'd11_storage', US, lineOf(US, '* Хранилище загруженных файлов'), lineOf(US, 'AUDIO("audio"') + 1);
S.storageRoot = await code(page, 'd11_storage_root', US, lineOf(US, 'private static Path configuredRoot()'), lineOf(US, 'return Paths.get(base, "voicelab-uploads")') + 1);
const FS = 'src/main/java/com/voicelab/util/FileSignature.java';
S.signature = await code(page, 'd11_signature', FS, lineOf(FS, '/** Расширение по содержимому'), lineOf(FS, 'return Optional.empty();', lineOf(FS, 'return Optional.of("mp3")')) + 1);
const UP = 'src/main/java/com/voicelab/controllers/UploadServlet.java';
S.uploadSize = await code(page, 'd11_upload_size', UP, lineOf(UP, '@WebServlet("/upload")'), lineOf(UP, 'if (part.getSize() > kind.maxBytes)') + 3);
S.uploadType = await code(page, 'd11_upload_type', UP, lineOf(UP, '// ===== Тип:'), lineOf(UP, 'uploads(req.getSession()).add(url);'));
const MS = 'src/main/java/com/voicelab/controllers/MediaServlet.java';
S.range = await code(page, 'd11_range', MS, lineOf(MS, '// ===== Диапазон'), lineOf(MS, 'resp.setContentLengthLong(length);'));
const PC = 'src/main/java/com/voicelab/controllers/PackController.java';
S.clip = await code(page, 'd11_clip', PC, lineOf(PC, '// ===== Видео: ролик YouTube'), lineOf(PC, 'errors.put("clip", "Фрагмент — не короче') + 1);
S.del = await code(page, 'd11_delete', PC, lineOf(PC, 'private void delete('), lineOf(PC, 'home?tab=mine&deleted') + 1);
const PJ = 'src/main/webapp/js/pack-new.js';
S.xhr = await code(page, 'd11_xhr', PJ, lineOf(PJ, '/** Отправляет файл в /upload'), lineOf(PJ, "xhr.onerror"));
S.setClip = await code(page, 'd11_setclip', PJ, lineOf(PJ, '/** Ставит начало и конец'), lineOf(PJ, 'update();', lineOf(PJ, '/** Ставит начало и конец')) + 1);
S.poster = await code(page, 'd11_poster_js', PJ, lineOf(PJ, 'function takePoster'), lineOf(PJ, "}, 'image/jpeg', 0.86);") + 1);
const PK = 'src/main/webapp/WEB-INF/views/pack.jsp';
S.videoTag = await code(page, 'd11_video_tag', PK, lineOf(PK, '<c:choose>'), lineOf(PK, '</c:choose>'));
const SY = 'sync-claude.ps1';
S.sync = await code(page, 'd11_sync', SY, lineOf(SY, '$buffer = New-Object System.IO.MemoryStream'), lineOf(SY, 'Write-Host "чат:'));

// ---------- Мастер в браузере ----------
await login(page, 'VoiceMaster', 'user123');
await page.goto(APP + '/packs/new');
S.empty = await shot(page, 'd11_wizard');

// .exe, переименованный в .mp4, и файл больше 100 МБ — отклоняются
await page.setInputFiles('#videoFile', { name: 'clip.mp4', mimeType: 'video/mp4', buffer: Buffer.concat([Buffer.from('MZ\x90\x00\x03'), Buffer.alloc(200000, 7)]) });
await page.waitForFunction(() => document.querySelector('[data-status="video"]').classList.contains('is-error'), null, { timeout: 15000 });
S.exe = await shot(page, 'd11_exe', { selector: '#step-source .panel' });
const bigFile = path.join(ROOT, '.shots', 'film.mp4');   // 101 МБ: буфер больше 50 МБ Playwright не принимает
fs.writeFileSync(bigFile, Buffer.alloc(101 * 1024 * 1024));
await page.setInputFiles('#videoFile', bigFile);
await page.waitForTimeout(400);
S.big = await shot(page, 'd11_big', { selector: '#step-source .panel' });
fs.rmSync(bigFile);

await page.setInputFiles('#videoFile', SAMPLE);
await page.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 30000 });
S.uploaded = await shot(page, 'd11_uploaded', { selector: '#step-source .panel' });

await page.fill('#clipStart', '12'); await page.locator('#clipStart').dispatchEvent('change');
await page.fill('#clipEnd', '38.5'); await page.locator('#clipEnd').dispatchEvent('change');
await page.evaluate(() => { document.querySelector('[data-video]').currentTime = 20; });
await page.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2);
await page.waitForTimeout(600);
S.trim = await shot(page, 'd11_trim', { selector: '#step-clip' });

await page.click('[data-poster-take]');
await page.waitForFunction(() => document.querySelector('[data-poster-url]').value !== '', null, { timeout: 20000 });
await page.waitForTimeout(300);
S.posterShot = await shot(page, 'd11_poster', { selector: '#step-extras' });

await page.fill('#title', 'Встреча с драконом');
await page.fill('#film', 'Sintel');
await page.fill('#credit', 'Blender Foundation, лицензия CC BY');
await page.locator('#film').dispatchEvent('input');
await page.locator('#step-details').scrollIntoViewIfNeeded();
S.details = await shot(page, 'd11_details', { selector: '#step-details' });


await Promise.all([page.waitForNavigation(), page.click('[data-submit]')]);
await page.waitForTimeout(800);
// перемотка: плеер просит кусок файла с 30-й секунды (Range), без него перемотать нельзя
const seek = await page.evaluate(async () => {
    const v = document.querySelector('video.pack-video');
    v.muted = true;
    await new Promise(r => (v.readyState >= 1 ? r() : v.addEventListener('loadedmetadata', r, { once: true })));
    v.currentTime = 30;
    await new Promise(r => v.addEventListener('seeked', r, { once: true }));
    return v.currentTime;
});
console.log('  перемотка на', seek, 'с');
await page.waitForTimeout(500);
S.draft = await shot(page, 'd11_draft');
const draftUrl = page.url();

await page.goto(APP + '/home?tab=mine');
await page.waitForLoadState('networkidle');
S.mine = await shot(page, 'd11_mine');

// Папка загрузок вне war-архива
const listing = execFileSync('cmd', ['/c', 'dir', '/s', '/b', UPLOADS.replace(/\//g, '\\')]).toString().trim()
    .split(/\r?\n/).map(l => l.replace(/^.*voicelab-uploads/, 'voicelab-uploads'));
const sizes = listing.map(l => {
    const p = path.join('C:/dev/tomcat9', l);
    return fs.statSync(p).isFile() ? l.padEnd(70) + (fs.statSync(p).size / 1024 / 1024).toFixed(1) + ' МБ' : l;
});
const consoleText = ['PS C:\\dev\\tomcat9> dir /s /b voicelab-uploads', ...sizes].join('\n');
fs.writeFileSync(path.join(ROOT, '.shots', 'uploads_day11.txt'), consoleText);
S.folder = await code(page, 'd11_folder', '.shots/uploads_day11.txt', 1, consoleText.split('\n').length);

await page.goto(APP + '/test/packcreator');
S.test = await shot(page, 'd11_test', { full: true });

// Удаление черновика вместе с файлами
await page.goto(draftUrl.replace('?created', ''));
await Promise.all([page.waitForNavigation(), page.click('.draft-bar button')]);
S.deleted = await shot(page, 'd11_deleted', { full: false });
const left = fs.readdirSync(UPLOADS, { recursive: true }).filter(f => fs.statSync(path.join(UPLOADS, f)).isFile()).length;
console.log('  файлов в папке загрузок после удаления:', left);
await browser.close();

// ---------- Отчёт ----------
const spec = {
    pr: 18,
    out: 'отчеты/Отчет_ПР_18.docx',
    topic: 'Автоматизированные системы.',
    goal: 'дать игроку возможность сделать свой пак: загрузить видео или вставить ссылку YouTube, вырезать сцену до 2 минут, выбрать кадр-превью и фоновую дорожку и сохранить черновик пака; загруженные файлы проверять по содержимому и отдавать с поддержкой перемотки.',
    files: [
        ['UploadServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Загрузка видео, превью и фоновой дорожки: проверка размера, расширения, MIME-типа и сигнатуры'],
        ['MediaServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Отдача загруженных файлов с Range-запросами (перемотка)'],
        ['PackController.java (новый)', 'src/main/java/com/voicelab/controllers', 'Мастер /packs/new: создание черновика пака; удаление черновика с файлами'],
        ['PackCreatorTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/packcreator'],
        ['UploadStorage.java, FileSignature.java (новые)', 'src/main/java/com/voicelab/util', 'Папка загрузок вне war-архива; тип файла по первым байтам'],
        ['pack_new.jsp, pack-new.js (новые)', 'src/main/webapp', 'Мастер из 4 шагов: видео, фрагмент, превью и звук, описание'],
        ['pack.jsp, dashboard.jsp, header.jsp, dashboard.js (изменены)', 'src/main/webapp', 'Плеер своего видео, черновик и его удаление, пункт меню «Новый пак»'],
        ['AuthFilter.java, PackApiServlet.java (изменены)', 'filters, controllers', '/upload и /media только после входа; превью своих паков в каталоге'],
        ['sync-claude.ps1, restore-claude.ps1 (изменены)', 'корень проекта', 'Журнал чата сжимается и хранится частями по 40 МБ (лимит GitHub)']
    ],
    steps: [
        { text: 'Создал новые файлы дня 11: сервлеты загрузки и отдачи файлов, контроллер создателя паков, классы UploadStorage и FileSignature, страницу мастера и его скрипт.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 11' },
        { text: 'Создал класс UploadStorage. Видео, превью и фоновые дорожки хранятся вне war-архива, иначе они пропадали бы при каждом развёртывании. У каждого вида файла свои расширения и предельный размер: видео до 100 МБ, превью до 5 МБ, дорожка до 20 МБ.', where: 'VS Code, файл src/main/java/com/voicelab/util/UploadStorage.java.', image: S.storage, caption: 'UploadStorage.java — виды файлов и пределы' },
        { text: 'Путь к папке загрузок задаётся в настройках Tomcat — файле conf/voicelab.properties (строка uploads.dir=…), так же как настройки почты из дня 5. Если файла нет, используется папка voicelab-uploads рядом с Tomcat. Имя файла — случайный UUID: имя с компьютера игрока не используется.', where: 'VS Code, файл UploadStorage.java, метод configuredRoot.', image: S.storageRoot, caption: 'Папка загрузок из настроек Tomcat' },
        { text: 'Создал класс FileSignature: тип файла определяется по первым байтам, а не по имени. MP4 содержит «ftyp», WebM — заголовок EBML и слово «webm», PNG, JPEG, WAV и MP3 — свои сигнатуры. Программа .exe начинается с «MZ» и видео не считается.', where: 'VS Code, файл src/main/java/com/voicelab/util/FileSignature.java, метод detect.', image: S.signature, caption: 'FileSignature.java — тип файла по сигнатуре' },
        { text: 'Создал UploadServlet с аннотацией @MultipartConfig (до 100 МБ). Слишком большой файл сервер отклоняет ещё до чтения — по заголовку Content-Length, ответ 413. Гостю загрузка недоступна.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/UploadServlet.java.', image: S.uploadSize, caption: 'UploadServlet.java — проверка размера' },
        { text: 'Расширение, MIME-тип от браузера и сигнатура файла должны совпасть, иначе ответ 415 «Содержимое файла не похоже на MP4». Адрес загруженного файла запоминается в сессии: к паку можно прикрепить только свои загрузки.', where: 'VS Code, файл UploadServlet.java, проверка типа.', image: S.uploadType, caption: 'UploadServlet.java — проверка типа и сохранение' },
        { text: 'Создал MediaServlet для адресов /media/*. Он понимает Range-запросы «bytes=начало-конец», «bytes=начало-» и «bytes=-последние» и отвечает 206 Partial Content: без этого браузер не может перематывать видео. Отдаются только файлы с именем-UUID из папки загрузок.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/MediaServlet.java.', image: S.range, caption: 'MediaServlet.java — Range-запросы' },
        { text: 'Открыл мастер «Новый пак» (пункт меню слева): четыре шага — видео, фрагмент, превью и звук, описание. Источник — свой файл или ссылка YouTube.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/packs/new (пользователь VoiceMaster).', image: S.empty, caption: 'Мастер создания пака' },
        { text: 'Выбрал программу .exe, переименованную в clip.mp4: браузер отправил её, а сервер отклонил по содержимому файла.', where: 'браузер Microsoft Edge, мастер, шаг «Видео».', image: S.exe, caption: 'Переименованный .exe отклонён сервером' },
        { text: 'Выбрал файл на 101 МБ: скрипт сразу сообщил о превышении предела и не стал отправлять его на сервер. Если отправить такой файл в обход скрипта, сервер ответит 413 (проверка на шаге 25).', where: 'браузер Microsoft Edge, мастер, шаг «Видео».', image: S.big, caption: 'Файл больше 100 МБ отклонён' },
        { text: 'Написал в pack-new.js загрузку через XMLHttpRequest: только он сообщает о ходе отправки, поэтому видна полоса прогресса. Ошибку сервера скрипт показывает под полем.', where: 'VS Code, файл src/main/webapp/js/pack-new.js, функция upload.', image: S.xhr, caption: 'pack-new.js — загрузка с прогрессом' },
        { text: 'Загрузил трейлер Sintel (Blender Foundation, лицензия CC BY, 4,2 МБ) — файл принят.', where: 'браузер Microsoft Edge, мастер, шаг «Видео».', image: S.uploaded, caption: 'Видео загружено' },
        { text: 'Функция setClip держит фрагмент в пределах: от 5 секунд до 2 минут и не дальше конца видео. Если игрок двигает начало и фрагмент становится слишком длинным, сдвигается конец, и наоборот.', where: 'VS Code, файл pack-new.js, функция setClip.', image: S.setClip, caption: 'pack-new.js — пределы фрагмента' },
        { text: 'Задал фрагмент с 12-й по 38,5-ю секунду: под плеером зелёным отмечен выбранный отрезок, белая черта — текущий кадр. Плеер воспроизводит только фрагмент: дойдя до конца, снова начинает с начала.', where: 'браузер Microsoft Edge, мастер, шаг «Фрагмент».', image: S.trim, caption: 'Обрезка фрагмента' },
        { text: 'Превью-кадр: текущий кадр видео рисуется на canvas и загружается как JPEG. Если игрок кадр не выбрал, скрипт берёт текущий автоматически перед отправкой формы.', where: 'VS Code, файл pack-new.js, функция takePoster.', image: S.poster, caption: 'pack-new.js — кадр-превью через canvas' },
        { text: 'Нажал «Взять текущий кадр» — кадр с 20-й секунды стал превью. Фоновая дорожка необязательна: без неё во время реплик игроков оригинальный звук будет приглушаться.', where: 'браузер Microsoft Edge, мастер, шаг «Превью и звук».', image: S.posterShot, caption: 'Кадр-превью и фоновая дорожка' },
        { text: 'Заполнил название, фильм и правообладателя. Все четыре шага мастера отмечены выполненными.', where: 'браузер Microsoft Edge, мастер, шаг «Описание».', image: S.details, caption: 'Описание пака' },
        { text: 'PackController проверяет данные ещё раз на сервере: ссылка YouTube или своё загруженное видео, кадр-превью, фрагмент от 5 секунд до 2 минут. Пак сохраняется со статусом DRAFT.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/PackController.java, метод create.', image: S.clip, caption: 'PackController.java — проверка видео и фрагмента' },
        { text: 'Нажал «Создать черновик» — открылась страница черновика. Плеер показывает только сцену пака (#t=12,38.5 в адресе видео). Перемотал на 30-ю секунду — видео перемоталось: браузер запросил файл с середины, MediaServlet ответил 206.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/packs/{id}?created.', image: S.draft, caption: 'Черновик пака со своим видео' },
        { text: 'На странице пака своё видео выводится тегом video с адресом /media/..., ролик YouTube — плеером YouTube, как в дне 9.', where: 'VS Code, файл src/main/webapp/WEB-INF/views/pack.jsp.', image: S.videoTag, caption: 'pack.jsp — плеер своего видео' },
        { text: 'Черновик виден только автору: во вкладке «Мои паки» он отмечен «Черновик», в общем каталоге его нет.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home?tab=mine.', image: S.mine, caption: 'Черновик во вкладке «Мои паки»' },
        { text: 'Файлы лежат в папке voicelab-uploads рядом с Tomcat, вне развёрнутого приложения: видео, превью и дорожки — в своих папках, с именами-UUID.', where: 'командная строка, папка C:\\dev\\tomcat9\\voicelab-uploads.', image: S.folder, caption: 'Папка загрузок вне war-архива' },
        { text: 'Удаление черновика: удалять может автор или администратор; сначала удаляется запись в базе (персонажи и реплики — каскадно), потом все файлы пака.', where: 'VS Code, файл PackController.java, метод delete.', image: S.del, caption: 'PackController.java — удаление черновика с файлами' },
        { text: 'Нажал «Удалить черновик» и подтвердил — пак удалён, файлы удалены из папки загрузок (осталось файлов: ' + left + ').', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home?tab=mine&deleted.', image: S.deleted, caption: 'Черновик удалён' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 11: все 31 проверка выполнена успешно — сигнатуры, отказ гостю, .exe под видом .mp4, файл больше 100 МБ (ответ 413 по заголовку), Range-запросы и перемотка, защита от «../», черновик с обрезанным клипом и превью, чужие файлы и удаление с файлами. Проверки дней 3–10 (145) также проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/packcreator.', image: S.test, caption: 'Проверка создателя паков' },
        { text: 'Журнал чата с Claude Code для переноса на другой компьютер вырос до 60 МБ, а GitHub не принимает файлы больше 100 МБ. Скрипт sync-claude.ps1 теперь сжимает журнал (GZipStream) и режет на части по 40 МБ, restore-claude.ps1 склеивает и распаковывает их.', where: 'VS Code, файл sync-claude.ps1.', image: S.sync, caption: 'sync-claude.ps1 — сжатие и части по 40 МБ' }
    ],
    conclusion: 'В ходе работы я сделал первую часть создателя паков. Мастер из четырёх шагов позволяет загрузить своё видео MP4 или WebM либо вставить ссылку YouTube, вырезать сцену от 5 секунд до 2 минут, выбрать кадр-превью и фоновую дорожку и сохранить черновик пака. Загрузка проверяет размер, расширение, MIME-тип и первые байты файла, поэтому переименованная программа и файл больше 100 МБ отклоняются. Файлы хранятся вне war-архива под случайными именами и отдаются с поддержкой Range-запросов, поэтому видео перематывается. Черновик видит и удаляет только автор, вместе с файлами. Все 31 проверка дня 11 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day11.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day11.json'], { stdio: 'inherit' });
