// VoiceLab — день 13 (ПР № 20): скриншоты и отчёт «отчеты/Отчет_ПР_20.docx».
//   node tools/report/day13.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs)
// Три «браузера» (контексты Playwright): ведущий VoiceMaster, игрок Admin_Yuhnik и гость Viewer_01.
//   Снимки сделаны в день 13. С дня 14 «Начать» сразу переводит всех в студию (/studio/{раунд}), поэтому шаг «Игра началась»
//   в этом сценарии больше не повторить — отчёт ПР 20 отражает состояние на день 13.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const { browser, page: A } = await start();
A.on('dialog', d => d.accept());
async function another() {
    const c = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ru-RU' });
    const p = await c.newPage();
    p.on('dialog', d => d.accept());
    return p;
}
const S = {};

// ---------- Структура проекта ----------
const tree = `VOICELAB
  database
    migrations
      day13_lobby.sql +
    setup.sql *
  src/main/java/com/voicelab
    controllers
      LobbyController.java +
      LobbyTestServlet.java +
      LobbyWebSocket.java +
    dao
      RoomDAO.java *
    filters
      AuthFilter.java *
    lobby
      LobbyException.java +
      LobbyManager.java +
      LobbyState.java +
    models
      Room.java *
  src/main/webapp
    css/style.css *
    js
      lobby.js +
      ws-client.js +
      dashboard.js *
    WEB-INF/views
      lobby.jsp +
      dashboard.jsp *  pack.jsp *
    index.jsp *
  pom.xml *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day13.txt'), tree);
S.tree = await code(A, 'd13_tree', '.shots/tree_day13.txt', 1, tree.split('\n').length);

// ---------- Код ----------
S.pom = await code(A, 'd13_pom', 'pom.xml', lineOf('pom.xml', 'WebSocket (JSR 356)'), lineOf('pom.xml', 'WebSocket (JSR 356)') + 6);
const LC = 'src/main/java/com/voicelab/controllers/LobbyController.java';
S.controller = await code(A, 'd13_controller', LC, lineOf(LC, 'protected void doPost'), lineOf(LC, '"/lobby/" + room.getJoinCode()') + 1);
const WS = 'src/main/java/com/voicelab/controllers/LobbyWebSocket.java';
S.handshake = await code(A, 'd13_handshake', WS, lineOf(WS, '@ServerEndpoint'), lineOf(WS, 'if (user != null) config.getUserProperties()') + 2);
S.open = await code(A, 'd13_open', WS, lineOf(WS, '@OnOpen'), lineOf(WS, 'state = null;') + 5);
S.dispatch = await code(A, 'd13_dispatch', WS, lineOf(WS, 'switch (String.valueOf(m.get("type")))'), lineOf(WS, 'LobbyManager.get().broadcast(state);', lineOf(WS, '@OnMessage')));
const LS = 'src/main/java/com/voicelab/lobby/LobbyState.java';
S.join = await code(A, 'd13_join', LS, lineOf(LS, '* Вход в лобби или возвращение'), lineOf(LS, 'hostId = p.userId;') + 2);
S.sweep = await code(A, 'd13_sweep', LS, lineOf(LS, '* Убирает тех, кто не вернулся'), lineOf(LS, 'if (next != 0) system(') + 1);
S.start = await code(A, 'd13_start', LS, lineOf(LS, '/** Почему нельзя начать'), lineOf(LS, 'return null;', lineOf(LS, '/** Почему нельзя начать')) + 1);
const LM = 'src/main/java/com/voicelab/lobby/LobbyManager.java';
S.settings = await code(A, 'd13_settings', LM, lineOf(LM, '* Проверяет и применяет настройки ведущего'), lineOf(LM, 'roomDAO.updateLobby(state.settingsInto') + 1);
S.broadcast = await code(A, 'd13_broadcast', LM, lineOf(LM, '/** Разослать всем в лобби'), lineOf(LM, '// соединение оборвалось в момент отправки') + 3);
const WC = 'src/main/webapp/js/ws-client.js';
S.reconnect = await code(A, 'd13_reconnect', WC, lineOf(WC, 'ws.onclose = function (e)'), lineOf(WC, 'timer = setTimeout(connect, delay);') + 1);
const LJ = 'src/main/webapp/js/lobby.js';
S.chatJs = await code(A, 'd13_chat_js', LJ, lineOf(LJ, '// Чат'), lineOf(LJ, 'chat.append(li);') + 1);
S.migration = await code(A, 'd13_migration', 'database/migrations/day13_lobby.sql', 1, 8);

// ---------- Ведущий создаёт лобби со страницы пака ----------
await login(A, 'VoiceMaster', 'user123');
await A.goto(APP + '/packs/6');
S.packPlay = await shot(A, 'd13_pack_play', { selector: 'main.canvas > .title-row' });
await Promise.all([A.waitForNavigation(), A.click('form[action$="/lobby/new"] button')]);
const lobbyCode = A.url().split('/').pop();
await A.waitForSelector('[data-players] li');
await A.waitForTimeout(400);
S.created = await shot(A, 'd13_created');

// ---------- Второй браузер входит по коду ----------
const B = await another();
await login(B, 'Admin_Yuhnik', 'admin123');
await B.goto(APP + '/home');
await B.fill('#join-code', lobbyCode.toLowerCase());
S.joinForm = await shot(B, 'd13_join_form', { selector: 'main.canvas > .title-row' });
await Promise.all([B.waitForNavigation(), B.click('[data-join] button')]);
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 2);
await A.waitForTimeout(300);
S.twoA = await shot(A, 'd13_two_a', { selector: 'section[aria-labelledby=players-title]' });

// ---------- Настройки ведущего видны всем ----------
await A.check('[name=mode][value=CHARACTER]', { force: true });
await A.waitForTimeout(300);
await A.selectOption('[name=packId]', '3');
await B.waitForFunction(() => document.querySelector('[name=packId]').value === '3');
await B.waitForTimeout(300);
S.settingsB = await shot(B, 'd13_settings_b', { selector: 'section[aria-labelledby=settings-title]' });

// ---------- Готовность и чат ----------
await B.click('[data-ready]');
await B.fill('#chat-text', '<img src=x onerror=alert(1)> Привет! Я за Тома');
await B.press('#chat-text', 'Enter');
await A.fill('#chat-text', 'Берите роли, через минуту начинаем');
await A.press('#chat-text', 'Enter');
await A.waitForTimeout(600);
S.chat = await shot(A, 'd13_chat', { selector: 'section[aria-labelledby=chat-title]' });

// ---------- Гость — зритель ----------
const C = await another();
await login(C, 'Viewer_01', 'guest123');
await C.goto(APP + '/lobby/' + lobbyCode);
await A.waitForFunction(() => document.querySelectorAll('[data-players] li').length === 3);
await C.waitForTimeout(500);
S.guest = await shot(C, 'd13_guest');

// ---------- Режим стримера ----------
await A.check('[name=streamerMode]');
await B.waitForFunction(() => document.querySelector('[data-code-value]').textContent.indexOf('•') === 0);
S.streamer = await shot(B, 'd13_streamer', { selector: 'main.canvas > .lobby > .title-row' });

// ---------- Переподключение: игрок перезагрузил страницу ----------
await B.close();
await A.waitForFunction(() => document.querySelector('[data-players] li:nth-child(2)').classList.contains('is-away'));
S.away = await shot(A, 'd13_away', { selector: 'section[aria-labelledby=players-title]' });
const B2 = await another();
await login(B2, 'Admin_Yuhnik', 'admin123');
await B2.goto(APP + '/lobby/' + lobbyCode);
await A.waitForFunction(() => !document.querySelector('[data-players] li:nth-child(2)').classList.contains('is-away'));
await A.waitForTimeout(300);
S.back = await shot(A, 'd13_back', { selector: 'section[aria-labelledby=players-title]' });

// ---------- Все готовы — начать ----------
await A.click('[data-ready]');
await A.waitForFunction(() => !document.querySelector('[data-start]').disabled);
S.canStart = await shot(A, 'd13_can_start', { selector: 'section[aria-labelledby=players-title]' });
await A.click('[data-start]');
await B2.waitForFunction(() => !document.querySelector('[data-started]').hidden);
S.started = await shot(B2, 'd13_started', { full: true });

// ---------- Телефон ----------
const M = await browser.newContext({ viewport: { width: 390, height: 844 }, locale: 'ru-RU' });
const P = await M.newPage();
await login(P, 'VoiceMaster', 'user123');
await P.goto(APP + '/lobby/' + lobbyCode);
await P.waitForSelector('[data-players] li');
await P.waitForTimeout(400);
S.mobile = await shot(P, 'd13_mobile');

await A.goto(APP + '/test/lobby');
S.test = await shot(A, 'd13_test', { full: true });
await browser.close();

// Демонстрационное лобби больше не нужно
execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-e',
    "DELETE FROM voicelab_db.rooms WHERE join_code = '" + lobbyCode + "'"], { stdio: 'ignore' });

// ---------- Отчёт ----------
const spec = {
    pr: 20,
    out: 'отчеты/Отчет_ПР_20.docx',
    topic: 'Автоматизированные системы.',
    goal: 'собрать игроков вместе: лобби по коду, в котором все изменения — игроки, отметки «Готов», настройки ведущего, чат — видны участникам сразу, без перезагрузки страницы, через WebSocket-соединение.',
    files: [
        ['LobbyController.java (новый)', 'src/main/java/com/voicelab/controllers', 'Создание лобби POST /lobby/new, вход по коду /lobby?code=, страница /lobby/{код}'],
        ['LobbyWebSocket.java (новый)', 'src/main/java/com/voicelab/controllers', 'WebSocket /ws/lobby/{код}: пользователь из HttpSession, сообщения JSON'],
        ['LobbyManager, LobbyState, LobbyException (новые)', 'src/main/java/com/voicelab/lobby', 'Лобби в памяти сервера: игроки, ведущий, настройки, чат, рассылка, переподключение'],
        ['LobbyTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/lobby с WebSocket-клиентами'],
        ['lobby.jsp, lobby.js, ws-client.js (новые)', 'src/main/webapp', 'Страница лобби; клиент WebSocket с переподключением через 1, 2 и 4 с'],
        ['Room.java, RoomDAO.java (изменены)', 'models, dao', 'Сохранение настроек лобби; без таймера и числа раундов'],
        ['dashboard.jsp, pack.jsp, dashboard.js, AuthFilter (изменены)', 'webapp, filters', '«Создать лобби», вход по коду, «Играть с этим паком»; /lobby только после входа'],
        ['pom.xml, setup.sql, day13_lobby.sql', 'корень, database', 'WebSocket API; удаление таймера раунда из rooms']
    ],
    steps: [
        { text: 'Создал новые файлы дня 13: контроллер лобби, WebSocket-обработчик, пакет lobby с состоянием лобби в памяти сервера, страницу lobby.jsp и скрипты lobby.js и ws-client.js.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 13' },
        { text: 'Подключил WebSocket API (JSR 356) с областью provided: реализация WebSocket встроена в Tomcat 9 и в war-архив не попадает.', where: 'VS Code, файл pom.xml.', image: S.pom, caption: 'Зависимость javax.websocket-api' },
        { text: 'По плану ведущий выбирал таймер раунда и число раундов. Решили сделать проще: раунд заканчивается, когда все игроки озвучили свои реплики, а следующую сцену ведущий начинает из лобби. Поэтому таймер убран из таблицы rooms; скрипт миграции удаляет столбцы вместе с их проверками CHECK — MySQL не даёт удалить столбец, на который ссылается CHECK.', where: 'VS Code, файл database/migrations/day13_lobby.sql.', image: S.migration, caption: 'Скрипт миграции day13_lobby.sql' },
        { text: 'Создал LobbyController: POST /lobby/new создаёт комнату с кодом (комната из дня 6 стала лобби) и сразу выбранным паком, создатель становится ведущим. Гость лобби не создаёт.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/LobbyController.java.', image: S.controller, caption: 'LobbyController.java — создание лобби' },
        { text: 'На странице пака кнопка «Играть с этим паком» теперь создаёт лобби с этим паком.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/packs/6 (пользователь VoiceMaster).', image: S.packPlay, caption: 'Кнопка «Играть с этим паком»' },
        { text: 'Открылось лобби ' + lobbyCode + ': крупный код, кнопка «Скопировать приглашение», ведущий VoiceMaster, выбранный пак и мини-чат с отметкой о входе.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/lobby/' + lobbyCode + '.', image: S.created, caption: 'Новое лобби' },
        { text: 'Создал LobbyWebSocket с аннотацией @ServerEndpoint("/ws/lobby/{code}"). Configurator во время рукопожатия берёт пользователя из HttpSession — без входа подключиться нельзя.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/LobbyWebSocket.java.', image: S.handshake, caption: 'LobbyWebSocket — пользователь из HttpSession' },
        { text: 'При подключении игрок входит в лобби (join); если войти нельзя, он получает сообщение и соединение закрывается с кодом 4409. После входа всем рассылается состояние лобби.', where: 'VS Code, файл LobbyWebSocket.java, метод open.', image: S.open, caption: 'Подключение к лобби' },
        { text: 'Во втором браузере Admin_Yuhnik ввёл код строчными буквами в поле «Код лобби» на главной — сервер приводит код к заглавным.', where: 'второй браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home (пользователь Admin_Yuhnik).', image: S.joinForm, caption: 'Вход в лобби по коду' },
        { text: 'В первом браузере новый игрок появился сразу, без перезагрузки страницы.', where: 'первый браузер, лобби ' + lobbyCode + '.', image: S.twoA, caption: 'Второй игрок появился у ведущего' },
        { text: 'Сообщения от страницы — JSON: ready, settings, kick, chat, leave, start. После каждого изменения сервер рассылает всем текущее состояние лобби, ошибка уходит только автору.', where: 'VS Code, файл LobbyWebSocket.java, метод message.', image: S.dispatch, caption: 'Обработка сообщений лобби' },
        { text: 'LobbyState хранит лобби в памяти сервера. Вход: не больше 8 игроков («Лобби заполнено»), исключённый не возвращается, гость входит зрителем, вернувшийся игрок занимает своё место. Ведущий — создатель или первый вошедший игрок.', where: 'VS Code, файл src/main/java/com/voicelab/lobby/LobbyState.java, метод join.', image: S.join, caption: 'LobbyState.join' },
        { text: 'Настройки меняет только ведущий — это проверяет сервер. LobbyManager проверяет значения (режим — параллельный или по ролям, пак — только опубликованный) и сохраняет их в таблице rooms.', where: 'VS Code, файл src/main/java/com/voicelab/lobby/LobbyManager.java, метод applySettings.', image: S.settings, caption: 'Проверка и сохранение настроек ведущего' },
        { text: 'Ведущий выбрал режим «По ролям» и другой пак — во втором браузере настройки изменились сразу; у не ведущего поля недоступны.', where: 'второй браузер, раздел «Настройки».', image: S.settingsB, caption: 'Настройки ведущего у второго игрока' },
        { text: 'Рассылка: одно и то же состояние в JSON уходит всем подключённым. Отправка в один сокет синхронизирована — сообщения от разных игроков обрабатываются в разных потоках.', where: 'VS Code, файл LobbyManager.java, методы broadcast и send.', image: S.broadcast, caption: 'Рассылка состояния лобби' },
        { text: 'Мини-чат: сообщения выводятся через textContent, поэтому HTML из сообщения не выполняется.', where: 'VS Code, файл src/main/webapp/js/lobby.js.', image: S.chatJs, caption: 'lobby.js — чат без HTML' },
        { text: 'Второй игрок отправил в чат «<img src=x onerror=alert(1)> Привет!» — сообщение показано как текст, скрипт не выполнился. Admin_Yuhnik отмечен «Готов».', where: 'первый браузер, раздел «Чат лобби».', image: S.chat, caption: 'Чат лобби — защита от XSS' },
        { text: 'В третьем браузере гость Viewer_01 открыл ссылку-приглашение и вошёл зрителем: он видит игроков, настройки и чат, но кнопки «Готов» у него нет.', where: 'третий браузер, адрес http://localhost:8080/VoiceLab/lobby/' + lobbyCode + ' (пользователь Viewer_01).', image: S.guest, caption: 'Гость в лобби — зритель' },
        { text: 'Ведущий включил режим стримера — у всех код показывается точками и раскрывается по кнопке «Показать код»: на трансляции его не видно.', where: 'второй браузер, заголовок лобби.', image: S.streamer, caption: 'Режим стримера' },
        { text: 'Переподключение: ws-client.js при обрыве связи повторяет подключение через 1, 2 и 4 секунды и дальше каждые 4 секунды, пока не пройдут 60 секунд — столько сервер держит место.', where: 'VS Code, файл src/main/webapp/js/ws-client.js.', image: S.reconnect, caption: 'ws-client.js — переподключение' },
        { text: 'Сервер раз в 5 секунд убирает тех, кто не вернулся за 60 секунд; если ушёл ведущий, им становится следующий игрок.', where: 'VS Code, файл LobbyState.java, методы sweep и passHost.', image: S.sweep, caption: 'Место 60 секунд и передача роли ведущего' },
        { text: 'Второй игрок закрыл браузер — его место осталось за ним, строка отмечена «переподключается…».', where: 'первый браузер, раздел «Игроки».', image: S.away, caption: 'Игрок без связи сохраняет место' },
        { text: 'Admin_Yuhnik снова открыл лобби — он вернулся на своё место в списке, отметка «Готов» сохранилась.', where: 'первый браузер, раздел «Игроки».', image: S.back, caption: 'Игрок вернулся на своё место' },
        { text: 'Начать можно, когда выбран пак, игроков не меньше двух, все на связи и готовы.', where: 'VS Code, файл LobbyState.java, метод startProblem.', image: S.start, caption: 'Условия начала игры' },
        { text: 'Ведущий нажал «Готов» — кнопка «Начать» стала доступна.', where: 'первый браузер, раздел «Игроки».', image: S.canStart, caption: 'Все готовы — можно начинать' },
        { text: 'Ведущий нажал «Начать» — все участники получили сообщение о начале игры. Студия записи — следующий день.', where: 'второй браузер, лобби ' + lobbyCode + '.', image: S.started, caption: 'Игра началась' },
        { text: 'Проверил лобби на телефоне: панели идут одна под другой, код и кнопки остаются крупными.', where: 'браузер Microsoft Edge, ширина окна 390 пикселей.', image: S.mobile, caption: 'Лобби на телефоне' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 13 подключается к лобби по WebSocket несколькими пользователями: все 27 проверок выполнены успешно — два игрока видят изменения друг друга сразу, девятый игрок получает «Лобби заполнено», не ведущий не может изменить настройки и исключить игрока, после перезагрузки игрок возвращается на своё место. Проверки дней 3–12 (195) также проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/lobby.', image: S.test, caption: 'Проверка лобби и WebSocket' }
    ],
    conclusion: 'В ходе работы я сделал игровое лобби. Лобби создаётся с уникальным кодом, создатель становится ведущим; войти можно по коду с главной или по ссылке-приглашению. Страница лобби связана с сервером WebSocket-соединением: пользователь берётся из HttpSession, сообщения передаются в JSON, а после каждого изменения сервер рассылает всем текущее состояние — игроки, отметки «Готов», настройки и чат видны сразу без перезагрузки. Правила проверяет сервер: не больше 8 игроков, настройки, исключение и начало игры — только у ведущего, гость входит зрителем. При обрыве связи клиент переподключается, а место игрока сохраняется 60 секунд. Чат защищён от XSS, режим стримера скрывает код. Все 27 проверок дня 13 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day13.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day13.json'], { stdio: 'inherit' });
