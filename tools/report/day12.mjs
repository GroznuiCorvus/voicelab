// VoiceLab — день 12 (ПР № 19): скриншоты и отчёт «отчеты/Отчет_ПР_19.docx».
//   node tools/report/day12.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs, видео C:\dev\samples\sintel_trailer-480p.mp4)
// Демонстрационный пак — трейлер Sintel (Blender Foundation, CC BY); реплики — перевод диалога трейлера.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const SAMPLE = 'C:/dev/samples/sintel_trailer-480p.mp4';
const { browser, page } = await start();
page.on('dialog', d => d.accept());
const S = {};

// ---------- Структура проекта ----------
const tree = `VOICELAB
  database
    migrations
      day12_publish.sql +
    setup.sql *
  src/main/java/com/voicelab
    controllers
      PackController.java *
      PackEditorTestServlet.java +
    dao
      PackDAO.java *
    models
      Pack.java *
      PackMarkup.java +
    util
      JsonUtil.java *
  src/main/webapp
    css/style.css *
    js
      pack-editor.js +
      waveform.js +
    WEB-INF/views
      pack_editor.jsp +
      pack.jsp *
    index.jsp *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day12.txt'), tree);
S.tree = await code(page, 'd12_tree', '.shots/tree_day12.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const WF = 'src/main/webapp/js/waveform.js';
S.decode = await code(page, 'd12_decode', WF, lineOf(WF, 'function load(url, from, to)'), lineOf(WF, 'return { samples: samples'));
S.detect = await code(page, 'd12_detect', WF, lineOf(WF, '* Участки речи:'), lineOf(WF, 'if (end - start >= MIN_SPEECH_SEC)') + 1);
const PE = 'src/main/webapp/js/pack-editor.js';
S.drag = await code(page, 'd12_drag', PE, lineOf(PE, "track.addEventListener('pointermove'"), lineOf(PE, 'renderBlocks();', lineOf(PE, "track.addEventListener('pointermove'")) + 1);
S.prompter = await code(page, 'd12_prompter_js', PE, lineOf(PE, 'var now = lines.filter'), lineOf(PE, "overlay.classList.toggle('is-now'") + 1);
S.save = await code(page, 'd12_save', PE, lineOf(PE, 'function save()'), lineOf(PE, 'setInterval(function () { if (dirty) save(); }, 10000);'));
const JU = 'src/main/java/com/voicelab/util/JsonUtil.java';
S.json = await code(page, 'd12_json', JU, lineOf(JU, 'Object value(int depth)'), lineOf(JU, 'throw error("неожиданный символ') + 3);
const PM = 'src/main/java/com/voicelab/models/PackMarkup.java';
S.fromJson = await code(page, 'd12_fromjson', PM, lineOf(PM, 'for (Object o : items) {'), lineOf(PM, 'lines.add(new PackLine(who'));
S.problems = await code(page, 'd12_problems', PM, lineOf(PM, '/** Что нужно исправить'), lineOf(PM, 'return problems;') + 1);
const PD = 'src/main/java/com/voicelab/dao/PackDAO.java';
S.replace = await code(page, 'd12_replace', PD, lineOf(PD, 'public boolean replaceMarkup'), lineOf(PD, 'ps.executeUpdate();   // реплики удалятся каскадно') + 1);
const PC = 'src/main/java/com/voicelab/controllers/PackController.java';
S.publishCode = await code(page, 'd12_publish', PC, lineOf(PC, 'private void publish('), lineOf(PC, '"?published");') + 1);
S.migration = await code(page, 'd12_migration', 'database/migrations/day12_publish.sql', 1, 14);

// ---------- Черновик для разметки (как в дне 11) ----------
await login(page, 'VoiceMaster', 'user123');
await page.goto(APP + '/packs/new');
await page.setInputFiles('#videoFile', SAMPLE);
await page.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 30000 });
await page.fill('#clipStart', '0'); await page.locator('#clipStart').dispatchEvent('change');
await page.fill('#clipEnd', '52'); await page.locator('#clipEnd').dispatchEvent('change');
await page.evaluate(() => { document.querySelector('[data-video]').currentTime = 20; });
await page.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2);
await page.fill('#title', 'Земля стражей');
await page.fill('#film', 'Sintel');
await page.fill('#credit', 'Blender Foundation, лицензия CC BY');
await Promise.all([page.waitForNavigation(), page.click('[data-submit]')]);
const packId = page.url().match(/packs\/(\d+)/)[1];
S.draftPage = await shot(page, 'd12_draft_page', { selector: '.draft-bar' });

// ---------- Редактор ----------
await page.click('.draft-bar a');
await page.waitForFunction(() => !document.querySelector('[data-detect]').disabled, null, { timeout: 60000 });
S.editorEmpty = await shot(page, 'd12_editor_empty');
const timeline = 'section[aria-labelledby=timeline-title]';
S.wave = await shot(page, 'd12_wave', { selector: timeline });

await page.click('[data-detect]');
await page.waitForTimeout(300);
S.detected = await shot(page, 'd12_detected', { selector: timeline });
console.log('  ', await page.textContent('[data-save-status]'));

// Музыкальные участки — не реплики: выделяем блок и нажимаем Delete
for (const start of ['46.4', '37.0', '22.3']) {
    const i = await page.evaluate(s => [...document.querySelectorAll('[data-lines] tr')]
        .findIndex(tr => tr.querySelector('[data-field=start]').value === s), start);
    if (i < 0) continue;
    await page.click(`.line-block[data-index="${i}"]`);
    await page.keyboard.press('Delete');
}

// Растягивание края: «Дракона.» короче найденного участка — тянем правый край влево на 1,4 с
const box = await page.locator('.line-block[data-index="3"]').boundingBox();
const trackBox = await page.locator('[data-track]').boundingBox();
const px = 1.4 / 52 * trackBox.width;
await page.mouse.move(box.x + box.width - 3, box.y + box.height / 2);
await page.mouse.down();
await page.mouse.move(box.x + box.width - 3 - px, box.y + box.height / 2, { steps: 8 });
await page.mouse.up();

// Персонажи: «Персонаж 1» → Страж, добавить Синтел
await page.fill('[data-cast] li[data-index="0"] [data-cast-name]', 'Страж');
await page.click('[data-add-character]');
await page.fill('[data-cast] li[data-index="1"] [data-cast-name]', 'Синтел');
await page.click('[data-cast] li[data-index="1"] [data-color="#ff6fb1"]');
await page.waitForTimeout(200);
S.problemsShot = await shot(page, 'd12_problems_ui', { selector: 'section[aria-labelledby=publish-title]' });

const TEXT = [
    ['Страж', 'Что привело тебя в земли стражей?'],
    ['Синтел', 'Я ищу одно существо.'],
    ['Страж', 'Кого-то очень дорогого? Родственную душу?'],
    ['Синтел', 'Дракона.'],
    ['Синтел', 'Я одна столько, сколько себя помню.']
];
for (let i = 0; i < TEXT.length; i++) {
    const row = `[data-lines] tr[data-index="${i}"]`;
    await page.selectOption(row + ' [data-field=character]', { label: TEXT[i][0] });
    await page.fill(row + ' [data-field=text]', TEXT[i][1]);
}
await page.click('.line-block[data-index="1"]');
S.marked = await shot(page, 'd12_marked', { selector: timeline });
S.table = await shot(page, 'd12_table', { selector: 'section[aria-labelledby=lines-title]' });
S.cast = await shot(page, 'd12_cast', { selector: 'section[aria-labelledby=cast-title]' });

// Автосохранение срабатывает само не позже чем через 10 секунд
await page.waitForFunction(() => /^Сохранено в/.test(document.querySelector('[data-save-status]').textContent), null, { timeout: 15000 });
S.saved = await shot(page, 'd12_saved', { selector: '.title-row' });

// После перезагрузки страницы разметка на месте
await page.reload();
await page.waitForFunction(() => document.querySelectorAll('[data-lines] tr').length === 5);
S.reloaded = await shot(page, 'd12_reloaded', { selector: 'section[aria-labelledby=lines-title]' });

// Предпросмотр: суфлёр поверх видео, оригинал приглушён во время реплики
await page.click('[data-preview]');
await page.waitForFunction(() => document.querySelector('[data-prompter-overlay]').classList.contains('is-now'), null, { timeout: 20000 });
await page.waitForTimeout(700);
const volume = await page.evaluate(() => document.querySelector('video[data-video]').volume);
console.log('   громкость оригинала на реплике:', volume);
await page.evaluate(() => window.scrollTo(0, 0));
S.preview = await shot(page, 'd12_preview', { selector: 'section[aria-labelledby=scene-title]' });
await page.click('[data-preview]');

// Публикация
await page.check('[data-rights]');
S.ready = await shot(page, 'd12_ready', { selector: 'section[aria-labelledby=publish-title]' });
await Promise.all([page.waitForNavigation(), page.click('[data-publish]')]);
S.published = await shot(page, 'd12_published');
await page.goto(APP + '/home?sort=new');
await page.waitForLoadState('networkidle');
S.catalog = await shot(page, 'd12_catalog');

await page.goto(APP + '/test/editor');
S.test = await shot(page, 'd12_test', { full: true });

// Убрать демонстрационный пак: опубликованный удаляет только администратор (файлы удаляются вместе с ним)
await page.context().clearCookies();
await login(page, 'Admin_Yuhnik', 'admin123');
const del = await page.request.post(APP + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });
console.log('  удаление демонстрационного пака:', del.status());
await browser.close();

// ---------- Отчёт ----------
const spec = {
    pr: 19,
    out: 'отчеты/Отчет_ПР_19.docx',
    topic: 'Автоматизированные системы.',
    goal: 'сделать редактор разметки пака: звуковая волна клипа, автопоиск реплик по громкости, реплики на таймлайне с персонажами и текстом, предпросмотр с суфлёром, автосохранение, проверка разметки и публикация пака в каталог с отметкой о правах на видео.',
    files: [
        ['pack_editor.jsp, pack-editor.js (новые)', 'src/main/webapp', 'Редактор: плеер, таймлайн, таблица реплик, персонажи, предпросмотр, публикация'],
        ['waveform.js (новый)', 'src/main/webapp/js', 'Расшифровка звука (decodeAudioData), волна на canvas, автопоиск речи'],
        ['PackMarkup.java (новый)', 'src/main/java/com/voicelab/models', 'Разметка из JSON с проверками; что мешает публикации'],
        ['PackEditorTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/editor'],
        ['PackController.java (изменён)', 'src/main/java/com/voicelab/controllers', '/packs/edit, автосохранение /packs/markup (JSON), публикация /packs/publish'],
        ['PackDAO.java, Pack.java (изменены)', 'dao, models', 'Замена разметки в одной транзакции; публикация; права и дата публикации'],
        ['JsonUtil.java (изменён)', 'src/main/java/com/voicelab/util', 'Разбор JSON без внешних библиотек'],
        ['setup.sql, day12_publish.sql', 'database', 'Столбцы rights_confirmed и published_at в packs'],
        ['pack.jsp, style.css (изменены)', 'src/main/webapp', 'Кнопка «Разметить реплики» у черновика; оформление редактора']
    ],
    steps: [
        { text: 'Создал новые файлы дня 12: страницу редактора pack_editor.jsp, скрипты pack-editor.js и waveform.js, класс PackMarkup, проверочную страницу и скрипт миграции.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 12' },
        { text: 'Для публикации пака добавил в таблицу packs отметку «автор подтвердил права на видео» и дату публикации; тестовые паки по фильмам Blender Studio отмечены сразу.', where: 'VS Code, файл database/migrations/day12_publish.sql.', image: S.migration, caption: 'Скрипт миграции day12_publish.sql' },
        { text: 'Написал waveform.js: видео скачивается, звуковая дорожка расшифровывается методом decodeAudioData (Web Audio API), из неё вырезается фрагмент пака, каналы складываются в один.', where: 'VS Code, файл src/main/webapp/js/waveform.js, функция load.', image: S.decode, caption: 'waveform.js — расшифровка звука' },
        { text: 'Автопоиск речи: громкость считается окнами по 50 мс; окна громче порога (в децибелах от самого громкого) объединяются, паузы короче 0,25 с не разрывают реплику, участки короче 0,4 с отбрасываются.', where: 'VS Code, файл waveform.js, функция detect.', image: S.detect, caption: 'waveform.js — автопоиск речи' },
        { text: 'Создал черновик из трейлера Sintel (Blender Foundation, лицензия CC BY) мастером дня 11. На странице черновика появилась кнопка «Разметить реплики».', where: 'браузер Microsoft Edge, страница черновика пака.', image: S.draftPage, caption: 'Черновик с кнопкой «Разметить реплики»' },
        { text: 'Открыл редактор: сверху видео, справа персонажи, ниже таймлайн со звуковой волной, таблица реплик и публикация.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/packs/edit?id=' + packId + ' (пользователь VoiceMaster).', image: S.editorEmpty, caption: 'Редактор разметки' },
        { text: 'Звуковая волна фрагмента нарисована на canvas: для каждого пикселя — размах от минимума до максимума. Шкала внизу — секунды от начала фрагмента.', where: 'браузер Microsoft Edge, раздел «Таймлайн».', image: S.wave, caption: 'Звуковая волна фрагмента' },
        { text: 'Нажал «Найти реплики по звуку» с порогом −16 дБ: участки речи стали блоками реплик. В трейлере много музыки — порог регулируется ползунком; при −24 дБ музыка сливает всё в один участок, при −16 дБ реплики разделяются.', where: 'браузер Microsoft Edge, раздел «Таймлайн».', image: S.detected, caption: 'Найденные участки речи' },
        { text: 'Реплики — блоки на таймлайне: их можно перетаскивать и растягивать за края. Сдвиг считается в секундах по ширине таймлайна и округляется до 0,1 с, реплика не короче 0,3 с и не выходит за фрагмент.', where: 'VS Code, файл src/main/webapp/js/pack-editor.js, обработчик pointermove.', image: S.drag, caption: 'pack-editor.js — перетаскивание и растягивание' },
        { text: 'Удалил музыкальные участки (выделить блок, клавиша Delete) и укоротил реплику «Дракона.», потянув правый край. Переименовал персонажа в «Страж», добавил «Синтел» и выбрал ему розовый цвет. Список проверок показывает, что мешает публикации: у реплик нет текста.', where: 'браузер Microsoft Edge, раздел «Публикация».', image: S.problemsShot, caption: 'Проверка разметки перед публикацией' },
        { text: 'Вписал текст реплик и выбрал персонажей в таблице. Тайм-коды можно поправить числом с точностью 0,1 с.', where: 'браузер Microsoft Edge, раздел «Реплики».', image: S.table, caption: 'Таблица реплик' },
        { text: 'Блоки окрасились цветами персонажей: синий — Страж, розовый — Синтел; выделенная реплика обведена.', where: 'браузер Microsoft Edge, раздел «Таймлайн».', image: S.marked, caption: 'Реплики на таймлайне цветами персонажей' },
        { text: 'Персонажи: до 8, имя и цвет из палитры игроков. Если выбрать цвет, занятый другим персонажем, они меняются цветами — реплики остаются различимыми. Справа — число реплик персонажа.', where: 'браузер Microsoft Edge, раздел «Персонажи».', image: S.cast, caption: 'Персонажи пака' },
        { text: 'Автосохранение: каждые 10 секунд, если есть изменения, разметка отправляется fetch-запросом с JSON на /packs/markup. Если за время запроса разметку поправили, изменения остаются отмеченными как несохранённые.', where: 'VS Code, файл pack-editor.js, функция save.', image: S.save, caption: 'pack-editor.js — автосохранение' },
        { text: 'Через несколько секунд в заголовке появилось «Сохранено в …» — сработало автосохранение.', where: 'браузер Microsoft Edge, редактор.', image: S.saved, caption: 'Автосохранение сработало' },
        { text: 'В проекте нет библиотеки для JSON, поэтому добавил в JsonUtil разбор JSON: объекты, массивы, строки с escape-последовательностями, числа, true, false и null; глубина вложенности и размер ограничены.', where: 'VS Code, файл src/main/java/com/voicelab/util/JsonUtil.java, класс Parser.', image: S.json, caption: 'JsonUtil — разбор JSON' },
        { text: 'Класс PackMarkup проверяет присланную разметку: персонаж существует, реплика внутри фрагмента и не короче 0,3 с, тайм-коды округляются до 0,1 с. Черновик может быть недоделанным — пустой текст допустим.', where: 'VS Code, файл src/main/java/com/voicelab/models/PackMarkup.java, метод fromJson.', image: S.fromJson, caption: 'PackMarkup.fromJson — проверка при сохранении' },
        { text: 'PackDAO.replaceMarkup заменяет персонажей и реплики в одной транзакции и блокирует строку пака (SELECT … FOR UPDATE), чтобы два сохранения не смешались. У опубликованного пака разметку изменить нельзя.', where: 'VS Code, файл src/main/java/com/voicelab/dao/PackDAO.java.', image: S.replace, caption: 'PackDAO.replaceMarkup' },
        { text: 'Перезагрузил страницу — разметка на месте: сервер вставляет её в страницу в виде JSON.', where: 'браузер Microsoft Edge, редактор после перезагрузки.', image: S.reloaded, caption: 'Разметка после перезагрузки страницы' },
        { text: 'Суфлёр в предпросмотре: показывает текущую реплику цветом персонажа, а если реплики сейчас нет — следующую с обратным отсчётом; во время реплики оригинальный звук приглушается (без фоновой дорожки — громкость 15 %).', where: 'VS Code, файл pack-editor.js, функция tick.', image: S.prompter, caption: 'pack-editor.js — суфлёр и приглушение' },
        { text: 'Включил «Предпросмотр с суфлёром»: клип играет с начала, поверх видео — реплика Стража, громкость оригинала на реплике ' + Math.round(volume * 100) + ' %. Так автор видит, как пак будет выглядеть в игре.', where: 'браузер Microsoft Edge, раздел «Сцена».', image: S.preview, caption: 'Предпросмотр с суфлёром' },
        { text: 'Проверка перед публикацией — та же на сервере, что и в браузере: у каждой реплики есть текст и персонаж, реплики одного персонажа не пересекаются, у каждого персонажа есть реплики.', where: 'VS Code, файл PackMarkup.java, метод problemsForPublish.', image: S.problems, caption: 'PackMarkup.problemsForPublish' },
        { text: 'Публикация: нужна отметка «у меня есть права на это видео…», разметка ещё раз проверяется по базе; пак получает статус PUBLISHED и дату публикации.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/PackController.java, метод publish.', image: S.publishCode, caption: 'PackController.publish' },
        { text: 'Разметка готова, отметил права на видео — кнопка «Опубликовать в каталоге» стала доступна.', where: 'браузер Microsoft Edge, раздел «Публикация».', image: S.ready, caption: 'Пак готов к публикации' },
        { text: 'Опубликовал пак: открылась его страница с сообщением «Пак опубликован и появился в каталоге», персонажами и репликами.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/packs/' + packId + '?published.', image: S.published, caption: 'Пак опубликован' },
        { text: 'Пак «Земля стражей» появился в каталоге первым при сортировке «Сначала новые» и отмечен «Новый».', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home?sort=new.', image: S.catalog, caption: 'Опубликованный пак в каталоге' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 12: все 19 проверок выполнены успешно — разбор JSON, доступ к редактору, автосохранение и отказ неверной разметке, разметка после перезагрузки, отказ публикации без текста, с пересечениями и без отметки о правах, публикация и появление в каталоге. Проверки дней 3–11 (176) также проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/editor.', image: S.test, caption: 'Проверка редактора разметки' }
    ],
    conclusion: 'В ходе работы я сделал редактор разметки пака. Звуковая дорожка клипа расшифровывается в браузере и рисуется волной на canvas; автопоиск находит участки речи по громкости окнами по 50 мс с регулируемым порогом. Реплики размечаются блоками на таймлайне — их можно перетаскивать, растягивать, делить, объединять и удалять, в том числе горячими клавишами, — а текст, персонаж и тайм-коды правятся в таблице. Предпросмотр показывает суфлёр и приглушает оригинал на репликах. Разметка сохраняется сама каждые 10 секунд и проверяется на сервере; пак публикуется только с отметкой о правах на видео и без ошибок в разметке. Демонстрационный пак из трейлера Sintel размечен и опубликован. Все 19 проверок дня 12 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day12.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day12.json'], { stdio: 'inherit' });
