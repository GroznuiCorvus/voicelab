// VoiceLab — день 25 (ПР № 32): подготовка к защите, скриншоты и отчёт «отчеты/Отчет_ПР_32.docx».
//   node tools/report/day25.mjs   (нужен tools/report/serve.mjs; Tomcat разработки останавливается)
// Внутри по порядку: развёртывание на чистом Tomcat с HTTPS (tools/demo/deploy_clean.mjs), демо-набор (demo_set.mjs),
// две репетиции демонстрации (rehearsal.mjs), сценарий демонстрации, презентация VoiceLab.pptx и снимки для отчёта.
// В конце Tomcat разработки запускается снова (run-dev.ps1); чистый остаётся остановленным.
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { execFileSync, execSync } from 'node:child_process';
import { start, shot, code, lineOf, ROOT } from './shots.mjs';

const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
const node = (args, opt = {}) => execFileSync('node', args, { cwd: ROOT, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024, ...opt });
const clean = out => out.split('\n').filter(l => !/DeprecationWarning|trace-deprecation/.test(l)).join('\n').trim();
const SHOTS = path.join(ROOT, '.shots');
const SOFFICE = 'C:\\Program Files\\LibreOffice\\program\\soffice.exe';

// ---------- Стенд, демо-набор, две репетиции ----------
const deployOut = clean(node(['tools/demo/deploy_clean.mjs']));
const deploy = JSON.parse(fs.readFileSync(path.join(SHOTS, 'deploy_clean.json'), 'utf8'));
const setOut = clean(node(['tools/demo/demo_set.mjs']));
const set = JSON.parse(fs.readFileSync(path.join(SHOTS, 'demo_set.json'), 'utf8'));
const reh1 = clean(node(['tools/demo/rehearsal.mjs', '1', '--shots']));
const reh2 = clean(node(['tools/demo/rehearsal.mjs', '2']));
const runs = [1, 2].map(n => JSON.parse(fs.readFileSync(path.join(SHOTS, `rehearsal_${n}.json`), 'utf8')));
const okRuns = runs.filter(r => !r.failed).length;
const log = fs.readFileSync(path.join(SHOTS, 'rehearsal_log.jsonl'), 'utf8').trim().split('\n').map(l => JSON.parse(l));
// снимок страницы просмотра готовой озвучки — пока чистый Tomcat ещё работает
const { browser: B2, page: R } = await (async () => {
    const m = await import('../demo/common.mjs');
    const b = await m.launch();
    const p = await m.player('report');
    await m.login(p, 'Viewer_01', 'guest123');
    await p.goto(m.ORIGIN + set.replay);
    await p.waitForTimeout(1500);
    await p.screenshot({ path: path.join(SHOTS, 'd25_replay.png') });
    await p.goto(m.BASE + '/');
    return { browser: b, page: p };
})();
const httpsCheck = deploy.find(x => x.title === 'Проверка').results;
await B2.close();
const scenarioOut = clean(node(['tools/demo/make_scenario.mjs']));

// ---------- Презентация ----------
const checklist = JSON.parse(fs.readFileSync(path.join(SHOTS, 'checklist.json'), 'utf8'));
const stand = JSON.parse(fs.readFileSync(path.join(SHOTS, 'day22_data.json'), 'utf8'));
const files = execSync('git ls-files src/main/java src/main/webapp/js', { cwd: ROOT, encoding: 'utf8' }).split('\n');
fs.writeFileSync(path.join(SHOTS, 'presentation_data.json'), JSON.stringify({
    days: 25, tables: 20, checks: 513, pages: 22, unit: 73,
    java: files.filter(f => f.endsWith('.java')).length, js: files.filter(f => f.endsWith('.js')).length,
    spread: String(Math.round(stand.maxSpread * 100) / 100).replace('.', ','), smoke: '13/13',
    rehearsals: okRuns + '/' + runs.length, bugs: checklist.bugs.length + 1
}, null, 1));
const npmRoot = execSync('npm root -g', { encoding: 'utf8' }).trim();
const themeJs = path.join(os.homedir(), '.claude', 'skills', 'synced');
const themeFile = fs.existsSync(themeJs) ? fs.readdirSync(themeJs).map(d => path.join(themeJs, d, 'pptx', 'scripts', 'apply_theme.js')).find(f => fs.existsSync(f)) : null;
node(['tools/demo/make_presentation.cjs'], { env: { ...process.env, NODE_PATH: npmRoot, ...(themeFile ? { PPTX_THEME_JS: themeFile } : {}) } });

// страницы PDF документов — картинками (LibreOffice → pdftoppm)
function pages(docFile, prefix, dpi) {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'vl-d25-'));
    const src = path.join(dir, 'doc' + path.extname(docFile));
    fs.copyFileSync(docFile, src);
    execFileSync(SOFFICE, ['--headless', '--convert-to', 'pdf', '--outdir', dir, src], { stdio: 'ignore' });
    const out = path.join(SHOTS, prefix);
    fs.rmSync(out, { recursive: true, force: true });
    fs.mkdirSync(out, { recursive: true });
    execFileSync('pdftoppm', ['-r', String(dpi), '-png', path.join(dir, 'doc.pdf'), path.join(out, 'p')]);
    return fs.readdirSync(out).filter(f => f.endsWith('.png')).sort().map(f => prefix + '/' + f);
}
const slides = pages(path.join(ROOT, 'отчеты', 'VoiceLab.pptx'), 'pptx_pages', 48);
const scen = pages(path.join(ROOT, 'отчеты', 'Сценарий демонстрации VoiceLab.docx'), 'scenario_pages', 60);

// ---------- Снимки ----------
const { browser, page: A } = await start();
const S = {};
async function consoleShot(name, title, text) {
    fs.writeFileSync(path.join(SHOTS, name + '.html'), `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#0c0c0c}
#shot{width:1150px;padding:14px 16px;font:13px/1.45 Consolas,monospace;color:#cccccc;white-space:pre-wrap}b{color:#fff}.ok{color:#16c60c}.bad{color:#e74856}</style>
<div id="shot"><b>${esc(title)}</b>\n${text}</div>`);
    await A.goto('http://localhost:8099/' + name + '.html');
    return shot(A, name, { selector: '#shot' });
}
const color = t => esc(t).replace(/^(\s*)✔(.*)$/gm, '$1<span class="ok">✔$2</span>').replace(/^(\s*)✘(.*)$/gm, '$1<span class="bad">✘$2</span>');
async function grid(name, imgs, cols, width) {
    fs.writeFileSync(path.join(SHOTS, name + '.html'), `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#e6e6e6}
#shot{display:grid;grid-template-columns:repeat(${cols},1fr);gap:14px;padding:14px;width:${width}px}img{width:100%;display:block;border:1px solid #b5b5b5;background:#fff}</style>
<div id="shot">${imgs.map(i => `<img src="${i}">`).join('')}</div>`);
    await A.goto('http://localhost:8099/' + name + '.html');
    await A.waitForLoadState('networkidle');
    return shot(A, name, { selector: '#shot' });
}

const tree = `VOICELAB
  tools/demo +
    common.mjs
    deploy_clean.mjs
    demo_set.mjs
    rehearsal.mjs
    make_scenario.mjs
    make_presentation.cjs
  tools/note
    docx.mjs * (сборка на титуле — общая для записки и сценария)
    make_note.mjs * (исправлен раздел «Настройки сервера»)
  tools/report/day25.mjs +
  отчеты
    VoiceLab.pptx +
    Сценарий демонстрации VoiceLab.docx +
    Пояснительная записка VoiceLab.docx *`;
fs.writeFileSync(path.join(SHOTS, 'tree_day25.txt'), tree);
S.tree = await code(A, 'd25_tree', '.shots/tree_day25.txt', 1, tree.split('\n').length);

S.deploy = await consoleShot('d25_deploy', 'PS C:\\Users\\RAGHU\\voicelab> node tools/demo/deploy_clean.mjs', color(deployOut));
const DC = 'tools/demo/deploy_clean.mjs';
S.connector = await code(A, 'd25_connector', DC, lineOf(DC, "step('Сертификат создан утилитой keytool'"), lineOf(DC, "return 'коннекторы"));
const MN = 'tools/note/make_note.mjs';
S.noteFix = await code(A, 'd25_note_fix', MN, lineOf(MN, "d.h2('Настройки сервера');"), lineOf(MN, "], [28, 44, 28]);"));
S.set = await consoleShot('d25_set', 'PS C:\\Users\\RAGHU\\voicelab> node tools/demo/demo_set.mjs', color(setOut));
const DS = 'tools/demo/demo_set.mjs';
S.setCode = await code(A, 'd25_set_code', DS, lineOf(DS, "{ author: 'DubQueen', file: ELEPHANTS, start: 158"), lineOf(DS, "{ character: 0, start: 29.2"));
S.gallery = '.shots/d25_gallery.png';
const RH = 'tools/demo/rehearsal.mjs';
S.rehCode = await code(A, 'd25_reh_code', RH, lineOf(RH, '// ---------- 4. Параллельный раунд'), lineOf(RH, "stage('Раунд «По ролям»'"));
S.reh = await consoleShot('d25_rehearsals', 'PS C:\\Users\\RAGHU\\voicelab> node tools/demo/rehearsal.mjs 1 --shots; node tools/demo/rehearsal.mjs 2', color(reh1 + '\n\n' + reh2));
S.slides = await grid('d25_slides', slides.slice(0, 6), 3, 1500);
S.slides2 = await grid('d25_slides2', slides.slice(6), 3, 1500);
S.scenario = await grid('d25_scenario', scen.slice(0, 4), 4, 1600);
await browser.close();

// Tomcat разработки — обратно. База у обоих Tomcat общая: возвращаем данные setup.sql, на которые рассчитаны
// проверки /test/*; перед защитой демо-набор создаётся заново (deploy_clean.mjs + demo_set.mjs).
node(['tools/demo/deploy_clean.mjs', '--stop']);
execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '--default-character-set=utf8mb4'],
    { input: fs.readFileSync(path.join(ROOT, 'database', 'setup.sql')), stdio: ['pipe', 'ignore', 'ignore'] });
execFileSync('powershell', ['-ExecutionPolicy', 'Bypass', '-File', path.join(ROOT, 'run-dev.ps1')], { cwd: ROOT, stdio: 'ignore' });

const sh = n => '.shots/d25_' + n + '.png';
const stg = (r, name) => r.stages.find(s => s.name === name);
const war = deploy.find(x => x.title.startsWith('Итоговая сборка')).out;
console.log('  репетиции:', runs.map(r => (r.failed || 'ok') + ' ' + r.total + ' с').join(' | '), '| журнал:', log.length, '| ' + scenarioOut.split('\n').pop());

const spec = {
    pr: 32,
    out: 'отчеты/Отчет_ПР_32.docx',
    topic: 'Автоматизированные системы.',
    goal: 'подготовить проект и выступление к защите: собрать итоговую версию и развернуть её на чистом сервере строго по своей инструкции, настроить HTTPS, подготовить демонстрационный набор данных, сценарий демонстрации и презентацию, проверить демонстрацию репетициями.',
    files: [
        ['deploy_clean.mjs (новый)', 'tools/demo', 'Развёртывание на чистом Tomcat по руководству программиста: база, сборка release, keytool, порт 8443, проверка'],
        ['demo_set.mjs, common.mjs (новые)', 'tools/demo', 'Демо-набор: 4 аккаунта, 3 пака из локальных видео, готовая озвучка в галерее'],
        ['rehearsal.mjs (новый)', 'tools/demo', 'Репетиция всего сценария демонстрации в трёх браузерах (два ПК и телефон) с замером времени'],
        ['make_scenario.mjs, make_presentation.cjs (новые)', 'tools/demo', 'Сценарий демонстрации (docx) и презентация (pptx, 12 слайдов с текстом выступления в заметках)'],
        ['docx.mjs, make_note.mjs (изменены)', 'tools/note', 'Сборка на титуле колледжа стала общей; исправлена ошибка в записке, найденная развёртыванием'],
        ['VoiceLab.pptx, Сценарий демонстрации VoiceLab.docx', 'отчеты', 'Материалы к защите']
    ],
    steps: [
        { text: 'Файлы дня 25. Вся подготовка к защите повторяется командами: стенд с нуля, демо-набор, репетиции, сценарий и презентация.', where: 'VS Code, панель «Проводник». Новые файлы выделены зелёным, изменённые — жёлтым.', image: S.tree, caption: 'Файлы подготовки к защите' },
        { text: 'Развёртывание на чистом Tomcat строго по своей инструкции (раздел 7 пояснительной записки): свежая распаковка Tomcat 9.0.123, база из setup.sql, итоговая сборка mvn -P release (' + war.split(', ').slice(1).join(', ') + '), копирование war, сертификат keytool, порт 8443 в server.xml, запуск. Проверка: приложение отвечает по HTTP и HTTPS, на HTTPS есть заголовок CSP, проверочных страниц в итоговой сборке нет (/test/all — 404).', where: 'терминал PowerShell, папка проекта.', image: S.deploy, caption: 'Развёртывание на чистом Tomcat' },
        { text: 'HTTPS нужен, потому что браузеры дают доступ к микрофону только на защищённых страницах (или на localhost) — без него с телефона играть нельзя. Сертификат создаётся утилитой keytool из JDK; в нём адреса localhost и IP ноутбука в сети, чтобы телефон открывал https://<IP>:8443/VoiceLab/. В server.xml добавляется коннектор 8443 с этим хранилищем.', where: 'VS Code, файл tools/demo/deploy_clean.mjs.', image: S.connector, caption: 'Сертификат и порт 8443' },
        { text: 'Проверка инструкции нашла в ней ошибку. Регистрация на чистом сервере написала в журнал, что не найден файл conf/voicelab-mail.properties, а в записке было сказано, что почта настраивается в conf/voicelab.properties. На самом деле файлов два: почта — voicelab-mail.properties, папка загрузок — voicelab.properties. Раздел «Настройки сервера» исправлен, записка пересобрана.', where: 'VS Code, файл tools/note/make_note.mjs.', image: S.noteFix, caption: 'Исправление в пояснительной записке' },
        { text: 'Демонстрационный набор создаётся через интерфейс, как это сделал бы человек: DubQueen регистрируется с кодом подтверждения (код берётся из журнала Tomcat — почта на стенде не настроена), VoiceMaster и DubQueen создают 3 пака из локальных видео, затем раунд на троих с эффектами, экспорт видео WebM и показ в галерее с двумя лайками. Ошибок JavaScript — 0.', where: 'терминал PowerShell.', image: S.set, caption: 'Создание демо-набора' },
        { text: 'Паки сделаны из файлов, а не из YouTube, чтобы показ не зависел от интернета: трейлер Sintel и два фрагмента Elephants Dream (Blender Foundation, лицензия CC BY). Тайм-коды реплик взяты по участкам речи, которые нашёл тот же автопоиск, что работает в редакторе пака.', where: 'VS Code, файл tools/demo/demo_set.mjs.', image: S.setCode, caption: 'Пак демо-набора' },
        { text: 'Готовая озвучка — в галерее «Лучшие озвучки недели» на главной. Она нужна на случай, если на защите не заработает микрофон.', where: 'браузер Microsoft Edge, адрес https://localhost:8443/VoiceLab/home.', image: S.gallery, caption: 'Готовая озвучка в галерее' },
        { text: 'Страница просмотра готовой озвучки: видео со сведённым звуком, автор, лайки.', where: 'браузер Microsoft Edge (Viewer_01), адрес https://localhost:8443' + set.replay + '.', image: sh('replay'), caption: 'Просмотр готовой озвучки' },
        { text: 'Репетиция повторяет весь сценарий демонстрации в трёх браузерах: два ПК и телефон (эмуляция Pixel 7). Каждый этап засекается; любая ошибка или ошибка JavaScript на странице — сбой. После прогона аккаунт, пак и лобби репетиции удаляются, демо-набор не меняется.', where: 'VS Code, файл tools/demo/rehearsal.mjs.', image: S.rehCode, caption: 'Сценарий репетиции' },
        { text: 'Две репетиции на только что развёрнутом стенде: ' + runs.map((r, i) => `${i + 1}-я — ${r.failed ? 'сбой' : 'без сбоев'}, ${r.total} с`).join('; ') + '. Всего за подготовку сценарий прогонялся ' + log.length + ' раз; три сбоя были при отладке (два — ошибки самого скрипта, один — истечение ожидания конца записи, который больше не повторился; в скрипт добавлен вывод состояния игроков при сбое).', where: 'терминал PowerShell.', image: S.reh, caption: 'Результаты репетиций' },
        { text: 'Этап 1: регистрация с кодом из письма — новый игрок сразу попадает на главную.', where: 'браузер 1 (ПК), адрес https://localhost:8443/VoiceLab/home?registered.', image: sh('registered'), caption: 'Регистрация с кодом' },
        { text: 'Этап 2: новый игрок создал пак из своего видео и опубликовал его.', where: 'браузер 1, страница пака.', image: sh('pack'), caption: 'Пак из своего видео' },
        { text: 'Этап 3: лобби на троих; DubQueen вошла с телефона — страница лобби в мобильной вёрстке.', where: 'браузер 3 (телефон Pixel 7), адрес https://localhost:8443/VoiceLab/lobby/<код>.', image: sh('lobby_phone'), caption: 'Лобби на телефоне' },
        { text: 'Этап 4: параллельный раунд — все записали реплики с разными эффектами, посмотрели версии и проголосовали; итоги и таблица лидеров лобби (' + stg(runs[0], 'Параллельный раунд с голосованием').detail.replace(/^раунд \d+: /, '') + ').', where: 'браузер 1, студия в фазе итогов.', image: sh('results1'), caption: 'Итоги параллельного раунда' },
        { text: 'Этап 5: «Следующий раунд» вернул всех в лобби; ведущий включил режим «По ролям», VoiceMaster взял Синтел, Стража при начале получил ведущий, третий игрок — зритель. Реплики записаны по очереди с передачей хода кнопкой «Дальше».', where: 'браузер 1, лобби, блок ролей.', image: sh('roles'), caption: 'Роли в режиме «По ролям»' },
        { text: 'Этап 6: «Завершить игру» → итоги → экспорт MP3: ' + stg(runs[0], 'Экспорт MP3').detail + '.', where: 'браузер 1, страница /results/<раунд>, блок экспорта.', image: sh('export'), caption: 'Экспорт озвучки' },
        { text: 'Этап 7: администратор находит нового игрока и блокирует его на 1 день с причиной.', where: 'браузер 4 (Admin_Yuhnik), вкладка «Пользователи», окно блокировки.', image: sh('admin_dialog'), caption: 'Блокировка игрока' },
        { text: 'Игрок заблокирован; в браузере нового игрока страница сразу ушла на вход с сообщением о блокировке (уведомление по WebSocket).', where: 'браузер 4, вкладка «Пользователи».', image: sh('admin'), caption: 'Игрок заблокирован' },
        { text: 'Презентация VoiceLab.pptx — 12 слайдов в цветах приложения: идея и аналоги, цель и итоги в числах, ход игры, два режима, архитектура, база данных. Текст выступления на 7–10 минут — в заметках к слайдам.', where: 'файл отчеты/VoiceLab.pptx, слайды 1–6.', image: S.slides, caption: 'Презентация, слайды 1–6' },
        { text: 'Слайды 7–12: база данных, звук и синхронизация, безопасность, тестирование, демонстрация с запасным вариантом, итоги.', where: 'файл отчеты/VoiceLab.pptx, слайды 7–12.', image: S.slides2, caption: 'Презентация, слайды 7–12' },
        { text: 'Сценарий демонстрации: подготовка стенда (два ноутбука и телефон в одной сети, сертификат, микрофон), аккаунты и паки, шаги показа со временем по репетициям, запасные варианты, результаты репетиций, план выступления по слайдам и ответы на 11 вероятных вопросов комиссии.', where: 'файл отчеты/Сценарий демонстрации VoiceLab.docx.', image: S.scenario, caption: 'Сценарий демонстрации' }
    ],
    conclusion: 'В ходе работы я подготовил проект к защите. Итоговая сборка VoiceLab.war без проверочных страниц развёрнута на чистом Tomcat строго по руководству программиста, с HTTPS на порту 8443 (сертификат keytool) — это нужно для микрофона на телефоне. Проверка инструкции нашла в ней ошибку в именах файлов настроек, она исправлена. Подготовлен демонстрационный набор: 4 аккаунта, 3 пака из локальных видео и готовая озвучка в галерее на случай проблем с микрофоном. Сценарий демонстрации прогоняется скриптом в трёх браузерах (два ПК и телефон); две итоговые репетиции прошли ' + (okRuns === 2 ? 'без сбоев' : 'со сбоями') + '. Подготовлены презентация на 12 слайдов с текстом выступления и сценарий демонстрации с ответами на вероятные вопросы комиссии.'
};
fs.writeFileSync(path.join(SHOTS, 'day25.json'), JSON.stringify(spec, null, 2));
execFileSync('node', [path.join(ROOT, 'tools', 'report', 'make_report.mjs'), '.shots/day25.json'], { stdio: 'inherit' });
