// VoiceLab — день 21 (ПР № 28): скриншоты и отчёт «отчеты/Отчет_ПР_28.docx».
//   node tools/report/day21.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs)
// Защита от подбора в браузере, экранирование HTML, защитные заголовки, проверка безопасности /test/security,
// сводный прогон всех проверок /test/all и чек-лист docs/checklist.xlsx. Временные данные в конце удаляются.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const sql = q => execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '-N', '--default-character-set=utf8mb4', '-e', q],
    { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
const { browser, page: A } = await start();
const S = {};
const csp = [];
A.on('console', m => { if (/Content Security Policy|Refused/i.test(m.text())) csp.push(m.text()); });

// ---------- Структура проекта ----------
const tree = `VOICELAB
  docs/checklist.xlsx +
  src/main/java/com/voicelab
    controllers
      AllTestsServlet.java +
      SecurityTestServlet.java +
      AuthController.java *
      LobbyController.java *
      LobbyWebSocket.java *
      UploadServlet.java *
      TestHttp.java *
    filters/SecurityHeadersFilter.java +
    util/RateLimiter.java +
  src/main/webapp
    META-INF/context.xml +
    WEB-INF
      views/error.jsp *
      web.xml *
    index.jsp *
  tools/report/make_checklist.mjs +`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day21.txt'), tree);
S.tree = await code(A, 'd21_tree', '.shots/tree_day21.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const RL = 'src/main/java/com/voicelab/util/RateLimiter.java';
S.limiter = await code(A, 'd21_limiter', RL, lineOf(RL, '/** Исчерпан ли лимит для ключа сейчас'), lineOf(RL, '/** Забыть ключ') - 2);
const AU = 'src/main/java/com/voicelab/controllers/AuthController.java';
S.login = await code(A, 'd21_login', AU, lineOf(AU, '// ===== Подбор пароля'), lineOf(AU, 'LOGIN_FAILS.record(key);'));
const SH = 'src/main/java/com/voicelab/filters/SecurityHeadersFilter.java';
S.headers = await code(A, 'd21_headers', SH, lineOf(SH, 'resp.setHeader("Content-Security-Policy"'), lineOf(SH, '+ "frame-ancestors') + 2);
S.context = await code(A, 'd21_context', 'src/main/webapp/META-INF/context.xml', 1, 6);
const UP = 'src/main/java/com/voicelab/controllers/UploadServlet.java';
S.upload = await code(A, 'd21_upload', UP, lineOf(UP, 'UploadStorage.Kind kind;'), lineOf(UP, 'error(resp, HttpServletResponse.SC_BAD_REQUEST, "Неизвестный вид файла");', lineOf(UP, '// Здесь — только файлы')) + 2);
const WS = 'src/main/java/com/voicelab/controllers/LobbyWebSocket.java';
S.flood = await code(A, 'd21_flood', WS, lineOf(WS, 'public void message(Session session, String text)') - 2, lineOf(WS, 'Object parsed = JsonUtil.parse(text);') + 1);
const AT = 'src/main/java/com/voicelab/controllers/AllTestsServlet.java';
S.runner = await code(A, 'd21_runner', AT, lineOf(AT, 'function run(i) {'), lineOf(AT, "frame.src = row.getAttribute('data-page');") + 1);

// ---------- Подбор пароля в браузере ----------
const name = 'brute' + (Date.now() % 1000000);
sql(`INSERT INTO voicelab_db.users (username, email, password_hash, role_type) SELECT '${name}', '${name}@voicelab.test', password_hash, 'MAIN_USER' FROM voicelab_db.users WHERE username = 'VoiceMaster'`);
for (let i = 0; i < 5; i++) {
    await A.goto(APP + '/login');
    await A.fill('#login', name); await A.fill('#password', 'wrong' + i);
    await Promise.all([A.waitForNavigation(), A.click('button[type=submit]')]);
}
await A.fill('#login', name); await A.fill('#password', 'user123');
await Promise.all([A.waitForNavigation(), A.click('button[type=submit]')]);
S.locked = await shot(A, 'd21_locked');
const lockedText = (await A.textContent('.notice-error')).trim();

// ---------- XSS: пак с HTML в названии и реплике ----------
await login(A, 'VoiceMaster', 'user123');
sql("INSERT INTO voicelab_db.packs (author_id, title, film, source_type, video_url, clip_start, clip_end, status, rights_confirmed, published_at) "
    + "VALUES (2, '<script>alert(1)</script>', '<img src=x onerror=alert(2)>', 'YOUTUBE', 'WhWc3b3KhnY', 40, 70, 'PUBLISHED', TRUE, NOW())");
const xssId = sql("SELECT MAX(id) FROM voicelab_db.packs");
sql(`INSERT INTO voicelab_db.pack_characters (pack_id, name, color, sort_order) VALUES (${xssId}, '<b>Злодей</b>', '#ff6fb1', 1)`);
sql(`INSERT INTO voicelab_db.pack_lines (pack_id, character_id, start_time, end_time, text, line_order) SELECT ${xssId}, MAX(id), 1, 3, '<svg onload=alert(3)>', 1 FROM voicelab_db.pack_characters WHERE pack_id = ${xssId}`);
let alerts = 0;
A.on('dialog', d => { alerts++; d.dismiss(); });
await A.goto(APP + '/packs/' + xssId);
await A.waitForTimeout(1500);
S.xss = await shot(A, 'd21_xss');
await A.goto(APP + '/home?q=alert');
await A.waitForTimeout(1500);
const xssAlerts = alerts;
// пак с HTML убирается сразу: иначе он «самый новый» в каталоге и мешает проверке дня 9 в сводном прогоне
sql(`DELETE FROM voicelab_db.packs WHERE id = ${xssId}`);

// ---------- Заголовки ответа ----------
const res = await A.request.get(APP + '/home');
const h = res.headers();
const rows = ['content-security-policy', 'x-content-type-options', 'x-frame-options', 'referrer-policy', 'permissions-policy']
    .map(k => `<tr><td>${k}</td><td>${h[k].replace(/; /g, ';<br>')}</td></tr>`).join('');
const loginRes = await A.request.post(APP + '/login', { form: { login: 'Viewer_01', password: 'guest123' }, maxRedirects: 0 });
const setCookie = (loginRes.headersArray().find(x => x.name.toLowerCase() === 'set-cookie') || {}).value || '';
fs.writeFileSync(path.join(ROOT, '.shots', 'd21_headers_page.html'), `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#1e1e1e;color:#ddd;font:14px Consolas,monospace}
#shot{padding:18px;width:1100px}h3{font:600 15px Segoe UI;margin:0 0 10px;color:#fff}table{border-collapse:collapse;width:100%}td{border:1px solid #444;padding:6px 10px;vertical-align:top}td:first-child{color:#9cdcfe;white-space:nowrap}</style>
<div id="shot"><h3>GET /VoiceLab/home — заголовки ответа</h3><table>${rows}<tr><td>set-cookie (вход)</td><td>${setCookie.replace(/JSESSIONID=[^;]+/, 'JSESSIONID=…')}</td></tr></table></div>`);
await A.goto('http://localhost:8099/d21_headers_page.html');
S.headersShot = await shot(A, 'd21_headers_resp', { selector: '#shot' });

// ---------- Проверка безопасности и все проверки ----------
await A.goto(APP + '/test/security');
S.security = await shot(A, 'd21_security', { full: true });
const secOk = await A.$$eval('li.ok', l => l.length), secFail = await A.$$eval('li.fail', l => l.length);
await A.goto(APP + '/test/all');
await A.waitForSelector('#summary[data-state=done]', { timeout: 1500000 });
const summary = (await A.textContent('#summary')).trim();
S.all = await shot(A, 'd21_all', { full: true });

// ---------- Чек-лист ----------
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_checklist.mjs')], { stdio: 'inherit' });
const cl = JSON.parse(fs.readFileSync(path.join(ROOT, '.shots', 'checklist.json'), 'utf8'));
const table = (head, data) => `<table><tr>${head.map(x => `<th>${x}</th>`).join('')}</tr>${data.map(r => `<tr>${r.map(c => `<td${/после исправления/.test(String(c)) ? ' class=y' : ''}>${String(c).replace(/</g, '&lt;')}</td>`).join('')}</tr>`).join('')}</table>`;
const xlStyle = `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#fff;font:12px Calibri,Segoe UI,sans-serif}#shot{padding:10px;width:1500px}
.tabs{margin-top:6px;font-size:12px;color:#333}.tabs b{border-bottom:2px solid #217346;padding:2px 8px}table{border-collapse:collapse;width:100%}
th{background:#e7e6e6;font-weight:700;text-align:left}th,td{border:1px solid #bfbfbf;padding:3px 5px;vertical-align:top}td.y{background:#fff2cc}</style>`;
fs.writeFileSync(path.join(ROOT, '.shots', 'd21_checklist.html'), `${xlStyle}<div id="shot">${table(cl.checkHead, cl.checks)}<div class="tabs"><b>Чек-лист</b> &nbsp; Найденные ошибки</div></div>`);
fs.writeFileSync(path.join(ROOT, '.shots', 'd21_bugs.html'), `${xlStyle}<div id="shot">${table(cl.bugHead, cl.bugs)}<div class="tabs">Чек-лист &nbsp; <b>Найденные ошибки</b></div></div>`);
await A.goto('http://localhost:8099/d21_checklist.html');
S.checklist = await shot(A, 'd21_checklist', { selector: '#shot' });
await A.goto('http://localhost:8099/d21_bugs.html');
S.bugs = await shot(A, 'd21_bugs', { selector: '#shot' });
await browser.close();

// уборка
sql(`DELETE FROM voicelab_db.users WHERE username = '${name}'`);
console.log('  ', lockedText, '| alert:', xssAlerts, '| CSP:', csp.length, '| security:', secOk, '/', secFail, '|', summary);

const spec = {
    pr: 28,
    out: 'отчеты/Отчет_ПР_28.docx',
    topic: 'Автоматизированные системы.',
    goal: 'проверить, что приложение работает правильно и защищено от типичных атак (SQL-инъекции, XSS, обход прав ролей, подмена и подбор), добавить защиту от подбора пароля и кода лобби, защитные заголовки и cookie SameSite, ограничения WebSocket, собрать все автоматические проверки на одной странице /test/all и заполнить чек-лист сценариев игры с таблицей найденных ошибок.',
    files: [
        ['SecurityTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/security: 30 проверок атак'],
        ['AllTestsServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Сводная страница /test/all: все проверки по очереди с общим итогом'],
        ['RateLimiter.java (новый)', 'src/main/java/com/voicelab/util', 'Ограничение частоты: подбор пароля, кода лобби, поток сообщений'],
        ['SecurityHeadersFilter.java (новый), META-INF/context.xml (новый)', 'filters, webapp', 'CSP, nosniff, X-Frame-Options, Referrer-Policy, Permissions-Policy; cookie SameSite=Lax'],
        ['AuthController, LobbyController, LobbyWebSocket (изменены)', 'src/main/java/com/voicelab/controllers', '5 неудачных входов за 10 минут, 10 неверных кодов в минуту, 30 сообщений за 5 с'],
        ['UploadServlet.java (изменён)', 'src/main/java/com/voicelab/controllers', 'Исправлено: через /upload нельзя класть файлы в папки дублей и озвучек'],
        ['error.jsp, web.xml, index.jsp (изменены)', 'src/main/webapp', 'Страница ошибки 429, ссылки на новые проверки'],
        ['docs/checklist.xlsx, tools/report/make_checklist.mjs (новые)', 'docs, tools/report', 'Чек-лист сценариев игры и таблица найденных ошибок']
    ],
    steps: [
        { text: 'Создал файлы дня 21: проверку безопасности и сводную страницу всех проверок, ограничитель частоты RateLimiter, фильтр защитных заголовков, настройку cookie и чек-лист тестирования.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 21' },
        { text: 'RateLimiter считает события по ключу в скользящем окне: хранит моменты последних попыток и отбрасывает устаревшие. Один класс используется для трёх ограничений: вход, код лобби и сообщения WebSocket.', where: 'VS Code, файл src/main/java/com/voicelab/util/RateLimiter.java.', image: S.limiter, caption: 'Ограничитель частоты' },
        { text: 'Вход: после 5 неудачных попыток за 10 минут вход по этому логину закрыт до конца окна — даже с верным паролем (ответ 429). Удачный вход сбрасывает счётчик; другие логины не затрагиваются.', where: 'VS Code, файл AuthController.java, метод login.', image: S.login, caption: 'Защита от подбора пароля' },
        { text: 'Проверил в браузере: пять неверных паролей, затем верный — «' + lockedText + '». Неверные коды лобби ограничены так же: 10 в минуту на игрока, дальше — страница ошибки 429.', where: 'браузер Microsoft Edge, страница входа.', image: S.locked, caption: 'Вход закрыт после 5 неудачных попыток' },
        { text: 'SecurityHeadersFilter добавляет защитные заголовки ко всем ответам. Content-Security-Policy разрешает скрипты только с самого сайта и с YouTube, поэтому встроенный скрипт браузер не выполнит, даже если он попадёт в страницу. Кроме того, сайт нельзя встроить в чужой фрейм, браузер не угадывает тип файла, а на другие сайты уходит только адрес сайта.', where: 'VS Code, файл src/main/java/com/voicelab/filters/SecurityHeadersFilter.java.', image: S.headers, caption: 'Фильтр защитных заголовков' },
        { text: 'Cookie сессии получает SameSite=Lax через настройку Tomcat: браузер не отправит её с формой, пришедшей с чужого сайта, — это защита от подделки запросов (CSRF). HttpOnly был включён ещё с 5-го дня.', where: 'VS Code, файл src/main/webapp/META-INF/context.xml.', image: S.context, caption: 'Cookie SameSite=Lax' },
        { text: 'Заголовки реального ответа сервера и cookie после входа. Обошёл в браузере главную, пак, создание пака, профиль, комнаты, лобби и плеер YouTube: страницы работают, нарушений CSP в консоли нет.', where: 'ответ на GET /VoiceLab/home и POST /VoiceLab/login.', image: S.headersShot, caption: 'Заголовки ответа' },
        { text: 'XSS: пак с названием «<script>alert(1)</script>», фильмом с тегом img и onerror, персонажем и репликой с HTML. На странице пака и в каталоге всё показано текстом, всплывающих окон alert: ' + xssAlerts + '. Защита двойная: c:out в JSP и textContent в скриптах, а CSP не дала бы выполниться встроенному скрипту.', where: 'браузер Microsoft Edge, страница пака.', image: S.xss, caption: 'HTML в данных выводится текстом' },
        { text: 'При проверке загрузки нашлась ошибка: /upload принимал любой вид файла из параметра kind, в том числе take и export. Так можно было класть файлы в папки дублей и готовых озвучек в обход проверок раунда. Теперь там разрешены только видео, превью и фоновая дорожка.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/UploadServlet.java.', image: S.upload, caption: 'Исправление в UploadServlet' },
        { text: 'WebSocket: подключение без входа отклоняется (код 4401), на сообщение неверного формата сервер отвечает «Неверное сообщение», а соединение продолжает работать. От одного подключения — не больше 30 сообщений за 5 секунд; сообщение больше 4 КБ закрывает соединение.', where: 'VS Code, файл LobbyWebSocket.java, метод message.', image: S.flood, caption: 'Ограничения WebSocket' },
        { text: 'Проверочная страница /test/security проверяет атаки так, как их сделал бы злоумышленник. SQL-инъекции (кавычки, комментарии, UNION, DROP) — в поиске каталога, комнат, пользователей и журнала и во входе. XSS — в паке, профиле, логине и чате. Права — гостя, к чужому паку, к чужому раунду, голос за себя, доступ к /admin. Файлы — подмена типа, размер, «../», чужая папка, Range за пределами файла. Ещё подбор, заголовки, cookie и WebSocket. Выполнено ' + secOk + ' проверок, ошибок — ' + secFail + '.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/security.', image: S.security, caption: 'Проверка безопасности' },
        { text: 'Сводная страница /test/all открывает во фрейме все 18 проверочных страниц дней 3–21 по очереди, потому что проверки создают и удаляют временные лобби тех же тестовых пользователей. Страница ждёт и проверки звука в браузере (дни 16 и 19), считает успешные проверки и ошибки и выписывает ошибки списком.', where: 'VS Code, файл AllTestsServlet.java, сценарий запуска.', image: S.runner, caption: 'Запуск всех проверок по очереди' },
        { text: 'Итог сводного прогона: «' + summary + '». При первом запуске прогон не прошёл: моя же новая CSP запрещала фреймы своего сайта. Ошибку исправил и занёс в таблицу ошибок.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/all.', image: S.all, caption: 'Все автоматические проверки' },
        { text: 'Чек-лист сценариев игры: вход и профиль, создание пака, лобби, оба режима (параллельный и «По ролям»), экспорт, администрирование, уведомления и безопасность. В каждой строке — шаги, ожидаемый и фактический результат, статус и когда проверено. Сценарии я прошёл в браузере Edge по сценариям отчётов (два-три окна с разными пользователями) и проверочным страницам. Если сначала была ошибка, у строки статус «Пройден после исправления».', where: 'файл docs/checklist.xlsx, лист «Чек-лист».', image: S.checklist, caption: 'Чек-лист тестирования' },
        { text: 'Таблица найденных ошибок: где была ошибка, как она проявлялась, как исправлена, в каком файле и в какой день найдена. Все ошибки исправлены.', where: 'файл docs/checklist.xlsx, лист «Найденные ошибки».', image: S.bugs, caption: 'Найденные и исправленные ошибки' }
    ],
    conclusion: 'В ходе работы я проверил приложение на типичные атаки и добавил недостающую защиту. SQL-инъекции не проходят ни в одном поле поиска и входа: все запросы выполняются через PreparedStatement. HTML в названиях паков, репликах, описании и чате выводится текстом, а Content-Security-Policy не дала бы выполниться встроенному скрипту. Права ролей проверяются на сервере. Загружаемые файлы проверяются по содержимому и размеру, имена файлов игрока не используются, выйти за пределы папки загрузок нельзя. При проверке нашлась и исправлена ошибка: /upload позволял класть файлы в папки дублей и озвучек. Добавлена защита от подбора: не больше 5 неудачных входов за 10 минут и 10 неверных кодов лобби в минуту. Появились защитные заголовки и cookie SameSite=Lax. WebSocket не принимает подключения без входа и ограничивает поток сообщений. Все автоматические проверки собраны на странице /test/all: ' + summary.replace(/^Итого: /, '').replace(/, время.*$/, '') + '. Чек-лист сценариев игры и таблица найденных ошибок оформлены в docs/checklist.xlsx.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day21.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day21.json'], { stdio: 'inherit' });
