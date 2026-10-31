// VoiceLab — презентация к защите (день 25): «отчеты/VoiceLab.pptx», 12 слайдов, выступление 7–10 минут.
//   node tools/demo/make_presentation.cjs      (pptxgenjs: npm install -g pptxgenjs)
// Цвета — из приложения: тёмно-фиолетовый фон, зелёный #c6f24e только на данных. Текст выступления — в заметках слайдов.
// Картинки — схемы и снимки из docs/note/img (пояснительная записка) и .shots (сценарии дня 25).
const fs = require('fs');
const path = require('path');
const { execSync } = require('child_process');
const globalRoot = execSync('npm root -g').toString().trim();
module.paths.push(globalRoot);
const pptxgen = require('pptxgenjs');

const ROOT = path.resolve(__dirname, '..', '..');
const OUT = path.join(ROOT, 'отчеты', 'VoiceLab.pptx');
const IMG = f => path.join(ROOT, 'docs', 'note', 'img', f + '.png');
const SHOT = f => path.join(ROOT, '.shots', f + '.png');
const data = JSON.parse(fs.readFileSync(path.join(ROOT, '.shots', 'presentation_data.json'), 'utf8'));

// ===== ТЕМА =====
const THEME = {
    name: 'VoiceLab',
    headFontFace: 'Arial',
    bodyFontFace: 'Arial',
    colors: {
        dk1: '150D29', lt1: 'FFFFFF', dk2: '21163A', lt2: 'C0B7DA',
        accent1: 'C6F24E', accent2: '352654', accent3: '5B9DFF', accent4: 'FF6FB1', accent5: 'FFD23F', accent6: '5EE6A8',
        hlink: 'C6F24E', folHlink: 'A094C0'
    }
};
const BG = '150D29', CARD = '21163A', RAISED = '352654', TEXT = 'FFFFFF', MUTED = 'C0B7DA', ACCENT = 'C6F24E', INK = '0B0F00';

const pres = new pptxgen();
pres.layout = 'LAYOUT_WIDE';            // 13,33 × 7,5 дюйма
pres.author = 'Н.И. Юхник';
pres.title = 'VoiceLab — браузерная игра для совместной переозвучки видео';
pres.theme = { headFontFace: THEME.headFontFace, bodyFontFace: THEME.bodyFontFace };

// ===== МАКЕТЫ =====
pres.defineSlideMaster({
    title: 'VL_TITLE',
    background: { color: BG },
    objects: [
        { placeholder: { options: { name: 'title', type: 'title', x: 0.7, y: 1.5, w: 7.2, h: 1.2, fontSize: 44, bold: true, color: TEXT, align: 'left', valign: 'bottom', margin: 0 }, text: '' } },
        { placeholder: { options: { name: 'body', type: 'body', x: 0.7, y: 2.9, w: 7.0, h: 1.0, fontSize: 20, color: MUTED, align: 'left', valign: 'top', margin: 0 }, text: '' } }
    ]
});
pres.defineSlideMaster({
    title: 'VL_CONTENT',
    background: { color: BG },
    margin: [0.5, 0.6, 0.5, 0.6],
    objects: [
        { placeholder: { options: { name: 'title', type: 'title', x: 0.6, y: 0.4, w: 12.1, h: 0.8, fontSize: 32, bold: true, color: TEXT, valign: 'middle', margin: 0 }, text: '' } },
        { text: { text: 'VoiceLab · защита проекта', options: { x: 0.6, y: 7.0, w: 6, h: 0.3, fontSize: 10, color: '8F84B0', margin: 0 } } }
    ],
    slideNumber: { x: 12.2, y: 7.0, w: 0.5, h: 0.3, fontSize: 10, color: '8F84B0', align: 'right' }
});

// ===== ПОМОЩНИКИ =====
function pngSize(file) { const b = fs.readFileSync(file); return { w: b.readUInt32BE(16), h: b.readUInt32BE(20) }; }
/** Картинка, вписанная в прямоугольник (по центру), с тонкой рамкой. */
function picture(slide, file, x, y, w, h, name) {
    const s = pngSize(file);
    let iw = w, ih = w * s.h / s.w;
    if (ih > h) { ih = h; iw = h * s.w / s.h; }
    const ix = x + (w - iw) / 2, iy = y + (h - ih) / 2;
    slide.addImage({ path: file, x: ix, y: iy, w: iw, h: ih, objectName: name, altText: name });
    slide.addShape(pres.shapes.RECTANGLE, { x: ix, y: iy, w: iw, h: ih, fill: { type: 'none' }, line: { color: RAISED, width: 0.75 }, objectName: name + ' — рамка' });
}
function card(slide, x, y, w, h, name) {
    slide.addShape(pres.shapes.ROUNDED_RECTANGLE, { x, y, w, h, rectRadius: 0.12, fill: { color: CARD }, line: { color: RAISED, width: 0.75 }, objectName: name });
}
function text(slide, t, opt) { slide.addText(t, { isTextBox: true, margin: 0, color: TEXT, fontSize: 16, valign: 'top', ...opt }); }
function stat(slide, x, y, w, value, label, name) {
    card(slide, x, y, w, 1.55, name);
    text(slide, value, { x: x + 0.3, y: y + 0.22, w: w - 0.6, h: 0.75, fontSize: 40, bold: true, color: ACCENT, objectName: name + ' — число' });
    text(slide, label, { x: x + 0.3, y: y + 0.98, w: w - 0.6, h: 0.45, fontSize: 13, color: MUTED, objectName: name + ' — подпись' });
}
function bullets(slide, items, opt) {
    slide.addText(items.map((t, i) => ({ text: t, options: { bullet: { indent: 18 }, breakLine: i < items.length - 1 } })),
        { isTextBox: true, margin: 0, color: TEXT, fontSize: 16, valign: 'top', paraSpaceAfter: 8, ...opt });
}
const content = (section, title) => { const s = pres.addSlide({ masterName: 'VL_CONTENT', sectionTitle: section }); s.addText(title, { placeholder: 'title' }); return s; };

// ===== 1. Титул =====
pres.addSection({ title: 'Вступление' });
let s = pres.addSlide({ masterName: 'VL_TITLE', sectionTitle: 'Вступление' });
s.addText('VoiceLab', { placeholder: 'title' });
s.addText('Браузерная игра-вечеринка для совместной переозвучки видео', { placeholder: 'body' });
text(s, 'Н.И. Юхник, группа ПО-2408\nРуководитель: Е.Н. Кот\nМинский колледж предпринимательства, 2026', { x: 0.7, y: 5.4, w: 6.5, h: 1.1, fontSize: 14, color: MUTED, objectName: 'Автор' });
picture(s, SHOT('d25_gallery'), 8.3, 1.7, 4.5, 2.3, 'Готовая озвучка в галерее');
picture(s, IMG('d18_reactions'), 8.3, 4.2, 4.5, 2.6, 'Совместный просмотр с реакциями');
s.addNotes('Здравствуйте. Мой проект — VoiceLab, браузерная игра для компании: игроки вместе переозвучивают сцены из фильмов своими голосами, смотрят, что получилось, и голосуют за лучшую версию. Расскажу, зачем она нужна, как устроена, как я её проверял, и покажу вживую.');

// ===== 2. Идея и аналоги =====
s = content('Вступление', 'Идея: переозвучка как игра для компании');
const cols = [
    ['Dub Together', 'Steam, ПК', 'Нужна установка и покупка; сцены — из мастерской Steam'],
    ['Dub Rumble', 'Steam, ПК (2026)', 'Один микрофон по очереди или онлайн; без своих сцен в игре'],
    ['VoiceLab', 'Браузер: ПК и телефон', 'Вход по коду лобби, свои сцены из своего видео, экспорт WAV/MP3/WebM']
];
cols.forEach(([name, where, what], i) => {
    const x = 0.6 + i * 4.1, mine = i === 2;
    card(s, x, 1.6, 3.8, 3.6, 'Аналог ' + name);
    text(s, name, { x: x + 0.3, y: 1.85, w: 3.2, h: 0.5, fontSize: 22, bold: true, color: mine ? ACCENT : TEXT, objectName: name + ' — название' });
    text(s, where, { x: x + 0.3, y: 2.45, w: 3.2, h: 0.4, fontSize: 14, color: MUTED, objectName: name + ' — платформа' });
    text(s, what, { x: x + 0.3, y: 3.05, w: 3.2, h: 1.9, fontSize: 16, objectName: name + ' — особенности' });
});
text(s, 'Из Dub Together взяты оба режима, эффекты голоса и режим стримера; отличие VoiceLab — ничего не нужно устанавливать.', { x: 0.6, y: 5.6, w: 12.1, h: 0.8, fontSize: 16, color: MUTED, objectName: 'Вывод' });
s.addNotes('Ближайшие аналоги — Dub Together и Dub Rumble. Обе игры для ПК через Steam: нужно купить и установить. VoiceLab работает в браузере, в том числе на телефоне: друзья заходят по шестизначному коду лобби. Сцену можно сделать из своего видео прямо в приложении, а результат — скачать.');

// ===== 3. Цель и итоги в числах =====
s = content('Вступление', 'Цель и что получилось');
text(s, 'Цель: сделать веб-приложение, в котором несколько человек по сети озвучивают одну сцену, смотрят версии и выбирают лучшую.', { x: 0.6, y: 1.5, w: 12.1, h: 0.8, fontSize: 18, objectName: 'Цель' });
const nums = [[String(data.days), 'дней практики, по отчёту на каждый'], [String(data.tables), 'таблиц в базе MySQL'], [String(data.checks), 'автоматических проверок, 0 ошибок'], [String(data.java + data.js), 'файлов Java и JavaScript']];
nums.forEach(([v, l], i) => stat(s, 0.6 + i * 3.08, 2.6, 2.85, v, l, 'Показатель ' + (i + 1)));
bullets(s, ['Java 17: сервлеты, JSP, WebSocket; Tomcat 9; MySQL 8', 'Звук — Web Audio API в браузере: запись, 6 эффектов, сведение и экспорт', 'Без фреймворков: обычный CSS и JavaScript'], { x: 0.6, y: 4.6, w: 12.1, h: 1.8 });
s.addNotes('Цель — приложение, в котором несколько человек по сети озвучивают одну сцену. Работа шла 25 дней по плану, каждый день — с отчётом. Сервер на Java-сервлетах и WebSocket, база MySQL из 20 таблиц, весь звук обрабатывается в браузере. Автоматических проверок — 439, все проходят.');

// ===== 4. Как проходит игра =====
pres.addSection({ title: 'Как устроено' });
s = content('Как устроено', 'Как проходит игра');
const steps = [['1', 'Пак', 'видео до 2 мин и реплики персонажей'], ['2', 'Лобби', 'код из 6 символов, до 8 игроков'], ['3', 'Запись', 'суфлёр, отсчёт 3-2-1, эффекты'], ['4', 'Просмотр', 'версии без имён, голосование'], ['5', 'Итоги', 'очки, экспорт, галерея']];
steps.forEach(([n, h, d], i) => {
    const x = 0.6 + i * 2.48;
    card(s, x, 1.5, 2.25, 2.0, 'Шаг ' + n);
    s.addShape(pres.shapes.OVAL, { x: x + 0.25, y: 1.72, w: 0.5, h: 0.5, fill: { color: ACCENT }, line: { color: ACCENT }, objectName: 'Шаг ' + n + ' — номер' });
    text(s, n, { x: x + 0.25, y: 1.72, w: 0.5, h: 0.5, fontSize: 16, bold: true, color: INK, align: 'center', valign: 'middle', objectName: 'Шаг ' + n + ' — цифра' });
    text(s, h, { x: x + 0.9, y: 1.75, w: 1.25, h: 0.45, fontSize: 18, bold: true, objectName: 'Шаг ' + n + ' — название' });
    text(s, d, { x: x + 0.25, y: 2.45, w: 1.85, h: 0.95, fontSize: 13, color: MUTED, objectName: 'Шаг ' + n + ' — описание' });
});
picture(s, IMG('d12_marked'), 0.6, 3.8, 3.9, 2.9, 'Редактор пака');
picture(s, IMG('d15_recording'), 4.75, 3.8, 3.9, 2.9, 'Студия записи');
picture(s, IMG('d17_results'), 8.85, 3.8, 3.9, 2.9, 'Итоги раунда');
s.addNotes('Игра идёт так. Сначала нужен пак — фрагмент видео до двух минут с размеченными репликами; его можно сделать из своего файла или ролика YouTube, VK Видео или Rutube, а фильм найти на Кинопоиске. Ведущий открывает лобби, остальные входят по коду. В студии каждый записывает реплики под суфлёр с отсчётом, может наложить эффект. Потом все вместе смотрят версии без имён авторов и голосуют. В конце — очки, и озвучку можно скачать или показать в галерее.');

// ===== 5. Два режима =====
s = content('Как устроено', 'Два режима игры');
[['Параллельный', 'Каждый озвучивает всю сцену сам. Запись заканчивается, когда записали все; затем просмотр версий и голосование: 3, 2 и 1 очко, +1 за все реплики.', 'bpmn_parallel'],
    ['«По ролям»', 'Игроки разбирают персонажей. Реплики идут по очереди, остальные смотрят запись вместе и ставят реакции. Ход передаётся кнопкой «Дальше».', 'bpmn_roles']].forEach(([h, d, img], i) => {
    const y = 1.5 + i * 2.75;
    text(s, h, { x: 0.6, y, w: 4.2, h: 0.5, fontSize: 22, bold: true, color: ACCENT, objectName: 'Режим ' + (i + 1) + ' — название' });
    text(s, d, { x: 0.6, y: y + 0.6, w: 4.2, h: 1.9, fontSize: 15, objectName: 'Режим ' + (i + 1) + ' — описание' });
    picture(s, IMG(img), 5.1, y, 7.6, 2.5, 'Схема BPMN: ' + h);
});
s.addNotes('Режимов два, как в Dub Together. В параллельном каждый озвучивает всю сцену, затем версии показываются по очереди и все голосуют. Таймеров нет: запись заканчивается, когда записали все, а зависшего игрока ведущий может исключить. В режиме «По ролям» у каждого свой персонаж, реплики идут по порядку диалога, и все остальные сразу слышат записанное. Порядок фаз ведёт сервер — схемы BPMN на слайде.');

// ===== 6. Архитектура =====
s = content('Как устроено', 'Архитектура');
picture(s, IMG('architecture'), 0.6, 1.4, 7.6, 5.3, 'Схема архитектуры');
bullets(s, ['Сервер ведёт раунд: фазы, очередь, очки — клиенту нельзя доверять', 'WebSocket рассылает состояние лобби и раунда каждому игроку', 'Звук обрабатывается в браузере, сервер хранит дубли и файлы', 'Доступ к базе — только через DAO и PreparedStatement'], { x: 8.6, y: 1.5, w: 4.1, h: 5.2, fontSize: 16 });
s.addNotes('Архитектура трёхзвенная. В браузере — страницы JSP и модули JavaScript, звук обрабатывается через Web Audio. На сервере фильтры проверяют вход и права, контроллеры отвечают на запросы, а состояние лобби и раунда держится в памяти и рассылается по WebSocket. Все решения — кто записал, сколько очков — принимает сервер. Данные лежат в MySQL, видео и дубли — в папке загрузок.');

// ===== 7. База данных =====
s = content('Как устроено', 'База данных');
picture(s, IMG('er'), 0.6, 1.4, 8.2, 5.3, 'ER-диаграмма');
stat(s, 9.2, 1.5, 3.5, String(data.tables), 'таблиц: пользователи, паки, раунды, дубли, голоса, экспорт, журнал', 'Таблиц');
bullets(s, ['Изменения схемы — скриптами миграций по дням', 'Пароли — PBKDF2 с солью', 'Удаление пака убирает и его файлы'], { x: 9.2, y: 3.4, w: 3.5, h: 3.2, fontSize: 15 });
s.addNotes('База voicelab_db состоит из двадцати таблиц. Основные — паки с персонажами и репликами, лобби, раунды, дубли игроков, голоса и экспорт. Каждое изменение схемы сопровождается скриптом миграции. Пароли хранятся только в виде хэша PBKDF2 с солью.');

// ===== 8. Звук и синхронизация =====
pres.addSection({ title: 'Качество' });
s = content('Качество', 'Звук и синхронизация');
stat(s, 0.6, 1.5, 3.8, '6', 'эффектов голоса; меняются без перезаписи', 'Эффекты');
stat(s, 4.75, 1.5, 3.8, data.spread + ' с', 'наибольшее расхождение видео у 4 окон, включая телефон на 3G', 'Расхождение');
stat(s, 8.9, 1.5, 3.8, '3', 'формата экспорта: WAV, MP3, видео WebM', 'Экспорт');
bullets(s, ['Дубль хранится без обработки, эффект накладывается при прослушивании и сведении — тем же кодом', 'Задержка микрофона калибруется хлопком и вычитается из каждого дубля', 'Часы клиента сверяются с сервером: 5 запросов, медиана; видео подстраивается раз в секунду'], { x: 0.6, y: 3.5, w: 6.4, h: 3.2, fontSize: 15 });
picture(s, IMG('d22_grid'), 7.3, 3.5, 5.4, 3.2, 'Стенд синхронизации');
s.addNotes('Самое сложное в проекте — звук и синхронизация. Дубль хранится чистым, эффект накладывается при воспроизведении, поэтому его можно сменить без перезаписи. Задержку микрофона игрок калибрует хлопком. Чтобы у всех видео шло одновременно, браузер сверяет часы с сервером и раз в секунду подстраивает видео. На стенде из четырёх окон, включая телефон на медленной сети, расхождение не превысило 0,27 секунды.');

// ===== 9. Безопасность =====
s = content('Качество', 'Безопасность');
[['Права на сервере', 'каждый запрос проверяет роль и владельца'], ['SQL-инъекции', 'только PreparedStatement'], ['XSS', 'вывод через c:out и textContent, заголовок CSP'], ['Подбор', '5 неудачных входов за 10 минут, коды лобби'], ['Загрузка файлов', 'проверка сигнатуры, размер, вид файла'], ['HTTPS', 'сертификат keytool, порт 8443 — микрофон на других устройствах']]
    .forEach(([h, d], i) => {
        const x = 0.6 + (i % 3) * 4.1, y = 1.5 + Math.floor(i / 3) * 2.6;
        card(s, x, y, 3.8, 2.3, 'Защита: ' + h);
        text(s, h, { x: x + 0.3, y: y + 0.3, w: 3.2, h: 0.5, fontSize: 20, bold: true, color: ACCENT, objectName: h + ' — название' });
        text(s, d, { x: x + 0.3, y: y + 0.95, w: 3.2, h: 1.1, fontSize: 15, objectName: h + ' — описание' });
    });
s.addNotes('Безопасность проверялась отдельной страницей из тридцати проверок: SQL-инъекции, XSS, права ролей, загрузка файлов, подбор пароля и кода лобби, защитные заголовки, WebSocket. Все права проверяет сервер. Для игры с телефона нужен HTTPS — браузер иначе не даёт доступ к микрофону; сертификат создаётся утилитой keytool.');

// ===== 10. Тестирование =====
s = content('Качество', 'Тестирование');
stat(s, 0.6, 1.5, 3.8, String(data.checks), 'автоматических проверок на ' + data.pages + ' страницах /test, 0 ошибок', 'Проверок');
stat(s, 4.75, 1.5, 3.8, String(data.unit), 'модульных тестов JUnit, GitHub Actions запускает их при каждом push', 'Модульные тесты');
stat(s, 8.9, 1.5, 3.8, data.rehearsals, 'репетиций демонстрации без сбоев', 'Репетиции');
bullets(s, ['Чек-лист сценариев игры и таблица найденных ошибок (' + data.bugs + ' исправлено)', 'Дымовой прогон интерфейса в браузере: ' + data.smoke + ' сценариев', 'Стенд синхронизации: Edge, Firefox, окно со спешащими часами, телефон на 3G', 'Итоговая сборка развёрнута на чистом Tomcat строго по руководству программиста'], { x: 0.6, y: 3.5, w: 6.4, h: 3.2, fontSize: 15 });
picture(s, IMG('d23_all'), 7.3, 3.5, 5.4, 3.2, 'Все проверки');
s.addNotes('Каждый день у проекта была своя проверочная страница, сводная страница запускает все: 513 проверок без ошибок. Логику без сервера и базы — разбор ссылок, пароли, очки, нарезку речи, субтитры, значки — проверяют 73 модульных теста JUnit; GitHub Actions выполняет их при каждой отправке кода вместе с итоговой сборкой и Javadoc. Интерфейс проверяется дымовым прогоном в настоящем браузере. Перед защитой я развернул итоговую сборку на чистом Tomcat строго по своей инструкции — это нашло ошибку в самой инструкции, её исправил, — и прогнал сценарий демонстрации несколько раз без сбоев.');

// ===== 11. Демонстрация =====
pres.addSection({ title: 'Итоги' });
s = content('Итоги', 'Демонстрация');
const demo = ['Регистрация с кодом из письма', 'Создание пака из своего видео', 'Лобби на троих: два ноутбука и телефон', 'Параллельный раунд с голосованием', 'Режим «По ролям» с реакциями', 'Экспорт озвучки', 'Админ-панель: блокировка игрока'];
demo.forEach((t, i) => {
    const y = 1.45 + i * 0.72;
    s.addShape(pres.shapes.OVAL, { x: 0.6, y, w: 0.48, h: 0.48, fill: { color: i < 7 ? RAISED : CARD }, line: { color: ACCENT, width: 1 }, objectName: 'Этап ' + (i + 1) + ' — номер' });
    text(s, String(i + 1), { x: 0.6, y, w: 0.48, h: 0.48, fontSize: 14, bold: true, color: ACCENT, align: 'center', valign: 'middle', objectName: 'Этап ' + (i + 1) + ' — цифра' });
    text(s, t, { x: 1.3, y: y + 0.04, w: 5.6, h: 0.42, fontSize: 17, valign: 'middle', objectName: 'Этап ' + (i + 1) });
});
picture(s, SHOT('d25_lobby_phone'), 7.4, 1.4, 2.3, 5.2, 'Лобби на телефоне');
card(s, 10.0, 1.4, 2.7, 5.2, 'Запасной вариант');
text(s, 'Если подведёт микрофон', { x: 10.25, y: 1.65, w: 2.25, h: 0.8, fontSize: 16, bold: true, color: ACCENT, objectName: 'Запасной вариант — заголовок' });
text(s, 'Готовая озвучка уже в галерее, 3 пака из локальных файлов работают без интернета.', { x: 10.25, y: 2.55, w: 2.25, h: 3.8, fontSize: 15, objectName: 'Запасной вариант — текст' });
s.addNotes('Теперь покажу всё вживую, примерно за пять минут: регистрация с кодом, создание пака, лобби на троих — два ноутбука и телефон, параллельный раунд с голосованием, режим по ролям, экспорт и админ-панель. Если на защите не заработает микрофон, в галерее уже есть готовая озвучка, а паки сделаны из локальных файлов и работают без интернета.');

// ===== 12. Итоги =====
s = pres.addSlide({ masterName: 'VL_TITLE', sectionTitle: 'Итоги' });
s.addText('Итоги', { placeholder: 'title' });
s.addText('Игра работает в браузере на ПК и телефоне, по сети, без установки', { placeholder: 'body' });
bullets(s, ['Сделано всё по плану дней 7–25, а после плана — VK Видео, Rutube, поиск на Кинопоиске, статистика со значками, субтитры и расшифровка речи', 'Проверено: 513 проверок, 73 теста JUnit на GitHub Actions, стенд синхронизации, репетиции на чистом сервере', 'Дальше: публичный сервер с почтой, больше эффектов, мобильная запись в фоне'],
    { x: 0.7, y: 4.2, w: 7.2, h: 2.4, fontSize: 16, color: TEXT });
card(s, 8.3, 4.2, 4.4, 1.9, 'Спасибо — карточка');
text(s, 'Спасибо за внимание', { x: 8.6, y: 4.5, w: 4.5, h: 0.6, fontSize: 24, bold: true, color: ACCENT, objectName: 'Спасибо' });
text(s, 'Готов ответить на вопросы', { x: 8.6, y: 5.2, w: 4.5, h: 0.5, fontSize: 16, color: MUTED, objectName: 'Вопросы' });
s.addNotes('В итоге сделано всё, что было в плане: создание паков, лобби, два режима игры, эффекты, голосование, экспорт и администрирование. Приложение проверено автоматически, на стенде синхронизации и на чистом сервере. Развивать дальше можно публичным сервером с настоящей почтой и новыми эффектами. Спасибо за внимание, готов ответить на вопросы.');

(async () => {
    await pres.writeFile({ fileName: OUT });
    // цвета темы в файле (палитра PowerPoint) — скриптом apply_theme.js навыка pptx, если путь к нему задан
    if (process.env.PPTX_THEME_JS) await require(process.env.PPTX_THEME_JS).applyTheme(OUT, THEME);
    console.log('презентация: ' + OUT + ', слайдов: 12');
})();
