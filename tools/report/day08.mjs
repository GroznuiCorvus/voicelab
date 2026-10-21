// VoiceLab — день 8 (ПР № 15): скриншоты и отчёт «отчеты/Отчет_ПР_15.docx».
//   node tools/report/day08.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs)
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { start, login, shot, code, lineOf, APP, ROOT } from './shots.mjs';

const { browser, page } = await start();
const S = {};

// ---------- Структура проекта ----------
const tree = `VOICELAB
  database
    migrations
      day08_profile.sql +
    setup.sql *
  src/main/java/com/voicelab
    controllers
      AuthController.java *
      AuthTestServlet.java *
      CheckController.java +
      ProfileController.java +
      ProfileTestServlet.java +
      RoomController.java *
      UserTestServlet.java *
    dao
      UserDAO.java *
    filters
      AuthFilter.java *
    models
      Media.java *
      User.java *
    util
      JsonUtil.java +
      ProfileOptions.java +
      Validator.java *
      YouTubeUtil.java *
  src/main/webapp
    css/style.css *
    img/icons.svg +
    js
      main.js *
      mic-check.js +
      profile.js +
      theme.js +
      validation.js +
    WEB-INF
      views
        common/header.jsp *  footer.jsp *  round_steps.jspf +
        login.jsp *  register.jsp *  profile.jsp +  rooms.jsp *  room_form.jsp *
      web.xml *`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day08.txt'), tree);
S.tree = await code(page, 'd08_tree', '.shots/tree_day08.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const V = 'src/main/java/com/voicelab/util/Validator.java';
S.validator = await code(page, 'd08_validator', V, lineOf(V, 'PASSWORD_MIN = 6') , lineOf(V, 'EMAIL_TAKEN') );
const C = 'src/main/java/com/voicelab/controllers/CheckController.java';
S.check = await code(page, 'd08_check', C, lineOf(C, '@WebServlet'), lineOf(C, 'case "email"') + 7);
const J = 'src/main/webapp/js/validation.js';
S.vjs = await code(page, 'd08_validation_js', J, lineOf(J, 'function scheduleCheck'), lineOf(J, 'CHECK_DELAY_MS);', lineOf(J, 'function scheduleCheck')));
S.strengthJs = await code(page, 'd08_strength_js', J, lineOf(J, 'function strength'), lineOf(J, 'STRENGTH_TEXT ='));
const AC = 'src/main/java/com/voicelab/controllers/AuthController.java';
S.role = await code(page, 'd08_role', AC, lineOf(AC, 'private void register('), lineOf(AC, 'User.Role role = User.Role.MAIN_USER;') + 1);
const PO = 'src/main/java/com/voicelab/util/ProfileOptions.java';
S.options = await code(page, 'd08_options', PO, lineOf(PO, 'public final class'), lineOf(PO, 'COLORS = Collections'));
S.migration = await code(page, 'd08_migration', 'database/migrations/day08_profile.sql', 1, 19);
const UD = 'src/main/java/com/voicelab/dao/UserDAO.java';
S.updateProfile = await code(page, 'd08_userdao', UD, lineOf(UD, 'Профиль игрока (день 8)'), lineOf(UD, 'Профиль игрока (день 8)') + 11);
const PC = 'src/main/java/com/voicelab/controllers/ProfileController.java';
S.saveProfile = await code(page, 'd08_profilecontroller', PC, lineOf(PC, 'private void saveProfile'), lineOf(PC, 'profile?saved') + 1);
S.changePassword = await code(page, 'd08_password', PC, lineOf(PC, 'private void changePassword'), lineOf(PC, 'profile?passwordChanged') + 1);
const MC = 'src/main/webapp/js/mic-check.js';
S.micJs = await code(page, 'd08_mic_js', MC, lineOf(MC, 'function meter()'), lineOf(MC, 'raf = requestAnimationFrame(loop);') + 1);
const TJ = 'src/main/webapp/js/theme.js';
S.themeJs = await code(page, 'd08_theme_js', TJ, 1, lineOf(TJ, 'apply(stored());'));
S.css = await code(page, 'd08_css', 'src/main/webapp/css/style.css', 1, lineOf('src/main/webapp/css/style.css', '--player-tint: 24%'));
const WX = 'src/main/webapp/WEB-INF/web.xml';
S.webxml = await code(page, 'd08_webxml', WX, lineOf(WX, 'Скрипты и стили отдаются'), lineOf(WX, 'text/css;charset=UTF-8') + 1);

// ---------- Работающее приложение ----------
await page.goto(APP + '/api/check?field=username&value=VoiceMaster');
S.api = await shot(page, 'd08_api');

await page.goto(APP + '/register');
await page.fill('#username', 'ab'); await page.locator('#username').blur();
await page.fill('#email', 'actor1@'); await page.locator('#email').blur();
await page.fill('#password', 'abc'); await page.locator('#password').blur();
await page.fill('#confirm', 'abd'); await page.locator('#confirm').blur();
await page.waitForTimeout(300);
S.regErrors = await shot(page, 'd08_register_errors');

await page.goto(APP + '/register');
await page.fill('#username', 'VoiceMaster');
await page.fill('#email', 'new.actor@mail.ru');
await page.fill('#password', 'Dubbing#2026');
await page.fill('#confirm', 'Dubbing#2026');
await page.waitForTimeout(1200);
await page.locator('#confirm').blur();
S.regLive = await shot(page, 'd08_register_live');

await login(page, 'VoiceMaster', 'user123');
await page.goto(APP + '/profile');
S.profile = await shot(page, 'd08_profile');

await page.click('[data-mic-start]');
// искусственный микрофон пищит с паузами — ждём кадр, где полоса уровня заполнена
await page.waitForFunction(() => parseFloat(document.querySelector('[data-mic-level]').style.width) > 30, null, { timeout: 15000, polling: 50 });
S.mic = await shot(page, 'd08_mic', { selector: '[data-mic-check]' });

await page.click('label.option[title="Звезда"]');
await page.click('label.option[title="Мятный"]');
S.picked = await shot(page, 'd08_profile_pick', { selector: 'form section.settings-section' });
await Promise.all([page.waitForNavigation(), page.click('form button.btn-primary')]);
S.saved = await shot(page, 'd08_profile_saved');

await page.fill('#currentPassword', 'wrong12');
await page.fill('#newPassword', 'abc');
await page.fill('#confirmPassword', 'abc');
await Promise.all([page.waitForNavigation(), page.locator('[data-mic-check] ~ section form').evaluate(f => f.submit())]);
S.pwErrors = await shot(page, 'd08_password_errors', { selector: '[data-mic-check] ~ section' });

// вернуть профиль VoiceMaster как было
await page.click('label.option[title="Наушники"]');
await page.click('label.option[title="Синий"]');
await Promise.all([page.waitForNavigation(), page.click('form button.btn-primary')]);

await page.goto(APP + '/rooms');
S.rooms = await shot(page, 'd08_rooms');
await page.click('[data-theme-toggle]');
await page.waitForTimeout(300);
S.light = await shot(page, 'd08_rooms_light');
await page.click('[data-theme-toggle]');

await page.setViewportSize({ width: 390, height: 844 });
S.mobile = await shot(page, 'd08_rooms_mobile');
await page.setViewportSize({ width: 1440, height: 900 });

await page.goto(APP + '/test/profile');
S.test = await shot(page, 'd08_test', { full: true });

await browser.close();

// ---------- Отчёт ----------
const spec = {
    pr: 15,
    out: 'отчеты/Отчет_ПР_15.docx',
    topic: 'Автоматизированные системы.',
    goal: 'сделать вход и регистрацию удобными (ошибки видны сразу при вводе), упростить регистрацию (без выбора роли — каждый игрок может загружать своё видео и озвучивать), добавить профиль игрока — аватар, цвет, описание «о себе», проверку микрофона и смену пароля — и светлую тему; переделать интерфейс приложения в едином стиле.',
    files: [
        ['CheckController.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверка занятости логина и email: GET /api/check, ответ в JSON'],
        ['ProfileController.java (новый)', 'src/main/java/com/voicelab/controllers', 'Профиль игрока /profile: аватар, цвет, описание «о себе», смена пароля'],
        ['ProfileTestServlet.java (новый)', 'src/main/java/com/voicelab/controllers', 'Проверочная страница /test/profile'],
        ['ProfileOptions.java, JsonUtil.java (новые)', 'src/main/java/com/voicelab/util', '12 аватаров и 8 цветов игрока; запись JSON'],
        ['validation.js, mic-check.js, profile.js, theme.js (новые)', 'src/main/webapp/js', 'Проверка форм при вводе, проверка микрофона, предпросмотр профиля, переключение темы'],
        ['profile.jsp (новый)', 'src/main/webapp/WEB-INF/views', 'Страница профиля игрока'],
        ['icons.svg (новый)', 'src/main/webapp/img', 'Значки меню и 12 аватаров'],
        ['day08_profile.sql (новый)', 'database/migrations', 'Новые столбцы avatar и player_color в users; голосовые теги заменены описанием bio'],
        ['User.java, UserDAO.java, Validator.java (изменены)', 'models, dao, util', 'Аватар, цвет и описание игрока, общие тексты ошибок'],
        ['AuthController.java, register.jsp (изменены)', 'controllers, views', 'Регистрация без выбора роли и голосовых тегов: все новые пользователи — игроки'],
        ['AuthTestServlet.java, UserTestServlet.java (изменены)', 'src/main/java/com/voicelab/controllers', 'Проверки обновлены под регистрацию без роли и описание вместо тегов'],
        ['style.css, header.jsp, все страницы (изменены)', 'src/main/webapp', 'Новый интерфейс: боковая панель, фиолетовая палитра'],
        ['web.xml, setup.sql (изменены)', 'WEB-INF, database', 'Кодировка JS и CSS; новые столбцы и тестовые данные']
    ],
    steps: [
        { text: 'Создал новые файлы дня 8: контроллеры CheckController и ProfileController, классы ProfileOptions и JsonUtil, страницу profile.jsp, скрипты проверки форм, микрофона и темы, набор значков и скрипт миграции базы данных.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Структура проекта после дня 8' },
        { text: 'Вынес тексты ошибок в константы класса Validator, чтобы форма, сервер и проверка при вводе показывали одинаковые сообщения.', where: 'VS Code, файл src/main/java/com/voicelab/util/Validator.java.', image: S.validator, caption: 'Общие тексты ошибок в Validator.java' },
        { text: 'Создал сервлет CheckController.java по адресу /api/check: он проверяет формат логина или email и только верное значение ищет в базе данных. Ответ — JSON с признаками «верный» и «свободен».', where: 'VS Code, файл src/main/java/com/voicelab/controllers/CheckController.java.', image: S.check, caption: 'CheckController.java — проверка занятости логина и email' },
        { text: 'Проверил ответ сервиса в браузере: логин VoiceMaster занят, сервис вернул сообщение «Такой логин уже занят».', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/api/check?field=username&value=VoiceMaster.', image: S.api, caption: 'Ответ /api/check для занятого логина' },
        { text: 'Написал скрипт validation.js: он проверяет поля по тем же правилам, что и сервер, и через 0,4 с после окончания ввода спрашивает /api/check, занят ли логин или email. Устаревшие ответы отбрасываются.', where: 'VS Code, файл src/main/webapp/js/validation.js, функция scheduleCheck.', image: S.vjs, caption: 'validation.js — проверка занятости при вводе' },
        { text: 'Добавил индикатор надёжности пароля: длина, заглавные и строчные буквы, цифры и знаки дают оценку «слабый», «средний» или «надёжный».', where: 'VS Code, файл validation.js, функция strength.', image: S.strengthJs, caption: 'Оценка надёжности пароля' },
        { text: 'Проверил форму регистрации: ошибки появляются под полями сразу при вводе, без отправки формы.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/register.', image: S.regErrors, caption: 'Ошибки под полями при вводе' },
        { text: 'Ввёл занятый логин, свободный email и надёжный пароль: под логином — «Такой логин уже занят», под email — «Email свободен», индикатор показывает «Надёжный пароль».', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/register.', image: S.regLive, caption: 'Проверка занятости и надёжность пароля' },
        { text: 'Убрал из регистрации выбор роли и голосовые теги. Как в Dub Together, любой игрок может загружать своё видео, собирать из него пак, создавать лобби и озвучивать, поэтому каждый новый пользователь получает роль MAIN_USER. Параметр role из запроса сервер не читает: даже подделанный запрос с role=ADMIN создаёт обычного игрока. Роли «Гость» и «Администратор» назначает только администратор.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/AuthController.java, метод register.', image: S.role, caption: 'Регистрация без выбора роли' },
        { text: 'Создал класс ProfileOptions.java с 12 аватарами и 8 цветами игрока. Сервер принимает только значения из этих списков, поэтому их можно безопасно выводить на страницу.', where: 'VS Code, файл src/main/java/com/voicelab/util/ProfileOptions.java.', image: S.options, caption: 'ProfileOptions.java — аватары и цвета игрока' },
        { text: 'Добавил в таблицу users столбцы avatar и player_color, а голосовые теги заменил описанием «о себе» (столбец bio, до 300 символов): так игрок может рассказать о себе своими словами. Изменения внесены в setup.sql для новой базы и в скрипт миграции для уже развёрнутой (данные сохраняются, старые теги становятся текстом описания).', where: 'VS Code, файл database/migrations/day08_profile.sql.', image: S.migration, caption: 'Скрипт миграции day08_profile.sql' },
        { text: 'Добавил в UserDAO метод updateProfile для сохранения аватара, цвета и описания «о себе».', where: 'VS Code, файл src/main/java/com/voicelab/dao/UserDAO.java.', image: S.updateProfile, caption: 'UserDAO.updateProfile' },
        { text: 'Создал ProfileController.java: сохранение профиля проверяет аватар, цвет и длину описания (не больше 300 символов) и сразу обновляет пользователя в сессии, чтобы шапка показала новый аватар.', where: 'VS Code, файл src/main/java/com/voicelab/controllers/ProfileController.java, метод saveProfile.', image: S.saveProfile, caption: 'ProfileController.java — сохранение профиля' },
        { text: 'Реализовал смену пароля: нужен текущий пароль (его хэш берётся из базы), новый пароль проверяется по правилам и не должен совпадать с текущим.', where: 'VS Code, файл ProfileController.java, метод changePassword.', image: S.changePassword, caption: 'ProfileController.java — смена пароля' },
        { text: 'Открыл профиль игрока: слева показано, как игрок выглядит в списке лобби, справа — выбор аватара, цвета и поле «О себе».', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/profile (пользователь VoiceMaster).', image: S.profile, caption: 'Страница профиля игрока' },
        { text: 'Написал скрипт mic-check.js: он запрашивает доступ к микрофону, выводит список устройств и рисует уровень громкости по данным AnalyserNode; можно записать 3 секунды и прослушать.', where: 'VS Code, файл src/main/webapp/js/mic-check.js, функция meter.', image: S.micJs, caption: 'mic-check.js — индикатор уровня микрофона' },
        { text: 'Проверил микрофон в браузере: полоса уровня движется, выводится «Микрофон работает».', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/profile, раздел «Микрофон».', image: S.mic, caption: 'Проверка микрофона' },
        { text: 'Выбрал другой аватар и цвет — строка «Как вас видят в лобби» меняется сразу, ещё до сохранения.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/profile.', image: S.picked, caption: 'Предпросмотр аватара и цвета' },
        { text: 'Сохранил профиль — появилось сообщение «Профиль сохранён», новый аватар виден в боковой панели и шапке.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/profile?saved.', image: S.saved, caption: 'Профиль сохранён' },
        { text: 'Проверил смену пароля с неверными данными: неверный текущий пароль и слабый новый пароль отклоняются с понятными сообщениями.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/profile, раздел «Пароль».', image: S.pwErrors, caption: 'Ошибки при смене пароля' },
        { text: 'Переделал интерфейс в едином стиле: боковая панель с разделами, верхняя строка с путём и аватаром, тёмно-фиолетовые фоны, слои отличаются светлотой, цвет — только на данных (зелёный уровень микрофона и статусы). Оформление собрано в переменных CSS.', where: 'VS Code, файл src/main/webapp/css/style.css.', image: S.css, caption: 'Переменные темы в style.css' },
        { text: 'Список комнат в новом интерфейсе: превью видео с YouTube, вкладки по статусу, поиск и действия только для тех, у кого есть права.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/rooms (пользователь VoiceMaster).', image: S.rooms, caption: 'Список комнат в новом интерфейсе' },
        { text: 'Добавил светлую тему: скрипт theme.js подключается до отрисовки страницы, выбор хранится в браузере.', where: 'VS Code, файл src/main/webapp/js/theme.js.', image: S.themeJs, caption: 'theme.js — переключение темы' },
        { text: 'Переключил тему кнопкой в шапке — страница перешла в светлую тему.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/rooms.', image: S.light, caption: 'Светлая тема' },
        { text: 'Проверил вид на телефоне: боковая панель прячется за кнопку меню, таблица комнат становится списком.', where: 'браузер Microsoft Edge, ширина окна 390 пикселей.', image: S.mobile, caption: 'Список комнат на телефоне' },
        { text: 'При первом запуске на сервере нашёл ошибку: Tomcat отдавал скрипты без кодировки, и русские буквы в регулярном выражении validation.js читались неверно. Указал в web.xml кодировку UTF-8 для JS и CSS.', where: 'VS Code, файл src/main/webapp/WEB-INF/web.xml.', image: S.webxml, caption: 'Кодировка UTF-8 для скриптов и стилей' },
        { text: 'Собрал проект командой mvn clean package и развернул VoiceLab.war в Tomcat. Проверил день 8 на проверочной странице: все 19 проверок выполнены успешно; проверки дней 3–6 (76) также проходят. Проверки регистрации обновлены: попытка зарегистрироваться с ролью ADMIN создаёт обычного игрока, а голосовые теги при регистрации не сохраняются.', where: 'браузер Microsoft Edge, адрес http://localhost:8080/VoiceLab/test/profile.', image: S.test, caption: 'Проверка профиля и проверки форм' }
    ],
    conclusion: 'В ходе работы я сделал проверку форм при вводе: скрипт validation.js проверяет поля по тем же правилам, что и сервер, а сервлет CheckController сообщает, занят ли логин или email. Убрал из регистрации выбор роли и голосовые теги: каждый новый пользователь — игрок, который может загружать своё видео и озвучивать. Добавил профиль игрока с аватаром, цветом, описанием «о себе», проверкой микрофона и сменой пароля; значения аватара и цвета проверяются на сервере. Добавил светлую тему и переделал интерфейс приложения в едином стиле с боковой панелью и фиолетовыми фонами. При первом запуске на сервере нашёл и исправил ошибку кодировки скриптов. Все 19 проверок дня 8 и проверки предыдущих дней выполнены успешно.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day08.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day08.json'], { stdio: 'inherit' });
