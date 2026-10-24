// VoiceLab — день 14 (ПР № 21): скриншоты и отчёт «отчеты/Отчет_ПР_21.docx».
//   node tools/report/day14.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs, видео C:\dev\samples\sintel_trailer-480p.mp4)
// Демонстрационный пак — трейлер Sintel (Blender Foundation, CC BY) с разметкой из дня 12; в конце пак и лобби удаляются.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const SAMPLE = 'C:/dev/samples/sintel_trailer-480p.mp4';
const { browser, page: A } = await start();
A.on('dialog', d => d.accept());
async function another(width = 1440, height = 900) {
    const c = await browser.newContext({ viewport: { width, height }, locale: 'ru-RU' });
    const p = await c.newPage();
    p.on('dialog', d => d.accept());
    return p;
}
const S = {};
const stage = 'section[aria-labelledby=stage-title]';

// ---------- Структура проекта ----------
const tree = `VOICELAB
  src/main/java/com/voicelab
    controllers
      StudioController.java +
      StudioTestServlet.java +
      LobbyWebSocket.java *
      LobbyTestServlet.java *
      PackApiServlet.java *
    lobby
      LobbyManager.java *
      LobbyState.java *
    models
      Round.java *
  src/main/webapp
    css/style.css *
    js
      player.js +
      prompter.js +
      timeline.js +
      studio.js +
      lobby.js *
      pack-editor.js *
    WEB-INF/views
      studio.jsp +
      lobby.jsp *  pack_editor.jsp *
    index.jsp *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day14.txt'), tree);
S.tree = await code(A, 'd14_tree', '.shots/tree_day14.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const PA = 'src/main/java/com/voicelab/controllers/PackApiServlet.java';
S.scriptApi = await code(A, 'd14_script_api', PA, lineOf(PA, 'private void script('), lineOf(PA, '",\\"characters\\":[" + characters') + 1);
const RD = 'src/main/java/com/voicelab/models/Round.java';
S.roles = await code(A, 'd14_roles', RD, lineOf(RD, '* Роли раунда (день 14)'), lineOf(RD, 'return roles;', lineOf(RD, 'assignRoles')) + 1);
const LM = 'src/main/java/com/voicelab/lobby/LobbyManager.java';
S.start = await code(A, 'd14_start', LM, lineOf(LM, '* Начало игры (день 14)'), lineOf(LM, 'return roundId;') + 3);
const SC = 'src/main/java/com/voicelab/controllers/StudioController.java';
S.access = await code(A, 'd14_access', SC, lineOf(SC, '// ===== Кто смотрит'), lineOf(SC, 'Вы не участвуете в этом раунде') + 2);
const PL = 'src/main/webapp/js/player.js';
S.playerApi = await code(A, 'd14_player_api', PL, lineOf(PL, '// ===== Источник: видео HTML5 или YouTube'), lineOf(PL, 'ready: function () { return true; }') + 2);
S.playerFrame = await code(A, 'd14_player_frame', PL, lineOf(PL, '// ===== Громкость, фоновая дорожка и конец сцены'), lineOf(PL, 'requestAnimationFrame(frame);', lineOf(PL, 'function frame(now)')) + 1);
const PR = 'src/main/webapp/js/prompter.js';
S.prompter = await code(A, 'd14_prompter_js', PR, lineOf(PR, '// своя реплика заливается цветом'), lineOf(PR, "if (counting) el.countdown.textContent") + 1);
const CSS = 'src/main/webapp/css/style.css';
S.karaokeCss = await code(A, 'd14_karaoke_css', CSS, lineOf(CSS, '/* Караоке:'), lineOf(CSS, '/* Караоке:') + 1);
const SJ = 'src/main/webapp/js/studio.js';
S.tick = await code(A, 'd14_tick', SJ, lineOf(SJ, '// ===== Каждый кадр'), lineOf(SJ, 'requestAnimationFrame(tick);', lineOf(SJ, 'function tick()')) + 2);

// ---------- Демонстрационный пак из трейлера Sintel ----------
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

await A.goto(APP + '/api/packs/' + packId + '/script');
S.scriptJson = await shot(A, 'd14_script_json');

// ---------- Лобби: «По ролям», оба готовы, «Начать» ----------
await A.goto(APP + '/packs/' + packId);
await Promise.all([A.waitForNavigation(), A.click('form[action$="/lobby/new"] button')]);
const lobbyCode = A.url().split('/').pop();
await A.waitForSelector('[data-players] li');
const B = await another();
await login(B, 'Admin_Yuhnik', 'admin123');
await B.goto(APP + '/lobby/' + lobbyCode);
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 2);
await A.check('[name=mode][value=CHARACTER]', { force: true });
await B.waitForFunction(() => document.querySelector('[name=mode][value=CHARACTER]').checked);
await B.click('[data-ready]');
await A.click('[data-ready]');
await A.waitForFunction(() => !document.querySelector('[data-start]').disabled);
S.lobby = await shot(A, 'd14_lobby', { selector: 'section[aria-labelledby=players-title]' });
await Promise.all([A.waitForURL(/studio/), B.waitForURL(/studio/), A.click('[data-start]')]);
const roundId = A.url().split('/').pop();
await A.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 20000 });
await B.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 20000 });
S.studio = await shot(A, 'd14_studio');
S.studioB = await shot(B, 'd14_studio_b', { selector: 'section[aria-labelledby=players-title]' });

// ---------- Таймлайн: щелчок по своей реплике ----------
await A.locator('section[aria-labelledby=timeline-title]').scrollIntoViewIfNeeded();
await A.click('.tl-line.is-mine >> nth=1');
await A.waitForTimeout(500);
const afterPick = await A.evaluate(() => document.querySelector('[data-video]').currentTime);
console.log('  щелчок по реплике 16,4 с → видео на', afterPick.toFixed(2));
S.timeline = await shot(A, 'd14_timeline', { selector: 'section[aria-labelledby=timeline-title]' });

// ---------- Воспроизведение: отсчёт, караоке, приглушение ----------
await A.evaluate(() => window.scrollTo(0, 0));
await A.evaluate(() => { document.querySelector('[data-video]').currentTime = 3; });
await A.click('[data-play]');
await A.waitForFunction(() => !document.querySelector('[data-countdown]').hidden, null, { timeout: 20000 });
const before = await A.evaluate(() => document.querySelector('[data-video]').volume);
S.countdown = await shot(A, 'd14_countdown', { selector: stage });
await A.waitForFunction(() => document.querySelector('[data-prompter-now]').classList.contains('is-mine'), null, { timeout: 10000 });
await A.waitForTimeout(900);
const during = await A.evaluate(() => document.querySelector('[data-video]').volume);
S.karaoke = await shot(A, 'd14_karaoke', { selector: stage });
await A.waitForFunction(() => !document.querySelector('[data-prompter-now]').classList.contains('is-mine'), null, { timeout: 10000 });
await A.waitForTimeout(500);
const after = await A.evaluate(() => document.querySelector('[data-video]').volume);
console.log('  громкость оригинала: до реплики', before, 'на реплике', during, 'после', after);
await A.click('[data-play]');

// Чужая реплика у второго игрока: оригинал не приглушается
await B.evaluate(() => { document.querySelector('[data-video]').currentTime = 9.6; });
await B.click('[data-play]');
await B.waitForFunction(() => document.querySelector('[data-prompter-now]').textContent.indexOf('Я ищу') === 0, null, { timeout: 10000 });
await B.waitForTimeout(600);
const otherVolume = await B.evaluate(() => document.querySelector('[data-video]').volume);
S.otherLine = await shot(B, 'd14_other_line', { selector: stage });
await B.click('[data-play]');

// Конец сцены: видео останавливается на 52-й секунде
await A.evaluate(() => { document.querySelector('[data-video]').currentTime = 50; });
await A.click('[data-play]');
await A.waitForFunction(() => document.querySelector('[data-video]').paused, null, { timeout: 10000 });
const stopped = await A.evaluate(() => document.querySelector('[data-video]').currentTime);
console.log('  чужая реплика у второго игрока: громкость', otherVolume, '; конец сцены:', stopped.toFixed(2));
S.end = await shot(A, 'd14_end', { selector: stage });

// ---------- Телефон ----------
const P = await another(390, 844);
await login(P, 'VoiceMaster', 'user123');
await P.goto(APP + '/studio/' + roundId);
await P.waitForFunction(() => document.querySelector('[data-my-lines] li'), null, { timeout: 20000 });
S.mobile = await shot(P, 'd14_mobile');

await A.goto(APP + '/test/studio');
S.test = await shot(A, 'd14_test', { full: true });

// Убрать демонстрационные пак и лобби (опубликованный пак удаляет администратор, файлы — вместе с ним)
await B.request.post(APP + '/packs/delete', { form: { id: packId }, maxRedirects: 0 });
execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-e',
    "DELETE FROM voicelab_db.rooms WHERE join_code = '" + lobbyCode + "'"], { stdio: 'ignore' });
await browser.close();

const pct = v => Math.round(v * 100) + ' %';
const spec = {
    pr: 21,
    out: 'отчеты/Отчет_ПР_21.docx',
    topic: 'Автоматизированные системы.',
    goal: 'сделать студию записи — экран, на котором игрок озвучивает сцену: видео играет только в пределах сцены, суфлёр показывает реплики вовремя с отсчётом и заливкой текста, оригинальный голос приглушается на репликах игрока и возвращается после.',
    files: [
        ['StudioController.java (новый)', 'src/main/java/com/voicelab/controllers', 'Студия /studio/{раунд}: доступ игроков и зрителей, роли, отметки «записано»'],
        ['StudioTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/studio'],
        ['PackApiServlet.java (изменён)', 'src/main/java/com/voicelab/controllers', 'Сценарий пака /api/packs/{id}/script в JSON'],
        ['LobbyManager, LobbyState, Round (изменены)', 'lobby, models', '«Начать» создаёт раунд в базе; распределение ролей «По ролям»'],
        ['studio.jsp, studio.js (новые)', 'src/main/webapp', 'Страница студии: плеер, суфлёр, игроки, таймлайн'],
        ['player.js, prompter.js, timeline.js (новые)', 'src/main/webapp/js', 'Плеер (видео и YouTube), суфлёр с отсчётом и караоке, таймлайн реплик'],
        ['lobby.js, pack-editor.js (изменены)', 'src/main/webapp/js', 'Переход в студию после «Начать»; редактор использует общий плеер'],
        ['style.css (изменён)', 'src/main/webapp/css', 'Оформление студии, заливка текста реплики']
    ],
    steps: [
        { text: 'Создал новые файлы дня 14: контроллер студии, страницу studio.jsp и модули player.js, prompter.js, timeline.js и studio.js.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 14' },
        { text: 'Добавил в PackApiServlet сценарий пака GET /api/packs/{id}/script: источник видео и фрагмент, фоновая дорожка, персонажи с цветами и реплики с тайм-кодами — одним запросом в JSON.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/PackApiServlet.java, метод script.', image: S.scriptApi, caption: 'Сценарий пака для студии' },
        { text: 'Для демонстрации опубликовал пак «Земля стражей» из трейлера Sintel (Blender Foundation, лицензия CC BY) с разметкой из дня 12 и проверил ответ сценария.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/api/packs/' + packId + '/script.', image: S.scriptJson, caption: 'Ответ /api/packs/{id}/script' },
        { text: 'Распределение ролей в режиме «По ролям»: персонажи раздаются по очереди игрокам, отсортированным по ID; если персонажей больше, у кого-то их несколько. В параллельном режиме каждый озвучивает всю сцену. Одно правило работает и при начале игры, и в студии.', where: 'VS Code, файл src/main/java/com/voicelab/models/Round.java, метод assignRoles.', image: S.roles, caption: 'Round.assignRoles' },
        { text: '«Начать» в лобби теперь создаёт раунд в таблице rounds (фаза «запись») и записывает игроков в round_players. Синхронизация на лобби не даст создать два раунда при двойном нажатии. Для «По ролям» игроков должно быть не больше, чем персонажей в паке.', where: 'VS Code, файл src/main/java/com/voicelab/lobby/LobbyManager.java, метод start.', image: S.start, caption: 'Начало игры создаёт раунд' },
        { text: 'В лобби ведущий VoiceMaster выбрал режим «По ролям», оба игрока готовы.', where: 'браузер Microsoft Edge, лобби ' + lobbyCode + '.', image: S.lobby, caption: 'Лобби перед началом игры' },
        { text: 'Ведущий нажал «Начать» — оба браузера сами перешли в студию раунда ' + roundId + '. Сверху большой плеер, под ним суфлёр, справа игроки с ролями и отметками «записывает», внизу — свои реплики. VoiceMaster досталась роль Синтел, Admin_Yuhnik — Страж.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/studio/' + roundId + ' (пользователь VoiceMaster).', image: S.studio, caption: 'Студия записи' },
        { text: 'StudioController пускает в студию игроков раунда и зрителей лобби; постороннему — ошибка 403.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/StudioController.java.', image: S.access, caption: 'Доступ к студии' },
        { text: 'Во втором браузере у Admin_Yuhnik своя роль — Страж; отметки игроков одинаковы у обоих.', where: 'второй браузер, раздел «Игроки».', image: S.studioB, caption: 'Игроки и роли у второго игрока' },
        { text: 'Модуль player.js — общий интерфейс для двух источников: видео HTML5 (загруженный клип) и YouTube IFrame API. Время считается от начала фрагмента. Редактор разметки дня 12 теперь тоже использует этот модуль.', where: 'VS Code, файл src/main/webapp/js/player.js.', image: S.playerApi, caption: 'player.js — видео HTML5 и YouTube' },
        { text: 'На каждом кадре плеер плавно (за 250 мс) меняет громкость: на реплике игрока — до 10 %, а если у пака есть фоновая дорожка, вместо оригинала звучит она, синхронно с видео. Дойдя до конца сцены, плеер останавливается.', where: 'VS Code, файл player.js, функция frame.', image: S.playerFrame, caption: 'Приглушение оригинала и конец сцены' },
        { text: 'Таймлайн: свои реплики — крупные блоки с отметкой «записано / не записано», чужие — тонкие полосы снизу. Щелчок по реплике «Дракона.» (16,4 с) перевёл видео на ' + afterPick.toFixed(1).replace('.', ',') + ' с — за 1,5 с до реплики, чтобы успеть вступить.', where: 'браузер Microsoft Edge, раздел «Мои реплики».', image: S.timeline, caption: 'Таймлайн своих реплик' },
        { text: 'Суфлёр: текущая реплика крупно, следующая бледнее. Перед своей репликой — отсчёт 3-2-1, во время своей реплики текст заливается цветом игрока по ходу времени: доля заливки передаётся в CSS-переменную --progress.', where: 'VS Code, файл src/main/webapp/js/prompter.js.', image: S.prompter, caption: 'prompter.js — отсчёт и караоке' },
        { text: 'Заливка сделана градиентом, обрезанным по тексту (background-clip: text): слева цвет игрока, справа обычный цвет, граница — --progress.', where: 'VS Code, файл src/main/webapp/css/style.css.', image: S.karaokeCss, caption: 'CSS заливки текста реплики' },
        { text: 'Нажал «Играть сцену»: за 3 секунды до своей реплики поверх видео начался отсчёт, а суфлёр показывает реплику Стража.', where: 'браузер Microsoft Edge, студия, раздел «Сцена».', image: S.countdown, caption: 'Отсчёт 3-2-1 перед своей репликой' },
        { text: 'Своя реплика заливается цветом игрока по ходу времени, внизу — следующая реплика. Громкость оригинала: до реплики ' + pct(before) + ', на реплике ' + pct(during) + ', после реплики снова ' + pct(after) + '.', where: 'браузер Microsoft Edge, студия, раздел «Сцена».', image: S.karaoke, caption: 'Своя реплика: караоке и приглушение' },
        { text: 'Студия на каждом кадре обновляет суфлёр, курсор таймлайна и приглушает оригинал только на своих репликах.', where: 'VS Code, файл src/main/webapp/js/studio.js, функция tick.', image: S.tick, caption: 'studio.js — обновление на каждом кадре' },
        { text: 'У второго игрока та же реплика Синтел — чужая: текст без заливки, оригинал не приглушается (громкость ' + pct(otherVolume) + ').', where: 'второй браузер, студия, раздел «Сцена».', image: S.otherLine, caption: 'Чужая реплика — без приглушения' },
        { text: 'Перемотал на 50-ю секунду и включил — видео остановилось в конце сцены, на ' + stopped.toFixed(1).replace('.', ',') + ' с из 52.', where: 'браузер Microsoft Edge, студия.', image: S.end, caption: 'Видео играет только в пределах сцены' },
        { text: 'Проверил студию на телефоне: плеер, суфлёр и кнопки идут одной колонкой.', where: 'браузер Microsoft Edge, ширина окна 390 пикселей.', image: S.mobile, caption: 'Студия на телефоне' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 14: все 16 проверок выполнены успешно — сценарий пака, распределение ролей, создание раунда при начале игры, отказ «По ролям» при лишних игроках, доступ к студии игрока, зрителя и постороннего, отметки «записано», скрипты студии. Проверки дней 3–13 (222) также проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/studio.', image: S.test, caption: 'Проверка студии записи' }
    ],
    conclusion: 'В ходе работы я сделал студию записи. После «Начать» в лобби сервер создаёт раунд, распределяет роли, и все участники переходят в студию. Сценарий пака загружается одним запросом в JSON. Общий модуль player.js работает и со своим видео, и с роликом YouTube, играет только сцену пака и плавно приглушает оригинал до 10 % на репликах игрока, а после реплики возвращает громкость. Суфлёр показывает текущую и следующую реплики, перед своей репликой ведёт отсчёт 3-2-1 и заливает текст цветом игрока по ходу времени; таймлайн показывает свои реплики с отметками «записано» и переводит видео к выбранной. Суфлёр совпадает с разметкой пака; тайм-коды демонстрационного пака из трейлера Sintel взяты из автопоиска по звуку (день 12). Все 16 проверок дня 14 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day14.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day14.json'], { stdio: 'inherit' });
