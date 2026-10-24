// VoiceLab — помощник для скриншотов отчётов: Edge через библиотеку Playwright (из пакета @playwright/cli),
// с искусственным микрофоном, вход под тестовыми пользователями и снимки фрагментов кода.
import { createRequire } from 'node:module';
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

const require = createRequire(import.meta.url);
const npmRoot = execFileSync('npm', ['root', '-g'], { shell: true }).toString().trim();
const { chromium } = require(path.join(npmRoot, '@playwright', 'cli', 'node_modules', 'playwright'));

export const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..', '..');
export const APP = 'http://localhost:8080/VoiceLab';
const SHOTS = path.join(ROOT, '.shots');
fs.mkdirSync(SHOTS, { recursive: true });

export async function start() {
    const browser = await chromium.launch({
        channel: 'msedge',
        args: ['--use-fake-ui-for-media-stream', '--use-fake-device-for-media-stream']
    });
    const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, deviceScaleFactor: 1, locale: 'ru-RU' });
    await context.grantPermissions(['microphone'], { origin: 'http://localhost:8080' });
    const page = await context.newPage();
    page.on('console', m => { if (m.type() === 'error') console.log('  [консоль]', m.text()); });
    return { browser, context, page };
}

export async function login(page, user, pass) {
    await page.goto(APP + '/login');
    await page.fill('#login', user);
    await page.fill('#password', pass);
    await Promise.all([page.waitForNavigation(), page.click('button[type=submit]')]);
}

/** Снимок всей страницы (или её видимой части) в .shots/<name>.png */
export async function shot(page, name, opts = {}) {
    const file = path.join(SHOTS, name + '.png');
    if (opts.selector) {
        // закреплённая верхняя строка иначе ложится поверх высокого блока, к которому прокручивает Playwright
        await page.addStyleTag({ content: '.topbar { position: static !important; }' }).catch(() => {});
        await page.locator(opts.selector).first().screenshot({ path: file });
    }
    else await page.screenshot({ path: file, fullPage: !!opts.full });
    console.log('  снимок', name);
    return path.relative(ROOT, file).replace(/\\/g, '/');
}

/** Снимок фрагмента кода в стиле VS Code: файл, строки from–to */
export async function code(page, name, file, from, to) {
    const html = path.join(SHOTS, name + '.html');
    execFileSync('node', [path.join(ROOT, 'tools', 'report', 'codeshot.mjs'), file, String(from), String(to), html]);
    await page.goto('http://localhost:8099/' + name + '.html');
    return shot(page, name, { selector: '#shot' });
}

/** Номер строки, где впервые встречается текст (чтобы фрагменты кода не сдвигались при правках) */
export function lineOf(file, text, from = 1) {
    const lines = fs.readFileSync(path.join(ROOT, file), 'utf8').split('\n');
    for (let i = from - 1; i < lines.length; i++) if (lines[i].includes(text)) return i + 1;
    throw new Error(`«${text}» не найдено в ${file}`);
}
