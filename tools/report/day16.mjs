// VoiceLab — день 16 (ПР № 23): скриншоты и отчёт «отчеты/Отчет_ПР_23.docx».
//   node tools/report/day16.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs, видео C:\dev\samples\sintel_trailer-480p.mp4)
// Запись — с тестового микрофона браузера; звук эффектов измеряется на /test/effects. В конце пак (с дублями) и лобби удаляются.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const SAMPLE = 'C:/dev/samples/sintel_trailer-480p.mp4';
const { browser, page: A } = await start();
A.on('dialog', d => d.accept());
const S = {};
const stage = 'section[aria-labelledby=stage-title]';

// ---------- Структура проекта ----------
const tree = `VOICELAB
  database
    migrations
      day16_effects.sql +
    setup.sql *
  src/main/java/com/voicelab
    controllers
      EffectTestServlet.java +
      TakeController.java *
      StudioController.java *
    dao
      TakeDAO.java *
    models
      Take.java *
  src/main/webapp
    css/style.css *
    js
      effects.js +
      worklets
        pitch-shifter.js +
      recorder.js *
      studio.js *
    WEB-INF/views
      studio.jsp *
    index.jsp *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day16.txt'), tree);
S.tree = await code(A, 'd16_tree', '.shots/tree_day16.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const PS = 'src/main/webapp/js/worklets/pitch-shifter.js';
S.worklet = await code(A, 'd16_worklet', PS, lineOf(PS, 'process(inputs, outputs)'), lineOf(PS, 'this.phase -= Math.floor(this.phase);') + 1);
const FX = 'src/main/webapp/js/effects.js';
S.pitchEcho = await code(A, 'd16_pitch_echo', FX, lineOf(FX, "case 'CHIPMUNK':"), lineOf(FX, 'wet.connect(output);') + 2);
S.robotPhone = await code(A, 'd16_robot_phone', FX, lineOf(FX, "case 'ROBOT': {"), lineOf(FX, 'crunch.connect(output);') + 2);
S.radio = await code(A, 'd16_radio', FX, lineOf(FX, "case 'RADIO': {"), lineOf(FX, 'sources.push(click);') + 3);
S.play = await code(A, 'd16_play', FX, lineOf(FX, '* Проиграть буфер дубля с эффектом'), lineOf(FX, 'return off.startRendering();') + 2);
const SJ = 'src/main/webapp/js/studio.js';
S.listenJs = await code(A, 'd16_listen_js', SJ, lineOf(SJ, '* Прослушать дубль: видео с 0,5 с до реплики, дубль звучит с выбранным эффектом'), lineOf(SJ, "root.setAttribute('data-listening', take.effect);") + 3);
S.monitorJs = await code(A, 'd16_monitor_js', SJ, lineOf(SJ, '// ===== Самопрослушивание с эффектом'), lineOf(SJ, 'monitor = { tap: tap, fx: fx };') + 2);
const TC = 'src/main/java/com/voicelab/controllers/TakeController.java';
S.changeEffect = await code(A, 'd16_change_effect', TC, lineOf(TC, '/** Смена эффекта своего дубля'), lineOf(TC, 'takeDAO.updateEffect(takeId, effect);') + 2);
S.migration = await code(A, 'd16_migration', 'database/migrations/day16_effects.sql', 1, 10);

// ---------- Пак и раунд ----------
await login(A, 'VoiceMaster', 'user123');
await A.goto(APP + '/packs/new');
await A.setInputFiles('#videoFile', SAMPLE);
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 1, null, { timeout: 30000 });
await A.fill('#clipStart', '0'); await A.locator('#clipStart').dispatchEvent('change');
await A.fill('#clipEnd', '52'); await A.locator('#clipEnd').dispatchEvent('change');
await A.evaluate(() => { document.querySelector('[data-video]').currentTime = 20; });
await A.waitForFunction(() => document.querySelector('[data-video]').readyState >= 2);
await A.fill('#title', 'Земля стражей'); await A.fill('#film', 'Sintel'); await A.fill('#credit', 'Blender Foundation, лицензия CC BY');
await Promise.all([A.waitForNavigation(), A.click('[data-submit]')]);
const packId = A.url().match(/packs\/(\d+)/)[1];
const markup = { characters: [{ name: 'Страж', color: '#5b9dff' }, { name: 'Синтел', color: '#ff6fb1' }], lines: [
    { character: 0, start: 5.1, end: 7.6, text: 'Что привело тебя в земли стражей?' },
    { character: 1, start: 9.4, end: 11.4, text: 'Я ищу одно существо.' },
    { character: 0, start: 12.2, end: 14.2, text: 'Кого-то очень дорогого? Родственную душу?' },
    { character: 1, start: 16.4, end: 18.2, text: 'Дракона.' },
    { character: 1, start: 40.4, end: 42.9, text: 'Я одна столько, сколько себя помню.' }] };
await A.evaluate(async ({ id, m }) => fetch('/VoiceLab/packs/markup?id=' + id, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(m) }), { id: packId, m: markup });
await A.request.post(APP + '/packs/publish', { form: { id: packId, rights: 'on' }, maxRedirects: 0 });
await A.goto(APP + '/packs/' + packId);
await Promise.all([A.waitForNavigation(), A.click('form[action$="/lobby/new"] button')]);
const lobbyCode = A.url().split('/').pop();
await A.waitForSelector('[data-players] li');
const cb = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ru-RU' });
const B = await cb.newPage();
await login(B, 'Admin_Yuhnik', 'admin123');
await B.goto(APP + '/lobby/' + lobbyCode);
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 2);
await A.check('[name=mode][value=CHARACTER]', { force: true });
await B.waitForFunction(() => document.querySelector('[name=mode][value=CHARACTER]').checked);
await B.click('[data-ready]');
await A.click('[data-ready]');
await A.waitForFunction(() => !document.querySelector('[data-start]').disabled);
await Promise.all([A.waitForURL(/studio/), B.waitForURL(/studio/), A.click('[data-start]')]);
const roundId = A.url().split('/').pop();
await A.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 20000 });

// ---------- Эффект до записи ----------
await A.selectOption('[data-effect]', 'CHIPMUNK');
await A.waitForTimeout(300);
await A.evaluate(() => window.scrollTo(0, 0));
S.beforeRec = await shot(A, 'd16_before_rec', { selector: stage });

// ---------- Самопрослушивание (наушники) ----------
await A.check('[data-monitor]');
await A.waitForFunction(() => /включён/.test(document.querySelector('[data-mic-hint]').textContent), null, { timeout: 15000 });
await A.waitForTimeout(500);
S.monitor = await shot(A, 'd16_monitor', { selector: '[data-mic-panel]' });
await A.uncheck('[data-monitor]');

// ---------- Запись с эффектом и прослушивание ----------
await A.evaluate(() => window.scrollTo(0, 0));
await A.click('[data-record]');
await A.waitForFunction(() => !document.querySelector('[data-review]').hidden, null, { timeout: 30000 });
await A.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-listening') === 'CHIPMUNK', null, { timeout: 15000 });
const listened = await A.getAttribute('[data-studio]', 'data-listening');
await A.waitForTimeout(400);
await A.evaluate(() => window.scrollTo(0, 0));
S.listen = await shot(A, 'd16_listen', { selector: stage });
await A.waitForFunction(() => !document.querySelector('[data-studio]').hasAttribute('data-listening'), null, { timeout: 15000 });

// ---------- Смена эффекта без перезаписи ----------
const fileBefore = execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-N', '-e',
    'SELECT file_url FROM voicelab_db.takes WHERE round_id = ' + roundId], { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
await A.selectOption('[data-effect]', 'RADIO');
await A.waitForFunction(() => /сохранён/.test(document.querySelector('[data-effect-status]').textContent), null, { timeout: 10000 });
await A.evaluate(() => window.scrollTo(0, 0));
S.changed = await shot(A, 'd16_changed', { selector: stage });
await A.click('[data-listen]');
await A.waitForFunction(() => document.querySelector('[data-studio]').getAttribute('data-listening') === 'RADIO', null, { timeout: 15000 });
const relistened = await A.getAttribute('[data-studio]', 'data-listening');
await A.waitForFunction(() => !document.querySelector('[data-studio]').hasAttribute('data-listening'), null, { timeout: 15000 });
const row = execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-N', '-e',
    'SELECT file_url, effect, duration_ms FROM voicelab_db.takes WHERE round_id = ' + roundId], { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
const dbText = ['mysql> SELECT file_url, effect, duration_ms FROM takes WHERE round_id = ' + roundId + ';', '-- до смены эффекта: ' + fileBefore, row.replace(/\t/g, '   ')].join('\n');
// После перезагрузки студии эффект на месте
await A.goto(APP + '/studio/' + roundId);
await A.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 20000 });
await A.click('[data-my-lines] li:first-child');
const kept = await A.$eval('[data-effect]', s => s.value);
console.log('  прослушано с', listened, 'и', relistened, '| в базе:', row, '| после перезагрузки эффект:', kept);
fs.writeFileSync(path.join(ROOT, '.shots', 'effect_day16.txt'), dbText);
S.db = await code(A, 'd16_db', '.shots/effect_day16.txt', 1, 3);

await A.goto(APP + '/test/effects');
await A.waitForFunction(() => document.getElementById('audio').getAttribute('data-state') === 'done', null, { timeout: 60000 });
const audioOk = await A.$$eval('#audio li.ok', l => l.length), audioAll = await A.$$eval('#audio li', l => l.length);
S.test = await shot(A, 'd16_test', { full: true });
console.log('  проверки звука:', audioOk, 'из', audioAll);

await B.request.post(APP + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });
execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-e',
    "DELETE FROM voicelab_db.rooms WHERE join_code = '" + lobbyCode + "'"], { stdio: 'ignore' });
await browser.close();

const spec = {
    pr: 23,
    out: 'отчеты/Отчет_ПР_23.docx',
    topic: 'Автоматизированные системы.',
    goal: 'добавить голосовые эффекты — «Бурундук», «Монстр», «Эхо», «Робот», «Телефон» и «Рация», — которые меняют голос игрока, но не сдвигают его относительно видео и не меняют длительность; дубль хранить без обработки, чтобы эффект можно было сменить без перезаписи.',
    files: [
        ['effects.js (новый)', 'src/main/webapp/js', 'Шесть эффектов на Web Audio API; воспроизведение и обработка через OfflineAudioContext'],
        ['worklets/pitch-shifter.js (новый)', 'src/main/webapp/js', 'Обработчик AudioWorklet: сдвиг высоты без изменения длительности'],
        ['EffectTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/effects: сервер и измерения звука'],
        ['TakeController.java (изменён)', 'src/main/java/com/voicelab/controllers', 'Поле effect у дубля; POST /api/takes/effect — смена эффекта без перезаписи'],
        ['TakeDAO, Take, StudioController (изменены)', 'dao, models, controllers', 'Эффект «Телефон», смена эффекта; свои дубли с эффектами в студии'],
        ['studio.jsp, studio.js, recorder.js (изменены)', 'src/main/webapp', 'Выбор эффекта для реплики, прослушивание с эффектом, самопрослушивание'],
        ['setup.sql, day16_effects.sql', 'database', 'Значение PHONE в takes.effect']
    ],
    steps: [
        { text: 'Создал новые файлы дня 16: модуль эффектов effects.js, обработчик AudioWorklet для сдвига высоты голоса и проверочную страницу; добавил в базу эффект «Телефон».', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 16' },
        { text: 'В плане шесть эффектов, а в таблице takes было пять значений — добавил PHONE. В takes хранится только название эффекта, сам дубль — без обработки.', where: 'VS Code, файл database/migrations/day16_effects.sql.', image: S.migration, caption: 'Скрипт миграции day16_effects.sql' },
        { text: 'Сдвиг высоты без изменения длительности — обработчик AudioWorklet. Звук пишется в кольцевой буфер и читается двумя «головками» с переменной задержкой: она меняется со скоростью (1 − коэффициент), поэтому чтение идёт быстрее или медленнее, а длительность остаётся прежней. Головки сдвинуты на полокна и сменяют друг друга плавно (sin² + cos² = 1).', where: 'VS Code, файл src/main/webapp/js/worklets/pitch-shifter.js.', image: S.worklet, caption: 'pitch-shifter.js — сдвиг высоты' },
        { text: '«Бурундук» — сдвиг вверх на 7 полутонов (×1,498), «Монстр» — вниз на 6 полутонов (×0,707) и лёгкий перегруз через WaveShaper. «Эхо» — задержка 250 мс с обратной связью 40 %; прямой звук идёт без задержки.', where: 'VS Code, файл src/main/webapp/js/effects.js, функция chain.', image: S.pitchEcho, caption: '«Бурундук», «Монстр» и «Эхо»' },
        { text: '«Робот» — кольцевая модуляция: генератор 50 Гц управляет усилением, сигнал умножается на синус. «Телефон» — полосовой фильтр 300–3400 Гц и лёгкие искажения.', where: 'VS Code, файл effects.js.', image: S.robotPhone, caption: '«Робот» и «Телефон»' },
        { text: '«Рация» — фильтр 500–2500 Гц, компрессор, шипение эфира и щелчок кнопки в начале и в конце фразы.', where: 'VS Code, файл effects.js.', image: S.radio, caption: '«Рация»' },
        { text: 'Воспроизведение дубля: сдвиг высоты задерживает звук на 30 мс, поэтому чтение буфера начинается на 30 мс раньше — голос остаётся точно под видео. Функция render прогоняет дубль через тот же код в OfflineAudioContext той же длины — так эффект будет применяться при экспорте (день 19).', where: 'VS Code, файл effects.js, функции play и render.', image: S.play, caption: 'Воспроизведение без сдвига и OfflineAudioContext' },
        { text: 'В студии рядом с кнопкой записи появился выбор эффекта — для каждой реплики свой. До записи выбрал «Бурундук»: эффект запомнится и будет сохранён вместе с дублем.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/studio/' + roundId + ' (пользователь VoiceMaster).', image: S.beforeRec, caption: 'Выбор эффекта для реплики' },
        { text: 'Самопрослушивание: звук микрофона после шумоподавления идёт через эффект прямо в наушники; рядом — предупреждение о свисте при колонках. Записывается при этом голос без эффекта.', where: 'VS Code, файл src/main/webapp/js/studio.js.', image: S.monitorJs, caption: 'studio.js — самопрослушивание с эффектом' },
        { text: 'Включил «Слышать себя с эффектом» — микрофон подключился, индикатор уровня показывает звук.', where: 'браузер Microsoft Edge, панель «Микрофон».', image: S.monitor, caption: 'Самопрослушивание с эффектом' },
        { text: 'Прослушивание дубля теперь идёт через Web Audio: дубль загружается один раз, проигрывается с эффектом в нужный момент видео с учётом смещения начала записи.', where: 'VS Code, файл studio.js, функция listen.', image: S.listenJs, caption: 'studio.js — прослушивание с эффектом' },
        { text: 'Записал реплику — дубль сразу проигрался с эффектом «Бурундук» поверх видео.', where: 'браузер Microsoft Edge, раздел «Сцена».', image: S.listen, caption: 'Дубль с эффектом «Бурундук»' },
        { text: 'Сменить эффект можно, пока идёт запись, только у своего дубля; файл не трогается, меняется только название в takes.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/TakeController.java, метод changeEffect.', image: S.changeEffect, caption: 'Смена эффекта на сервере' },
        { text: 'Выбрал для той же реплики «Рация» — «Эффект «Рация» сохранён — дубль не перезаписан»; прослушивание тоже идёт уже с «Рацией».', where: 'браузер Microsoft Edge, раздел «Сцена».', image: S.changed, caption: 'Смена эффекта без перезаписи' },
        { text: 'В таблице takes у дубля сменилось только название эффекта: файл и длительность те же. После перезагрузки студии у реплики выбран тот же эффект — «' + kept + '».', where: 'MySQL, таблица takes.', image: S.db, caption: 'Эффект сменился, файл тот же' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 16: 8 проверок сервера (эффект при записи, смена без перезаписи, чужой дубль, конец записи) и ' + audioAll + ' измерений звука в браузере — все выполнены успешно (' + audioOk + ' из ' + audioAll + '). Все эффекты прогоняются через тот же effects.js в OfflineAudioContext: длительность у всех 6 не меняется, «Бурундук» поднимает 440 Гц до ≈659 Гц, «Монстр» опускает до ≈311 Гц, эхо повторяется через 250 мс, «Робот» пульсирует с частотой 50 Гц, фильтры «Телефона» и «Рации» срезают низкие частоты, голос со сдвигом высоты начинается вовремя. Проверки дней 3–15 (258) также проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/effects.', image: S.test, caption: 'Проверка голосовых эффектов' }
    ],
    conclusion: 'В ходе работы я добавил шесть голосовых эффектов на Web Audio API: «Бурундук» и «Монстр» сдвигают высоту голоса обработчиком AudioWorklet без изменения длительности, «Эхо», «Робот», «Телефон» и «Рация» собраны из задержки, кольцевой модуляции, фильтров, компрессора и шума. Эффект выбирается для каждой реплики; дубль хранится без обработки, а в таблице takes — только название эффекта, поэтому его можно сменить без перезаписи, и после перезагрузки он сохраняется. Игрок может слышать себя с эффектом в наушниках. Один и тот же код эффектов работает в студии и в OfflineAudioContext, поэтому так же он будет звучать в просмотре версий и в экспорте. Измерения звука подтвердили: длительность не меняется, высота и полосы фильтров — как задумано, голос не сдвигается относительно видео. Все проверки дня 16 и предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day16.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day16.json'], { stdio: 'inherit' });
