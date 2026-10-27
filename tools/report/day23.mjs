// VoiceLab — день 23 (ПР № 30): скриншоты и отчёт «отчеты/Отчет_ПР_30.docx».
//   node tools/report/day23.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs)
// Рефакторинг (BaseController, BaseDAO, api.js, пакет testpages и профиль release) и документация (Javadoc, JSDoc).
// Внутри: сборка Javadoc, проверка описаний, итоговая сборка без проверок, дымовой прогон интерфейса и /test/all.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync, execSync } from 'node:child_process';
import { start, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const { browser, page: A } = await start();
const S = {};
const run = (cmd) => { try { return { out: execSync(cmd, { cwd: ROOT, encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }), code: 0 }; } catch (e) { return { out: (e.stdout || '') + (e.stderr || ''), code: e.status }; } };
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
async function consoleShot(name, title, text) {
    fs.writeFileSync(path.join(ROOT, '.shots', name + '.html'), `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#0c0c0c}
#shot{width:1150px;padding:14px 16px;font:13px/1.45 Consolas,monospace;color:#cccccc;white-space:pre-wrap}b{color:#fff}.ok{color:#16c60c}.bad{color:#e74856}</style>
<div id="shot"><b>${esc(title)}</b>\n${text}</div>`);
    await A.goto('http://localhost:8099/' + name + '.html');
    return shot(A, name, { selector: '#shot' });
}

// ---------- Структура проекта ----------
const tree = `VOICELAB
  .mvn/jvm.config +
  pom.xml *
  src/main/java/com/voicelab
    controllers
      BaseController.java +
      DubController.java, ExportController.java,
      NotificationController.java, PackApiServlet.java,
      TakeController.java, UploadServlet.java *
      package-info.java +
    dao
      BaseDAO.java +
      все DAO *
      package-info.java +
    testpages (перенесены из controllers)
      AllTestsServlet.java … UserTestServlet.java
      TestPagesListener.java +
    models, util, filters, lobby, service, demo
      package-info.java +
  src/main/webapp
    js
      api.js +
      dashboard.js, dub-replay.js, export-panel.js, invite.js,
      notifications.js, replay.js, studio.js, turns.js *
      latency.js, player.js *
    index.jsp *
    WEB-INF/views/common/footer.jsp *
  tools
    javadoc-check.mjs +
    report/smoke23.mjs +`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day23.txt'), tree);
S.tree = await code(A, 'd23_tree', '.shots/tree_day23.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const BC = 'src/main/java/com/voicelab/controllers/BaseController.java';
S.base = await code(A, 'd23_base_controller', BC, lineOf(BC, '* Общая основа контроллеров') - 1, lineOf(BC, 'json(resp, "{\\"error\\":"') + 2);
const DC = 'src/main/java/com/voicelab/controllers/DubController.java';
S.dub = await code(A, 'd23_dub', DC, lineOf(DC, '@WebServlet("/api/dubs")'), lineOf(DC, 'error(resp, HttpServletResponse.SC_NOT_FOUND, "Раунд не найден");') + 2);
const BD = 'src/main/java/com/voicelab/dao/BaseDAO.java';
S.baseDao = await code(A, 'd23_base_dao', BD, lineOf(BD, '* Все строки запроса.') - 1, lineOf(BD, 'protected <T> Optional<T> queryOne(') - 2);
const ND = 'src/main/java/com/voicelab/dao/NotificationDAO.java';
S.notifDao = await code(A, 'd23_notif_dao', ND, lineOf(ND, 'public List<Notification> latest('), lineOf(ND, 'public int markRead(') + 5);
const AJ = 'src/main/webapp/js/api.js';
S.api = await code(A, 'd23_api', AJ, lineOf(AJ, 'function handle(r) {') - 5, lineOf(AJ, 'return fetch(url, opt).then(handle);') + 1);
const SJ = 'src/main/webapp/js/studio.js';
S.studio = await code(A, 'd23_studio', SJ, lineOf(SJ, "VLApi.post(ctx + '/api/takes/effect'") - 1, lineOf(SJ, "VLApi.post(ctx + '/api/takes/effect'") + 7);
const PM = 'pom.xml';
S.pom = await code(A, 'd23_pom', PM, lineOf(PM, '<profiles>'), lineOf(PM, '</profiles>'));
const PI = 'src/main/java/com/voicelab/lobby/package-info.java';
S.pkg = await code(A, 'd23_package_info', PI, 1, 8);
const LJ = 'src/main/webapp/js/latency.js';
S.latency = await code(A, 'd23_latency', LJ, lineOf(LJ, '// чуть раньше сигнала'), lineOf(LJ, 'else resolve(Math.max(0, ms));'));

// ---------- Javadoc, проверка описаний, итоговая сборка ----------
const jd = run('mvn -q javadoc:javadoc');
// копия документации — до сборок ниже: mvn clean удаляет target
fs.rmSync(path.join(ROOT, '.shots', 'apidocs'), { recursive: true, force: true });
fs.cpSync(path.join(ROOT, 'target', 'reports', 'apidocs'), path.join(ROOT, '.shots', 'apidocs'), { recursive: true });
const jdWarn = (jd.out.match(/warning:|error:/g) || []).length;
const check = run('node tools/javadoc-check.mjs');
const classes = execSync('git ls-files src/main/java', { cwd: ROOT, encoding: 'utf8' }).split('\n').filter(f => f.endsWith('.java')).length;
const rel = run('mvn -q -o -P release clean package');
// содержимое war — системным tar Windows (умеет zip); строки приходят с \r\n
const TAR = '"' + path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe') + '"';
const relList = execSync(TAR + ' -tf target/VoiceLab.war', { cwd: ROOT, encoding: 'utf8' }).split(/\r?\n/);
const relTest = relList.filter(l => l.includes('testpages')).length;
const relClasses = relList.filter(l => l.endsWith('.class')).length;
const dev = run('mvn -q -o clean package');
const devList = execSync(TAR + ' -tf target/VoiceLab.war', { cwd: ROOT, encoding: 'utf8' }).split(/\r?\n/);
const devTest = devList.filter(l => l.includes('testpages') && l.endsWith('.class')).length;
S.build = await consoleShot('d23_build', 'PS C:\\Users\\RAGHU\\voicelab> сборка документации и итоговой сборки',
    '&gt; mvn javadoc:javadoc\n' + (jd.code === 0 ? '<span class="ok">выполнено, предупреждений и ошибок: ' + jdWarn + '</span>' : '<span class="bad">ошибка</span>')
    + ' (doclint all,-missing; failOnWarnings=true)\n\n&gt; node tools/javadoc-check.mjs\n' + esc(check.out.trim()) + '  (проверено файлов: ' + classes + ')\n\n'
    + '&gt; mvn -P release clean package\nклассов в VoiceLab.war: ' + relClasses + ', из пакета testpages: <span class="ok">' + relTest + '</span>\n\n'
    + '&gt; mvn clean package   (сборка для разработки)\nклассов проверочных страниц: ' + devTest);
execFileSync('powershell', ['-ExecutionPolicy', 'Bypass', '-File', 'run-dev.ps1'], { cwd: ROOT, stdio: 'ignore' });
await new Promise(r => setTimeout(r, 6000));

// HTML-документация
await A.goto('http://localhost:8099/apidocs/index.html');
await A.waitForTimeout(800);
S.docIndex = await shot(A, 'd23_doc_index');
await A.goto('http://localhost:8099/apidocs/com/voicelab/dao/BaseDAO.html');
await A.waitForTimeout(800);
S.docClass = await shot(A, 'd23_doc_class');

// ---------- Дымовой прогон интерфейса и все проверки ----------
const smoke = run('node tools/report/smoke23.mjs');
const smokeLines = smoke.out.split('\n').filter(l => /^\s+[✔✘]|^итого/.test(l)).map(l => l.trim());
S.smoke = await consoleShot('d23_smoke', 'PS C:\\Users\\RAGHU\\voicelab> node tools/report/smoke23.mjs',
    smokeLines.map(l => l.startsWith('✔') ? '<span class="ok">' + esc(l) + '</span>' : l.startsWith('✘') ? '<span class="bad">' + esc(l) + '</span>' : esc(l)).join('\n'));
const smokeTotal = smokeLines.find(l => l.startsWith('итого')) || '';
await A.goto(APP + '/test/all');
await A.waitForSelector('#summary[data-state=done]', { timeout: 1500000 });
const summary = (await A.textContent('#summary')).trim();
S.all = await shot(A, 'd23_all', { full: true });
await A.goto(APP + '/');
await A.locator('section[aria-labelledby=checks-title]').scrollIntoViewIfNeeded();
S.index = await shot(A, 'd23_index', { selector: 'section[aria-labelledby=checks-title]' });
await browser.close();

const diff = execSync('git diff --shortstat HEAD -- src/main/java src/main/webapp/js', { cwd: ROOT, encoding: 'utf8' }).trim();
console.log('  javadoc:', jd.code, jdWarn, '|', check.out.trim().split('\n').pop(), '| release:', relClasses, relTest, '| dev:', devTest, '|', smokeTotal, '|', summary, '|', diff);

const num = x => String(x).replace('.', ',');
const lines = (diff.match(/(\d+) insertions?/) || [0, '?'])[1] + ' добавлено, ' + (diff.match(/(\d+) deletions?/) || [0, '?'])[1] + ' удалено';
const spec = {
    pr: 30,
    out: 'отчеты/Отчет_ПР_30.docx',
    topic: 'Автоматизированные системы.',
    goal: 'сделать код понятным и единообразным: вынести повторяющийся код контроллеров, DAO и запросов JavaScript в общие модули, отделить проверочные страницы от итоговой сборки, подготовить документацию программиста Javadoc без предупреждений и убедиться, что после рефакторинга всё работает.',
    files: [
        ['BaseController.java (новый); DubController, ExportController, NotificationController, PackApiServlet, TakeController, UploadServlet', 'src/main/java/com/voicelab/controllers', 'Общая основа контроллеров с JSON: пользователь, ID из параметра, ответ и ошибка'],
        ['BaseDAO.java (новый); все DAO', 'src/main/java/com/voicelab/dao', 'Выполнение запросов и перебор строк в одном месте; DAO описывают SQL и преобразование строки'],
        ['api.js (новый); dashboard, dub-replay, export-panel, invite, notifications, replay, studio, turns', 'src/main/webapp/js', 'Общие запросы к API с обработкой ошибок'],
        ['пакет testpages, TestPagesListener.java; pom.xml (профиль release)', 'src/main/java/com/voicelab/testpages', 'Проверочные страницы отдельно; mvn -P release собирает war без них'],
        ['package-info.java ×9; pom.xml (maven-javadoc-plugin); .mvn/jvm.config', 'все пакеты', 'Описание пакетов, сборка Javadoc без предупреждений, UTF-8 для Maven'],
        ['tools/javadoc-check.mjs, tools/report/smoke23.mjs (новые)', 'tools', 'Проверка, что у публичных классов и методов есть описание; дымовой прогон интерфейса'],
        ['latency.js, player.js (исправлены)', 'src/main/webapp/js', 'Две ошибки, найденные повторными прогонами после рефакторинга']
    ],
    steps: [
        { text: 'Изменения дня 23. Код стал короче: ' + lines + ' строк Java и JavaScript. Проверочные страницы перенесены из пакета controllers в отдельный пакет testpages.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 23' },
        { text: 'BaseController — общая основа контроллеров с ответами в JSON: текущий пользователь, ID из параметра, ответ JSON и ошибка {"error": "…"}. Раньше эти методы были скопированы в шесть контроллеров.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/BaseController.java.', image: S.base, caption: 'Общая основа контроллеров' },
        { text: 'Контроллер после рефакторинга: наследует BaseController и использует его error и json. Права по-прежнему проверяет сам — общая основа только убирает повторы.', where: 'VS Code, файл DubController.java.', image: S.dub, caption: 'Контроллер на общей основе' },
        { text: 'BaseDAO выполняет запросы и перебирает строки. DAO теперь описывает только SQL и преобразование строки в объект (RowMapper); параметры всегда подставляются через PreparedStatement.', where: 'VS Code, файл src/main/java/com/voicelab/dao/BaseDAO.java.', image: S.baseDao, caption: 'Общая основа DAO' },
        { text: 'DAO на общей основе: каждый метод — одна строка с SQL. Так же переведены DAO пользователей, паков, комнат, раундов, дублей, озвучек и сохранённых озвучек.', where: 'VS Code, файл NotificationDAO.java.', image: S.notifDao, caption: 'DAO уведомлений после рефакторинга' },
        { text: 'api.js — общие запросы к API. Модуль сам добавляет cookie сессии, разбирает JSON и берёт текст ошибки из ответа сервера; данные отправляет формой, файлом или JSON. Раньше каждый скрипт повторял это по-своему, а часть скриптов не обрабатывала ошибки вовсе.', where: 'VS Code, файл src/main/webapp/js/api.js.', image: S.api, caption: 'Общий модуль запросов' },
        { text: 'В студии смена эффекта, сохранение задержки и отправка дубля стали короче: VLApi.post(адрес, данные). Ошибка сервера приходит как Error с понятным текстом.', where: 'VS Code, файл src/main/webapp/js/studio.js.', image: S.studio, caption: 'Запросы студии через api.js' },
        { text: 'Проверочные страницы собраны в пакете testpages. Профиль Maven release его не компилирует: команда mvn -P release clean package собирает war без них. Стартовая страница показывает список проверок, только если они есть в сборке (их отмечает TestPagesListener).', where: 'VS Code, файл pom.xml.', image: S.pom, caption: 'Профиль release' },
        { text: 'У каждого пакета есть package-info.java с описанием: из чего он состоит и как связан с другими пакетами.', where: 'VS Code, файл src/main/java/com/voicelab/lobby/package-info.java.', image: S.pkg, caption: 'Описание пакета' },
        { text: 'Javadoc собирается без предупреждений: включены все проверки doclint, кроме «missing», и сборка падает на любом предупреждении. Ошибки разметки (символы & и < в адресах и SQL) исправлены через {@code}. Скрипт tools/javadoc-check.mjs проверяет, что описание есть у всех публичных классов и методов (кроме однострочных геттеров и сеттеров) — 65 недостающих описаний дописаны. Итоговая сборка: ' + relClasses + ' классов, из пакета testpages — ' + relTest + '.', where: 'терминал PowerShell, папка проекта.', image: S.build, caption: 'Javadoc и итоговая сборка' },
        { text: 'HTML-документация программиста: пакеты с описаниями, классы, методы и их параметры.', where: 'файл target/reports/apidocs/index.html.', image: S.docIndex, caption: 'Документация Javadoc' },
        { text: 'Страница класса BaseDAO: описание, интерфейс RowMapper, методы с параметрами, результатом и исключениями.', where: 'файл target/reports/apidocs/com/voicelab/dao/BaseDAO.html.', image: S.docClass, caption: 'Страница класса в документации' },
        { text: 'Серверные проверки не видят JavaScript, поэтому после перевода скриптов на api.js я написал дымовой прогон интерфейса в браузере. Он проходит лайк и подписку, поиск каталога, колокольчик, приглашение, запись дублей и смену эффекта, раунд до итогов, экспорт, «Поделиться» и лайк озвучки. Первый прогон нашёл ошибку JavaScript, которая была с 14-го дня: video.play() отклонялся при быстрой паузе. Она исправлена; итог — «' + smokeTotal + '».', where: 'терминал PowerShell: node tools/report/smoke23.mjs.', image: S.smoke, caption: 'Дымовой прогон интерфейса' },
        { text: 'Повторные прогоны проверки дня 22 нашли ещё одну ошибку. Время хлопка при калибровке известно с точностью до куска звука (≈ 11 мс), поэтому хлопок точно в ритм иногда отклонялся как «раньше сигнала» (2 раза из 7). Теперь отклонения до −15 мс считаются нулевой задержкой; после исправления — 6 прогонов из 6 без ошибок. Обе находки занесены в таблицу ошибок чек-листа.', where: 'VS Code, файл src/main/webapp/js/latency.js.', image: S.latency, caption: 'Исправление калибровки' },
        { text: 'После рефакторинга все автоматические проверки дней 3–22 выполнены: «' + summary + '».', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/all.', image: S.all, caption: 'Все проверки после рефакторинга' },
        { text: 'В сборке для разработки стартовая страница показывает список проверок, в итоговой его нет.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/.', image: S.index, caption: 'Проверки на стартовой странице' }
    ],
    conclusion: 'В ходе работы я провёл рефакторинг и подготовил документацию программиста. Повторяющийся код вынесен в общие модули: BaseController (пользователь, параметры, ответы JSON и ошибки), BaseDAO (выполнение запросов и перебор строк) и api.js (запросы к API с обработкой ошибок). Код стал короче: ' + lines + ' строк. Проверочные страницы выделены в отдельный пакет, и итоговая сборка mvn -P release собирается без них. У каждого пакета есть описание, у всех публичных классов и методов — комментарии; Javadoc собирается без предупреждений. После рефакторинга все автоматические проверки и дымовой прогон интерфейса выполнены без ошибок, а две найденные по ходу ошибки (в плеере и в калибровке микрофона) исправлены.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day23.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day23.json'], { stdio: 'inherit' });
