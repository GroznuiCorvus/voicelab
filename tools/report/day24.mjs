// VoiceLab — день 24 (ПР № 31): скриншоты и отчёт «отчеты/Отчет_ПР_31.docx».
//   node tools/report/day24.mjs   (нужны запущенные Tomcat и tools/report/serve.mjs)
// Пояснительная записка: схемы (tools/note/diagrams.mjs), сборка записки (tools/note/make_note.mjs),
// страницы готовой записки — из её PDF (LibreOffice → pdftoppm), по две рядом.
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync, execSync } from 'node:child_process';
import { start, shot, code, lineOf, ROOT } from './shots.mjs';

const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
const norm = s => s.replace(/\s+/g, ' ').trim();

// ---------- Схемы и сама записка ----------
execFileSync('node', ['tools/note/diagrams.mjs'], { cwd: ROOT, stdio: 'ignore' });
const noteOut = execSync('node tools/note/make_note.mjs', { cwd: ROOT, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
const pdf = noteOut.match(/PDF для проверки: (.+)/)[1].trim();
const stats = noteOut.match(/страниц: (\d+), рисунков: (\d+), таблиц: (\d+), заголовков: (\d+)/).slice(1).map(Number);
const [pageCount, figCount, tabCount, headCount] = stats;

// страницы PDF — картинками и текстом
const PG = path.join(ROOT, '.shots', 'note_pages');
fs.rmSync(PG, { recursive: true, force: true });
fs.mkdirSync(PG, { recursive: true });
execFileSync('pdftoppm', ['-r', '60', '-png', pdf, path.join(PG, 'p')]);
const files = fs.readdirSync(PG).filter(f => f.endsWith('.png')).sort();
const texts = execFileSync('pdftotext', ['-enc', 'UTF-8', '-layout', pdf, '-'], { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 }).split('\f');
const intro = texts.map((t, i) => norm(t).includes('ВВЕДЕНИЕ') ? i : -1).filter(i => i >= 0).pop();
/** Номер страницы (с 1), на которой после оглавления впервые встречается текст. */
const pageOf = text => {
    for (let i = intro; i < texts.length; i++) if (norm(texts[i]).includes(text)) return i + 1;
    throw new Error('в записке нет «' + text + '»');
};

const { browser, page: A } = await start();
const S = {};
async function spread(name, nums) {
    const imgs = nums.map(n => `<figure><img src="note_pages/${files[n - 1]}"><figcaption>страница ${n}</figcaption></figure>`).join('');
    fs.writeFileSync(path.join(ROOT, '.shots', name + '.html'), `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#e6e6e6}
#shot{display:flex;gap:18px;padding:18px;width:max-content}figure{margin:0;text-align:center;font:13px Arial;color:#555}
img{display:block;border:1px solid #b5b5b5;background:#fff;margin-bottom:6px}</style><div id="shot">${imgs}</div>`);
    await A.goto('http://localhost:8099/' + name + '.html');
    await A.waitForLoadState('networkidle');
    return shot(A, name, { selector: '#shot' });
}
async function consoleShot(name, title, text) {
    fs.writeFileSync(path.join(ROOT, '.shots', name + '.html'), `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#0c0c0c}
#shot{width:1150px;padding:14px 16px;font:13px/1.45 Consolas,monospace;color:#cccccc;white-space:pre-wrap}b{color:#fff}.ok{color:#16c60c}</style>
<div id="shot"><b>${esc(title)}</b>\n${text}</div>`);
    await A.goto('http://localhost:8099/' + name + '.html');
    return shot(A, name, { selector: '#shot' });
}

// ---------- Структура ----------
const tree = `VOICELAB
  docs/note/img +
    architecture.png, er.png, bpmn_parallel.png, bpmn_roles.png
    d09_register.png … d23_doc_index.png (снимки из отчётов)
  tools/note +
    diagrams.mjs
    docx.mjs
    make_note.mjs
  tools/report/day24.mjs +
  отчеты
    Пояснительная записка VoiceLab.docx +`;
fs.writeFileSync(path.join(ROOT, '.shots', 'tree_day24.txt'), tree);
S.tree = await code(A, 'd24_tree', '.shots/tree_day24.txt', 1, tree.split('\n').length);

// ---------- Код ----------
const DG = 'tools/note/diagrams.mjs';
S.bpmnCode = await code(A, 'd24_bpmn_code', DG, lineOf(DG, "const parallel = bpmn("), lineOf(DG, "const roles = bpmn(") - 2);
const DX = 'tools/note/docx.mjs';
S.docxCode = await code(A, 'd24_docx_code', DX, lineOf(DX, '/** Рисунок с подписью'), lineOf(DX, 'return n;'));
const MN = 'tools/note/make_note.mjs';
S.contentCode = await code(A, 'd24_content_code', MN, lineOf(MN, "d.h2('Анализ аналогов');"), lineOf(MN, "], [18, 27, 27, 28]);"));
S.tocCode = await code(A, 'd24_toc_code', MN, lineOf(MN, '// первый проход'), lineOf(MN, "console.log('PDF для проверки: '"));

// ---------- Схемы ----------
// serve.mjs отдаёт только .shots — копируем схемы рядом
for (const f of ['architecture', 'er', 'bpmn_parallel', 'bpmn_roles']) fs.copyFileSync(path.join(ROOT, 'docs', 'note', 'img', f + '.png'), path.join(ROOT, '.shots', 'note_' + f + '.png'));
const pic = async (name, f) => {
    fs.writeFileSync(path.join(ROOT, '.shots', name + '.html'), `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#fff}#shot{padding:10px;width:max-content}img{display:block;max-width:1400px}</style><div id="shot"><img src="note_${f}.png"></div>`);
    await A.goto('http://localhost:8099/' + name + '.html');
    await A.waitForLoadState('networkidle');
    return shot(A, name, { selector: '#shot' });
};
S.arch = await pic('d24_arch', 'architecture');
S.er = await pic('d24_er', 'er');
S.bpmnP = await pic('d24_bpmn_parallel', 'bpmn_parallel');
S.bpmnR = await pic('d24_bpmn_roles', 'bpmn_roles');

// ---------- Сборка и страницы записки ----------
S.build = await consoleShot('d24_build', 'PS C:\\Users\\RAGHU\\voicelab> сборка пояснительной записки',
    '&gt; node tools/note/diagrams.mjs\nсхемы: architecture.png, er.png, bpmn_parallel.png, bpmn_roles.png\n\n&gt; node tools/note/make_note.mjs\n'
    + esc(noteOut.split('\n').filter(l => !l.startsWith('PDF')).join('\n').trim()).replace(/(страниц: .+)/, '<span class="ok">$1</span>'));
const toc2 = texts.findIndex(t => norm(t).includes('СОДЕРЖАНИЕ')) + 1;
S.title = await spread('d24_title', [1, toc2]);
S.analysis = await spread('d24_analysis', [pageOf('Сравнение VoiceLab с аналогами'), pageOf('Функциональные требования')]);
S.design = await spread('d24_design', [pageOf('Таблицы базы данных'), pageOf('Рисунок 3 –')]);
S.testing = await spread('d24_testing', [pageOf('Результаты автоматических проверок'), pageOf('Найденные и исправленные ошибки')]);
S.manual = await spread('d24_manual', [pageOf('РУКОВОДСТВО ПОЛЬЗОВАТЕЛЯ'), pageOf('РУКОВОДСТВО АДМИНИСТРАТОРА')]);
S.prog = await spread('d24_prog', [pageOf('keytool -genkeypair'), pageOf('СПИСОК ИСПОЛЬЗОВАННЫХ ИСТОЧНИКОВ')]);
await browser.close();
console.log('  записка:', stats.join(' / '));

const spec = {
    pr: 31,
    out: 'отчеты/Отчет_ПР_31.docx',
    topic: 'Автоматизированные системы.',
    goal: 'подготовить пояснительную записку к проекту VoiceLab: анализ предметной области и аналогов, проектирование (архитектура, база данных, схемы процессов BPMN), реализация, тестирование, руководства пользователя, администратора и программиста — с оформлением по образцу отчётов колледжа.',
    files: [
        ['diagrams.mjs (новый)', 'tools/note', 'Схемы архитектуры, ER-диаграмма базы данных, BPMN двух режимов игры (SVG → PNG)'],
        ['docx.mjs (новый)', 'tools/note', 'Разметка Word: абзацы, заголовки, списки, рисунки и таблицы с нумерацией, листинги, оглавление'],
        ['make_note.mjs (новый)', 'tools/note', 'Текст записки и сборка на титульном листе образца; номера страниц оглавления — по PDF'],
        ['architecture.png, er.png, bpmn_parallel.png, bpmn_roles.png и снимки экрана', 'docs/note/img', 'Рисунки записки'],
        ['Пояснительная записка VoiceLab.docx', 'отчеты', 'Готовая записка: ' + pageCount + ' страниц, ' + figCount + ' рисунков, ' + tabCount + ' таблиц']
    ],
    steps: [
        { text: 'Файлы дня 24. Записка собирается сценарием, как и отчёты: если что-то изменится в проекте, её можно пересобрать с новыми данными проверок и снимками.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным.', image: S.tree, caption: 'Файлы пояснительной записки' },
        { text: 'Схема архитектуры: браузер (страницы JSP, модули JavaScript, Web Audio), сервер Tomcat (фильтры, контроллеры, WebSocket, сервисы раунда, DAO) и хранилища — база MySQL и папка загрузок.', where: 'файл docs/note/img/architecture.png.', image: S.arch, caption: 'Архитектура приложения' },
        { text: 'ER-диаграмма базы данных: 20 таблиц и связи между ними. Схема рисуется по описанию таблиц, линии связей прокладываются в браузере по положению блоков.', where: 'файл docs/note/img/er.png.', image: S.er, caption: 'ER-диаграмма' },
        { text: 'Схема BPMN параллельного режима: дорожки «Ведущий», «Игроки», «Сервер». Таймеров нет: запись заканчивается, когда все записали реплики (или ведущий нажал «Завершить запись»), голосование — когда все проголосовали или ведущий подвёл итоги.', where: 'файл docs/note/img/bpmn_parallel.png.', image: S.bpmnP, caption: 'BPMN: параллельный режим' },
        { text: 'Схема BPMN режима «По ролям»: реплики идут по очереди, остальные игроки смотрят запись вместе и ставят реакции; ход передаётся кнопкой «Дальше», застрявшую реплику пропускает ведущий.', where: 'файл docs/note/img/bpmn_roles.png.', image: S.bpmnR, caption: 'BPMN: режим «По ролям»' },
        { text: 'Схема BPMN описывается данными: узел — дорожка, колонка и текст, связь — откуда, куда и подпись. Функция bpmn рисует дорожки, задачи, развилки и ортогональные стрелки.', where: 'VS Code, файл tools/note/diagrams.mjs.', image: S.bpmnCode, caption: 'Описание схемы BPMN' },
        { text: 'docx.mjs формирует разметку Word. Рисунки и таблицы нумеруются сами («Рисунок N – …» под рисунком, «Таблица N – …» над таблицей), шапка таблицы повторяется на новой странице, заголовок не отрывается от текста.', where: 'VS Code, файл tools/note/docx.mjs.', image: S.docxCode, caption: 'Рисунок с подписью' },
        { text: 'Текст записки пишется в make_note.mjs вызовами d.h1, d.h2, d.p, d.table и d.figure. Например, раздел «Анализ аналогов» сравнивает VoiceLab с Dub Together и Dub Rumble.', where: 'VS Code, файл tools/note/make_note.mjs.', image: S.contentCode, caption: 'Раздел записки в коде' },
        { text: 'Номера страниц в оглавлении: записка собирается дважды. После первой сборки LibreOffice делает PDF, pdftotext даёт текст каждой страницы, по нему находятся страницы заголовков; вторая сборка подставляет номера.', where: 'VS Code, файл tools/note/make_note.mjs.', image: S.tocCode, caption: 'Оглавление в два прохода' },
        { text: 'Сборка записки: ' + pageCount + ' страниц, ' + figCount + ' рисунков, ' + tabCount + ' таблиц, ' + headCount + ' заголовков в оглавлении; все заголовки найдены в PDF.', where: 'терминал PowerShell, папка проекта.', image: S.build, caption: 'Сборка пояснительной записки' },
        { text: 'Титульный лист взят из образца отчётов колледжа (рамка, поля, подписи), на нём — «Пояснительная записка к проекту» и название проекта. Номера страниц внизу справа, на титульном листе номера нет.', where: 'файл отчеты/Пояснительная записка VoiceLab.docx.', image: S.title, caption: 'Титульный лист и содержание' },
        { text: 'Раздел 1 «Анализ предметной области»: описание жанра, сравнение с аналогами и функциональные требования с разделением по ролям.', where: 'файл отчеты/Пояснительная записка VoiceLab.docx.', image: S.analysis, caption: 'Анализ предметной области' },
        { text: 'Раздел 2 «Проектирование»: архитектура, таблицы базы данных, ER-диаграмма, схемы BPMN и сообщения WebSocket.', where: 'файл отчеты/Пояснительная записка VoiceLab.docx.', image: S.design, caption: 'Проектирование' },
        { text: 'Раздел 4 «Тестирование»: таблица автоматических проверок (из данных /test/all), проверка безопасности, стенд синхронизации и таблица найденных ошибок (из чек-листа).', where: 'файл отчеты/Пояснительная записка VoiceLab.docx.', image: S.testing, caption: 'Тестирование' },
        { text: 'Руководства пользователя и администратора: пошаговое описание со снимками экранов — регистрация, каталог, создание пака, лобби, запись, голосование, озвучки; блокировка, жалобы, закрытие лобби, журнал.', where: 'файл отчеты/Пояснительная записка VoiceLab.docx.', image: S.manual, caption: 'Руководства пользователя и администратора' },
        { text: 'Руководство программиста: состав программ, развёртывание базы, сборка, настройки сервера, HTTPS (сертификат keytool и коннектор 8443 — микрофон в браузере доступен только на защищённых страницах). В конце — список из 15 источников.', where: 'файл отчеты/Пояснительная записка VoiceLab.docx.', image: S.prog, caption: 'Руководство программиста и источники' }
    ],
    conclusion: 'В ходе работы я подготовил пояснительную записку к проекту VoiceLab (' + pageCount + ' страниц, ' + figCount + ' рисунков, ' + tabCount + ' таблиц). Записка содержит анализ предметной области и аналогов, проектирование со схемой архитектуры, ER-диаграммой и схемами BPMN обоих режимов, описание реализации, результаты тестирования, руководства пользователя, администратора и программиста. Записка собирается сценарием на титульном листе образца колледжа: рисунки и таблицы нумеруются автоматически, номера страниц в оглавлении определяются по PDF, данные проверок берутся из результатов тестирования, поэтому записку легко обновить после изменений в проекте.'
};
fs.writeFileSync(path.join(ROOT, '.shots', 'day24.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day24.json'], { stdio: 'inherit' });
