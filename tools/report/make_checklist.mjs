// VoiceLab — чек-лист тестирования и таблица найденных ошибок (день 21): docs/checklist.xlsx
//   node tools/report/make_checklist.mjs
// Файл Excel собирается без библиотек: листы — SpreadsheetML (XML), упаковка в zip — системным tar Windows,
// как отчёты .docx (make_report.mjs). Сценарии проверены в браузере Microsoft Edge по сценариям отчётов
// tools/report/dayNN.mjs (два-три окна браузера с разными пользователями) и проверочными страницами /test/*.
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { execFileSync } from 'node:child_process';

const TAR = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe');
const root = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..', '..');
const out = path.join(root, 'docs', 'checklist.xlsx');

// ======================== Данные ========================

const CHECK_HEAD = ['№', 'Раздел', 'Сценарий', 'Шаги', 'Ожидаемый результат', 'Фактический результат', 'Статус', 'Когда и как проверено'];
const checks = [
    ['Вход и профиль', 'Регистрация и вход', 'Регистрация с кодом из письма, вход по логину и по email, выход', 'Аккаунт создан, вход в обе стороны, после выхода «Назад» не показывает закрытые страницы', 'Как ожидалось', 'Пройден', 'день 8, /test/auth и отчёт ПР 15'],
    ['Вход и профиль', 'Профиль игрока', 'Сменить аватар, цвет, описание «о себе», проверить микрофон', 'Изменения сохранены, цвет только из списка, уровень микрофона двигается', 'Как ожидалось', 'Пройден', 'день 8, /test/profile'],
    ['Паки', 'Создание пака из своего видео', 'Загрузить MP4, обрезать до 20 с, выбрать кадр, разметить реплики, опубликовать', 'Пак в каталоге, реплики на своих местах, предпросмотр с суфлёром', 'Как ожидалось', 'Пройден', 'дни 11–12, сценарии day11.mjs, day12.mjs'],
    ['Лобби', 'Вход по коду и ссылке', 'Создать лобби, войти вторым игроком по коду, гостем — зрителем', 'Оба видят друг друга сразу, гость — зритель', 'Как ожидалось', 'Пройден', 'день 13, day13.mjs, /test/lobby'],
    ['Лобби', 'Обрыв связи', 'Закрыть вкладку игрока и открыть снова в течение 60 с', 'Место сохраняется, игрок возвращается в лобби', 'Как ожидалось', 'Пройден', 'день 13, /test/lobby'],
    ['Параллельный режим', 'Запись', 'Два игрока, пак на 2 персонажа: «Начать», каждый записывает свои реплики с эффектами', 'Отсчёт 3-2-1, караоке, дубли сохраняются, запись заканчивается, когда все записали', 'Как ожидалось', 'Пройден', 'дни 14–16, day15.mjs, day16.mjs'],
    ['Параллельный режим', 'Просмотр версий', 'После записи все смотрят версии', 'Версии идут по очереди без имён, у всех одновременно (startAt от сервера)', 'Как ожидалось', 'Пройден', 'день 17, day17.mjs'],
    ['Параллельный режим', 'Голосование и итоги', 'Проголосовать (попробовать за себя), подвести итоги', 'За себя нельзя, пьедестал и очки, таблица лидеров лобби', 'Как ожидалось', 'Пройден', 'день 17, day17.mjs, /test/round'],
    ['Режим «По ролям»', 'Выбор ролей', 'Игрок берёт роль, ведущий переназначает, «Случайно»; персонажей больше, чем игроков', 'Одна роль у игрока, лишний персонаж звучит оригиналом', 'Как ожидалось', 'Пройден', 'день 18, day18.mjs, /test/roles'],
    ['Режим «По ролям»', 'Запись по очереди', 'Записать реплику, переписать, «Дальше»; ведущий пропускает реплику', 'Ход передаётся, партнёр видит запись вместе с записывающим', 'Сначала запись второго игрока зависала — исправлено (ошибка 3)', 'Пройден после исправления', 'день 18, day18.mjs'],
    ['Режим «По ролям»', 'Общий просмотр', 'Смотреть общую озвучку, ставить реакции, «Сохранить в мои озвучки»', 'Реакции всплывают у всех, озвучка во вкладке «Мои озвучки»', 'Как ожидалось', 'Пройден', 'день 18, day18.mjs'],
    ['Экспорт', 'WAV, MP3, WebM', 'На итогах сохранить файлом в трёх форматах', 'Файлы с правильными заголовками и длительностью, звук в видео совпадает с WAV', 'Сначала размер больших файлов записывался как 0 — исправлено (ошибка 4)', 'Пройден после исправления', 'день 19, day19.mjs, /test/exports'],
    ['Экспорт', '«Поделиться» и галерея', 'Получить ссылку, открыть без входа; показать в галерее, лайкнуть вторым игроком', 'Ссылка открывается без входа, озвучка в «Лучших озвучках недели»', 'Как ожидалось', 'Пройден', 'день 19, day19.mjs'],
    ['Администрирование', 'Блокировка посреди лобби', 'Заблокировать гостя, который сидит в лобби', 'Гость сразу уходит на вход, войти не может, в лобби его больше нет', 'Как ожидалось', 'Пройден', 'день 20, day20.mjs, /test/admin'],
    ['Администрирование', 'Жалоба и скрытие пака', 'Пожаловаться на пак, скрыть его в /admin, восстановить', 'Пак пропадает из каталога, автору и пожаловавшемуся — уведомления', 'Как ожидалось', 'Пройден', 'день 20, day20.mjs'],
    ['Администрирование', 'Закрытие лобби и журнал', 'Закрыть лобби в /admin, открыть журнал', 'Игроки уходят на главную, все действия в журнале', 'Как ожидалось', 'Пройден', 'день 20, day20.mjs'],
    ['Уведомления', 'Приглашение в лобби', 'Ведущий приглашает игрока по логину', 'У игрока сразу всплывающее сообщение и счётчик на колокольчике, ссылка ведёт в лобби', 'Как ожидалось', 'Пройден', 'день 20, day20.mjs'],
    ['Безопасность', 'Инъекции и XSS', 'Ввести в поля поиска, входа, названия, чата SQL и HTML', 'Ищется как текст, выводится как текст', 'Как ожидалось', 'Пройден', 'день 21, /test/security'],
    ['Безопасность', 'Подбор', '6 раз ввести неверный пароль; 11 раз неверный код лобби', 'Вход по логину закрыт на 10 минут, ввод кодов — на минуту', 'Как ожидалось', 'Пройден', 'день 21, /test/security'],
    ['Безопасность', 'Content-Security-Policy', 'Открыть главную, пак, профиль, комнаты, лобби, плеер YouTube', 'Страницы работают, в консоли нет нарушений CSP', 'Как ожидалось', 'Пройден', 'день 21, обход страниц в Edge']
].map((r, i) => [i + 1, ...r]);

const BUG_HEAD = ['№', 'Где', 'Ошибка', 'Как проявлялась', 'Исправление', 'Файл', 'Найдена', 'Статус'];
const bugs = [
    ['Главная, сообщения', 'Скрипт автоскрытия убирал и скрытые блоки .notice-success', 'Сообщения, которые должны были появиться позже, не показывались', 'Автоскрытие только видимых сообщений', 'js/main.js', 'день 15', 'Исправлена'],
    ['Просмотр версий', 'Падение при пустой версии без дублей', 'Ошибка JavaScript «AudioContext null», просмотр не начинался', 'Проверка, что звук есть, до запуска дублей', 'js/playback.js', 'день 18', 'Исправлена'],
    ['Студия «По ролям»', 'Запись второго игрока зависала', 'После передачи хода кнопка записи не заканчивала запись', 'Остановка совместного показа при начале записи (stopSegment в onRecordStart)', 'js/turns.js', 'день 18', 'Исправлена'],
    ['Экспорт', 'Размер файлов больше 1 МБ записывался как 0', 'В списке файлов «1 КБ» у WAV 3,7 МБ', 'Размер запоминается до part.delete()', 'ExportController.java', 'день 19', 'Исправлена'],
    ['Блокировка', 'Блокировка в памяти не снималась после пересоздания базы', 'Разблокированный в базе пользователь не мог войти до перезапуска Tomcat', 'При удачном входе блокировка в памяти сверяется с базой', 'AuthController.java, AccountGuard.java', 'день 20', 'Исправлена'],
    ['Загрузка файлов', '/upload принимал вид файла take и export', 'Можно было класть файлы в папки дублей и озвучек в обход проверок раунда', 'Разрешены только video, poster, audio', 'UploadServlet.java', 'день 21', 'Исправлена'],
    ['Защитные заголовки', 'Новая CSP запрещала фреймы своего сайта (frame-src без \'self\')', 'Сводная страница /test/all не могла открыть проверки во фрейме', 'В frame-src добавлен \'self\'', 'SecurityHeadersFilter.java', 'день 21', 'Исправлена'],
    ['Инструменты отчётов', 'Сброс базы из сценария портил кириллицу', 'Строки в базе превращались в «?» (PowerShell без профиля)', 'setup.sql передаётся в mysql через stdin байтами UTF-8', 'tools/report/day20.mjs', 'день 20', 'Исправлена']
].map((r, i) => [i + 1, ...r]);

// ======================== SpreadsheetML ========================

const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const colName = i => String.fromCharCode(65 + i);

function sheet(head, rows, widths) {
    const cell = (v, c, r, style) => typeof v === 'number'
        ? `<c r="${colName(c)}${r}" s="${style}"><v>${v}</v></c>`
        : `<c r="${colName(c)}${r}" s="${style}" t="inlineStr"><is><t xml:space="preserve">${esc(v)}</t></is></c>`;
    const all = [head, ...rows].map((row, ri) => `<row r="${ri + 1}">${row.map((v, ci) =>
        cell(v, ci, ri + 1, ri === 0 ? 1 : /после исправления/.test(String(v)) ? 3 : 2)).join('')}</row>`).join('');
    const cols = widths.map((w, i) => `<col min="${i + 1}" max="${i + 1}" width="${w}" customWidth="1"/>`).join('');
    return `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>
<cols>${cols}</cols><sheetData>${all}</sheetData>
<autoFilter ref="A1:${colName(head.length - 1)}${rows.length + 1}"/>
</worksheet>`;
}

const files = {
    '[Content_Types].xml': `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>`,
    '_rels/.rels': `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>`,
    'xl/workbook.xml': `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets><sheet name="Чек-лист" sheetId="1" r:id="rId1"/><sheet name="Найденные ошибки" sheetId="2" r:id="rId2"/></sheets>
<definedNames><definedName name="_xlnm._FilterDatabase" localSheetId="0" hidden="1">'Чек-лист'!$A$1:$H$${checks.length + 1}</definedName>
<definedName name="_xlnm._FilterDatabase" localSheetId="1" hidden="1">'Найденные ошибки'!$A$1:$H$${bugs.length + 1}</definedName></definedNames>
</workbook>`,
    'xl/_rels/workbook.xml.rels': `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>`,
    // стили: 0 — обычный, 1 — заголовок (жирный, серый фон), 2 — текст с переносом, 3 — «после исправления» (жёлтый фон)
    'xl/styles.xml': `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>
<fills count="4"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFE7E6E6"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFFFF2CC"/></patternFill></fill></fills>
<borders count="2"><border/><border><left style="thin"><color rgb="FFBFBFBF"/></left><right style="thin"><color rgb="FFBFBFBF"/></right><top style="thin"><color rgb="FFBFBFBF"/></top><bottom style="thin"><color rgb="FFBFBFBF"/></bottom></border></borders>
<cellStyleXfs count="1"><xf/></cellStyleXfs>
<cellXfs count="4"><xf/>
<xf fontId="1" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
<xf borderId="1" applyBorder="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>
<xf fillId="3" borderId="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf></cellXfs>
</styleSheet>`,
    'xl/worksheets/sheet1.xml': sheet(CHECK_HEAD, checks, [5, 18, 24, 42, 42, 34, 16, 28]),
    'xl/worksheets/sheet2.xml': sheet(BUG_HEAD, bugs, [5, 18, 40, 42, 42, 30, 10, 12])
};

// ======================== Упаковка ========================

const work = fs.mkdtempSync(path.join(os.tmpdir(), 'vl-xlsx-'));
for (const [name, text] of Object.entries(files)) {
    fs.mkdirSync(path.dirname(path.join(work, name)), { recursive: true });
    fs.writeFileSync(path.join(work, name), text);
}
const zip = path.join(work, '..', path.basename(work) + '.zip');
execFileSync(TAR, ['-a', '-c', '-f', zip, '-C', work, '[Content_Types].xml', '_rels', 'xl']);
fs.mkdirSync(path.dirname(out), { recursive: true });
fs.copyFileSync(zip, out);
fs.rmSync(zip);
fs.rmSync(work, { recursive: true, force: true });
console.log(`чек-лист: ${out} — сценариев ${checks.length}, ошибок ${bugs.length}`);

// Те же данные — для снимка таблицы в отчёте ПР 28 (tools/report/day21.mjs)
fs.mkdirSync(path.join(root, '.shots'), { recursive: true });
fs.writeFileSync(path.join(root, '.shots', 'checklist.json'), JSON.stringify({ checkHead: CHECK_HEAD, checks, bugHead: BUG_HEAD, bugs }, null, 1));
