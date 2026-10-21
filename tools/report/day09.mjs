// VoiceLab — день 9 (ПР № 16): скриншоты и отчёт «отчеты/Отчет_ПР_16.docx».
//   node tools/report/day09.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs)
//   Снимки кода сделаны до дня 10: DemoPacks.java удалён на 10-й день — для пересборки возьмите его из git (коммит до «День 10»).
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const { browser, page } = await start();
const S = {};

const tree = `VOICELAB
  src/main/java/com/voicelab
    controllers
      AuthController.java *
      DashboardController.java +
      DashboardTestServlet.java +
      PackApiServlet.java +
    demo
      DemoPacks.java +
    filters
      AuthFilter.java *
  src/main/webapp
    css/style.css *
    img/icons.svg *
    js
      dashboard.js +
      main.js *
    WEB-INF
      views
        common/showcase_lobby.jspf +
        login.jsp *  register.jsp *
        dashboard.jsp +
        pack.jsp +
        home.jsp (удалён)
      web.xml *
    index.jsp *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day09.txt'), tree);
S.tree = await code(page, 'd09_tree', '.shots/tree_day09.txt', 1, tree.split('\n').length);

const DP = 'src/main/java/com/voicelab/demo/DemoPacks.java';
S.demoData = await code(page, 'd09_demo_data', DP, lineOf(DP, 'new Pack(6,'), lineOf(DP, 'new Pack(7,') - 1);
S.demoSearch = await code(page, 'd09_demo_search', DP, lineOf(DP, '* Каталог с фильтрами'), lineOf(DP, '.collect(Collectors.toList());') + 1);
const PA = 'src/main/java/com/voicelab/controllers/PackApiServlet.java';
S.query = await code(page, 'd09_query', PA, lineOf(PA, 'static final class Query'), lineOf(PA, 'static Map<String, Integer> counts') + 7);
S.apiGet = await code(page, 'd09_api_get', PA, lineOf(PA, 'protected void doGet'), lineOf(PA, '"},\\"items\\":["') + 1);
S.subscribe = await code(page, 'd09_subscribe', PA, lineOf(PA, 'protected void doPost'), lineOf(PA, '"subscribed\\":" + subscribed') + 1);
const DC = 'src/main/java/com/voicelab/controllers/DashboardController.java';
S.dash = await code(page, 'd09_dashboard_controller', DC, lineOf(DC, '@WebServlet'), lineOf(DC, 'DASHBOARD_JSP).forward'));
const DJ = 'src/main/webapp/js/dashboard.js';
S.jsLoad = await code(page, 'd09_js_load', DJ, lineOf(DJ, 'function load()'), lineOf(DJ, "grid.removeAttribute('aria-busy')") + 1);
S.jsJoin = await code(page, 'd09_js_join', DJ, lineOf(DJ, 'var join ='), lineOf(DJ, 'if (!ok) code.focus();') + 2);
S.showcaseData = await code(page, 'd09_showcase_data', DP, lineOf(DP, 'Сцена-пример для страниц входа'), lineOf(DP, 'return SHOWCASE;') + 1);
const SL = 'src/main/webapp/WEB-INF/views/common/showcase_lobby.jspf';
S.showcaseJsp = await code(page, 'd09_showcase_jsp', SL, lineOf(SL, '<div class="showcase-body">'), lineOf(SL, '</ol>') + 1);
const MJ = 'src/main/webapp/js/main.js';
S.prompterJs = await code(page, 'd09_prompter_js', MJ, lineOf(MJ, 'Суфлёр во фрагменте игры'), lineOf(MJ, '}, 2600);') + 3);
const JSP = 'src/main/webapp/WEB-INF/views/dashboard.jsp';
S.jsp = await code(page, 'd09_jsp', JSP, lineOf(JSP, '<div class="pack-grid"'), lineOf(JSP, '</c:forEach>', lineOf(JSP, '<div class="pack-grid"')) + 1);

// ---------- Приложение ----------
await page.goto(APP + '/login');
await page.waitForLoadState('networkidle');
S.loginPage = await shot(page, 'd09_login');
await page.goto(APP + '/register');
await page.waitForLoadState('networkidle');
S.registerPage = await shot(page, 'd09_register');
await page.setViewportSize({ width: 390, height: 844 });
await page.goto(APP + '/login');
await page.waitForLoadState('networkidle');
S.loginMobile = await shot(page, 'd09_login_mobile');
await page.setViewportSize({ width: 1440, height: 900 });

await login(page, 'VoiceMaster', 'user123');
await page.goto(APP + '/home');
await page.waitForLoadState('networkidle');
S.home = await shot(page, 'd09_home');

await page.fill('#catalog-q', 'sintel');
await page.waitForTimeout(900);
S.search = await shot(page, 'd09_search');

await page.fill('#catalog-q', '');
await page.selectOption('#catalog-characters', '3');
await page.selectOption('#catalog-sort', 'new');
await page.waitForTimeout(900);
S.filters = await shot(page, 'd09_filters');

await page.goto(APP + '/home');
await page.click('[data-tab="mine"]');
await page.waitForTimeout(900);
S.mine = await shot(page, 'd09_mine');

await page.click('[data-tab="dubs"]');
await page.waitForTimeout(700);
S.dubs = await shot(page, 'd09_dubs');

await page.goto(APP + '/home');
await page.fill('#join-code', 'ab0');
await page.click('[data-join] button');
await page.screenshot({ path: path.join(ROOT, '.shots', 'd09_join_bad.png'), clip: { x: 220, y: 64, width: 1220, height: 140 } });
S.joinBad = '.shots/d09_join_bad.png';
await page.fill('#join-code', 'K7PX4M');
await page.click('[data-join] button');
S.joinOk = await shot(page, 'd09_join_ok', { full: false });

await page.goto(APP + '/packs/6');
await page.waitForTimeout(2500);
S.pack = await shot(page, 'd09_pack', { full: true });
await page.click('[data-subscribe]');
await page.waitForTimeout(700);
S.subscribed = await shot(page, 'd09_subscribed', { selector: 'main.canvas > .title-row' });

await page.goto(APP + '/home');
await page.click('[data-tab="subs"]');
await page.waitForTimeout(900);
S.subs = await shot(page, 'd09_subs');
// отписаться обратно
await page.goto(APP + '/packs/6');
await page.click('[data-subscribe]');
await page.waitForTimeout(500);

await page.goto(APP + '/home');
await page.click('[data-theme-toggle]');
await page.waitForTimeout(400);
S.light = await shot(page, 'd09_light');
await page.click('[data-theme-toggle]');
await page.setViewportSize({ width: 390, height: 844 });
await page.goto(APP + '/home');
await page.waitForLoadState('networkidle');
S.mobile = await shot(page, 'd09_mobile');
await page.setViewportSize({ width: 1440, height: 900 });

await page.goto(APP + '/api/packs?q=sintel');
S.json = await shot(page, 'd09_json');

await page.goto(APP + '/test/dashboard');
S.test = await shot(page, 'd09_test', { full: true });
await browser.close();

const spec = {
    pr: 16,
    out: 'отчеты/Отчет_ПР_16.docx',
    topic: 'Автоматизированные системы.',
    goal: 'сделать главную страницу после входа точкой входа в игру: каталог паков с поиском и фильтрами без перезагрузки, вкладки «Мои паки», «Подписки» и «Мои озвучки», вход в лобби по коду и страницу пака с клипом, персонажами и репликами; показать на страницах входа и регистрации, как выглядит игра.',
    files: [
        ['DashboardController.java (новый)', 'src/main/java/com/voicelab/controllers', 'Главная /home и страница пака /packs/{id}'],
        ['PackApiServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Каталог /api/packs в JSON: поиск, фильтры, вкладки; подписка на пак'],
        ['DashboardTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/dashboard'],
        ['DemoPacks.java (новый)', 'src/main/java/com/voicelab/demo', 'Демонстрационный каталог из 8 паков (до таблиц дня 10) и сцена-пример для входа'],
        ['dashboard.jsp, pack.jsp (новые)', 'src/main/webapp/WEB-INF/views', 'Главная с каталогом; страница пака'],
        ['dashboard.js (новый)', 'src/main/webapp/js', 'Поиск и фильтры без перезагрузки, вход по коду, подписка'],
        ['showcase_lobby.jspf (новый)', 'src/main/webapp/WEB-INF/views/common', 'Пример лобби во время записи слева от форм входа и регистрации'],
        ['AuthController.java, login.jsp, register.jsp, main.js (изменены)', 'controllers, views, js', 'Сцена-пример на входе и регистрации, суфлёр с подсветкой реплик'],
        ['home.jsp (удалён)', 'src/main/webapp/WEB-INF/views', 'Временная главная дня 5 заменена на dashboard.jsp'],
        ['AuthFilter.java, web.xml (изменены)', 'filters, WEB-INF', 'Каталог и паки только после входа; /home обслуживает контроллер'],
        ['style.css, icons.svg (изменены)', 'src/main/webapp', 'Сетка карточек паков, значок лайков, оформление примера лобби']
    ],
    steps: [
        { text: 'Создал новые файлы дня 9: контроллеры главной страницы и каталога, демонстрационный каталог паков, страницы dashboard.jsp и pack.jsp и скрипт dashboard.js. Временная главная home.jsp удалена.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 9' },
        { text: 'Таблиц для паков ещё нет (они появятся на 10-й день), поэтому создал класс DemoPacks с демонстрационным каталогом: 8 паков по открытым фильмам Blender Studio (лицензия CC BY), у каждого — фрагмент ролика, персонажи и реплики с тайм-кодами.', where: 'VS Code, файл src/main/java/com/voicelab/demo/DemoPacks.java.', image: S.demoData, caption: 'DemoPacks.java — пак с репликами' },
        { text: 'Добавил в DemoPacks метод search — будущий PackDAO.search: вкладка, поиск по названию и фильму без учёта регистра, фильтр по числу персонажей и сортировка «популярные» или «новые».', where: 'VS Code, файл DemoPacks.java, метод search.', image: S.demoSearch, caption: 'Поиск и фильтры каталога' },
        { text: 'Создал сервлет PackApiServlet. Класс Query читает параметры каталога и заменяет неверные значения значениями по умолчанию; счётчики вкладок считаются с теми же поиском и фильтрами, что и список.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/PackApiServlet.java.', image: S.query, caption: 'PackApiServlet.java — параметры и счётчики вкладок' },
        { text: 'Метод doGet отдаёт каталог в JSON: паки текущей вкладки и счётчики всех вкладок. Текст экранируется через JsonUtil.', where: 'VS Code, файл PackApiServlet.java, метод doGet.', image: S.apiGet, caption: 'PackApiServlet.java — ответ каталога в JSON' },
        { text: 'Проверил ответ в браузере: поиск «sintel» находит один пак «Поиски дракона», счётчик «Все паки» равен 1.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/api/packs?q=sintel.', image: S.json, caption: 'Ответ /api/packs на поиск' },
        { text: 'Реализовал подписку на пак: POST /api/packs/{id}/subscribe подписывает или отписывает. До таблицы pack_subscriptions (день 10) подписки хранятся в сессии.', where: 'VS Code, файл PackApiServlet.java, метод doPost.', image: S.subscribe, caption: 'Подписка на пак' },
        { text: 'Создал DashboardController для адресов /home и /packs/{id}. Первая отрисовка каталога выполняется на сервере, поэтому главная работает и без JavaScript.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/DashboardController.java.', image: S.dash, caption: 'DashboardController.java' },
        { text: 'Свёрстал главную dashboard.jsp: заголовок с входом по коду и кнопкой «Создать лобби», вкладки со счётчиками, строка поиска с фильтрами и сетка карточек паков.', where: 'VS Code, файл src/main/webapp/WEB-INF/views/dashboard.jsp.', image: S.jsp, caption: 'Сетка карточек в dashboard.jsp' },
        { text: 'Открыл главную после входа: каталог из 8 паков с превью, длительностью, числом персонажей и реплик, автором и лайками; свежие паки отмечены «Новый». Кнопка «Создать лобби» недоступна и объясняет почему: лобби появятся на 13-й день.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home (пользователь VoiceMaster).', image: S.home, caption: 'Главная страница с каталогом паков' },
        { text: 'Написал скрипт dashboard.js: при вводе в поиск, смене фильтра или вкладки он запрашивает /api/packs и перерисовывает карточки без перезагрузки страницы; ответы на устаревшие запросы отбрасываются, адрес страницы обновляется.', where: 'VS Code, файл src/main/webapp/js/dashboard.js, функция load.', image: S.jsLoad, caption: 'dashboard.js — каталог без перезагрузки' },
        { text: 'Ввёл в поиск «sintel» — каталог обновился без перезагрузки, остался один пак.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home.', image: S.search, caption: 'Поиск без перезагрузки страницы' },
        { text: 'Выбрал фильтр «3 и больше» персонажей и сортировку «Сначала новые».', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home?characters=3&sort=new.', image: S.filters, caption: 'Фильтр по числу персонажей и сортировка' },
        { text: 'Открыл вкладку «Мои паки» — показаны только паки VoiceMaster.', where: 'браузер Microsoft Edge, вкладка «Мои паки».', image: S.mine, caption: 'Вкладка «Мои паки»' },
        { text: 'Вкладка «Мои озвучки» пока пуста: блок сохраняет рамку и объясняет, когда там что-то появится.', where: 'браузер Microsoft Edge, вкладка «Мои озвучки».', image: S.dubs, caption: 'Пустая вкладка «Мои озвучки»' },
        { text: 'Добавил проверку кода лобби: 6 символов, латинские буквы и цифры без похожих 0, O, 1 и I; буквы приводятся к заглавным.', where: 'VS Code, файл dashboard.js, блок «Вход по коду лобби».', image: S.jsJoin, caption: 'Проверка формата кода лобби' },
        { text: 'Ввёл неверный код «AB0» — под заголовком появилось сообщение о формате кода.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/home.', image: S.joinBad, caption: 'Неверный код лобби' },
        { text: 'Открыл страницу пака «Ты разбил мне сердце»: плеер YouTube показывает только сцену пака, справа — персонажи с цветами и числом реплик, ниже — все реплики с тайм-кодами.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/packs/6.', image: S.pack, caption: 'Страница пака' },
        { text: 'Нажал «Подписаться» — кнопка сменилась на «Вы подписаны».', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/packs/6.', image: S.subscribed, caption: 'Подписка на пак' },
        { text: 'Пак появился во вкладке «Подписки» на главной.', where: 'браузер Microsoft Edge, вкладка «Подписки».', image: S.subs, caption: 'Вкладка «Подписки»' },
        { text: 'Страницы входа и регистрации выглядели пусто: слева был только текст. Добавил в DemoPacks сцену-пример, которая не входит в каталог: фрагмент «Пингвинов Мадагаскара» с официального YouTube-канала Universal Kids, кадр в высоком качестве. Реплики Шкипера и Ковальски написаны свои, это не цитаты из фильма.', where: 'VS Code, файл src/main/java/com/voicelab/demo/DemoPacks.java, метод showcase.', image: S.showcaseData, caption: 'Сцена-пример для входа и регистрации' },
        { text: 'Создал фрагмент showcase_lobby.jspf: лобби с кодом во время записи, кадр сцены с указанием правообладателя, суфлёр с репликами (на рисунке) и игроки с аватарами и цветами. Ники игроков придуманные, тестовые пользователи в примере не показываются. AuthController передаёт сцену в оба шаблона, и фрагмент подключается и на входе, и на регистрации.', where: 'VS Code, файл src/main/webapp/WEB-INF/views/common/showcase_lobby.jspf.', image: S.showcaseJsp, caption: 'Фрагмент лобби showcase_lobby.jspf' },
        { text: 'Добавил в main.js суфлёр: реплики подсвечиваются по очереди раз в 2,6 с, как во время записи. Если в системе включено уменьшение движения, подсветка не переключается.', where: 'VS Code, файл src/main/webapp/js/main.js.', image: S.prompterJs, caption: 'Суфлёр в main.js' },
        { text: 'Открыл страницу входа: слева пример лобби, справа форма входа.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/login.', image: S.loginPage, caption: 'Страница входа с примером игры' },
        { text: 'На регистрации слева тот же пример, справа короткая форма: логин, email, пароль и повтор пароля, без выбора роли.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/register.', image: S.registerPage, caption: 'Страница регистрации с примером игры' },
        { text: 'На телефоне сначала идёт форма, а пример лобби ниже, чтобы войти можно было без прокрутки.', where: 'браузер Microsoft Edge, ширина окна 390 пикселей, адрес http://localhost:8080/VoiceLab/login.', image: S.loginMobile, caption: 'Страница входа на телефоне' },
        { text: 'Проверил главную в светлой теме.', where: 'браузер Microsoft Edge, кнопка темы в шапке.', image: S.light, caption: 'Главная в светлой теме' },
        { text: 'Проверил вид на телефоне: карточки выстраиваются в одну колонку, вкладки прокручиваются отдельно.', where: 'браузер Microsoft Edge, ширина окна 390 пикселей.', image: S.mobile, caption: 'Главная на телефоне' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверочная страница дня 9: все 21 проверка выполнена успешно, проверки дней 3–8 (95) также проходят.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/dashboard.', image: S.test, caption: 'Проверка главной страницы и каталога паков' }
    ],
    conclusion: 'В ходе работы я сделал главную страницу после входа точкой входа в игру. Каталог паков ищет по названию пака и фильма, фильтрует по числу персонажей и сортирует по популярности или новизне без перезагрузки страницы, а без JavaScript работает обычной формой. Вкладки «Мои паки», «Подписки» и «Мои озвучки» показывают число паков с учётом поиска, пустые вкладки объясняют, что в них появится. На странице пака видны сцена, персонажи и реплики с тайм-кодами, работает подписка. Страницы входа и регистрации показывают пример лобби со сценой из «Пингвинов Мадагаскара» и суфлёром. До таблиц дня 10 каталог работает на демонстрационных данных. Все 21 проверка дня 9 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day09.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day09.json'], { stdio: 'inherit' });
