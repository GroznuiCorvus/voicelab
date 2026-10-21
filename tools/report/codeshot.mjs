// VoiceLab — «скриншот» фрагмента кода в стиле тёмной темы VS Code для отчётов.
// Делает HTML-страницу с вкладкой файла, путём, номерами строк и подсветкой; снимок делает shots.mjs.
//   node tools/report/codeshot.mjs <файл> <первая строка> <последняя строка> <out.html>
import fs from 'node:fs';
import path from 'node:path';

const [file, fromArg, toArg, out] = process.argv.slice(2);
const root = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..', '..');
const lines = fs.readFileSync(path.resolve(root, file), 'utf8').replace(/\r/g, '').split('\n');
const from = Math.max(1, parseInt(fromArg, 10));
const to = Math.min(lines.length, parseInt(toArg, 10));
const ext = path.extname(file).slice(1);

const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

const KEYWORDS = {
    java: 'package import public private protected static final class interface enum extends implements new return if else for while switch case default break continue try catch finally throw throws this super void int long boolean double char byte short null true false instanceof',
    js: 'var let const function return if else for while switch case default break continue try catch finally throw new this typeof null true false undefined',
    css: '',
    jsp: '', jspf: '', xml: '', sql: 'CREATE TABLE ALTER ADD COLUMN INSERT INTO VALUES SELECT FROM WHERE UPDATE SET DELETE PRIMARY KEY FOREIGN REFERENCES NOT NULL DEFAULT UNIQUE ON CASCADE INT VARCHAR CHAR TEXT DATETIME ENUM AFTER USE'
};

// Простая подсветка: комментарии, строки, ключевые слова, типы, числа, аннотации, теги разметки
function highlight(line) {
    if (ext === 'txt') {
        // Дерево проекта: новые файлы зелёным, изменённые — жёлтым (пометки « +» и « *» в конце строки)
        if (line.endsWith(' +')) return `<span class="new">${esc(line.slice(0, -2))}</span>`;
        if (line.endsWith(' *')) return `<span class="mod">${esc(line.slice(0, -2))}</span>`;
        return esc(line);
    }
    if (ext === 'jsp' || ext === 'jspf' || ext === 'xml' || ext === 'html') {
        // Один проход по строке: каждый кусок экранируется отдельно, чтобы вставленные <span> не попадали под следующие правила
        const mre = /(<%--.*?--%>|<!--.*?-->|<%--.*$|^.*--%>)|(<\/?)([\w:.-]+)|([\w:-]+)(?==["'])|("[^"]*"|'[^']*')|(\$\{[^}]*\})|([\s\S])/g;
        let html = '';
        let m;
        while ((m = mre.exec(line)) !== null) {
            const [all, com, open, tag, attr, str, el] = m;
            if (com) html += `<span class="c">${esc(com)}</span>`;
            else if (tag) html += `${esc(open)}<span class="t">${esc(tag)}</span>`;
            else if (attr) html += `<span class="a">${esc(attr)}</span>`;
            else if (str) html += `<span class="s">${esc(str).replace(/(\$\{[^}]*\})/g, '<span class="e">$1</span>')}</span>`;
            else if (el) html += `<span class="e">${esc(el)}</span>`;
            else html += esc(all);
        }
        return html;
    }
    const kw = new Set((KEYWORDS[ext] || KEYWORDS.java).split(' ').filter(Boolean));
    const re = /(\/\/.*$|\/\*.*?\*\/|^\s*\*.*$|^\s*\/\*.*$|--.*$)|("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*')|(@\w+)|(\b\d[\d_.]*\b)|(\b[A-Za-z_]\w*\b)|([^\w"'@\/-]+|.)/g;
    let html = '';
    let m;
    while ((m = re.exec(line)) !== null) {
        const [all, com, str, ann, num, word] = m;
        if (com && (ext !== 'css' || !com.startsWith('//')) && (ext === 'sql' || !com.startsWith('--'))) html += `<span class="c">${esc(all)}</span>`;
        else if (str) html += `<span class="s">${esc(str)}</span>`;
        else if (ann) html += `<span class="n">${esc(ann)}</span>`;
        else if (num) html += `<span class="d">${esc(num)}</span>`;
        else if (word && kw.has(ext === 'sql' ? word.toUpperCase() : word)) html += `<span class="k">${esc(word)}</span>`;
        else if (word && /^[A-Z][a-z]/.test(word) && ext !== 'css') html += `<span class="ty">${esc(word)}</span>`;
        else if (word && ext === 'css' && /^--/.test(all)) html += `<span class="a">${esc(word)}</span>`;
        else html += esc(all);
    }
    return html;
}

const width = String(to).length;
const body = lines.slice(from - 1, to).map((l, i) =>
    `<div class="l"><span class="no">${String(from + i).padStart(width, ' ')}</span><span class="src">${highlight(l) || ' '}</span></div>`).join('');
const crumbs = file.replace(/\\/g, '/').split('/').map(esc).join(' <span class="sep">›</span> ');

fs.writeFileSync(out, `<!DOCTYPE html><html><head><meta charset="UTF-8"><style>
body{margin:0;background:#1e1e1e;font-family:Consolas,'Courier New',monospace}
#shot{display:inline-block;min-width:1000px;background:#1e1e1e;color:#d4d4d4;padding-bottom:14px}
.tab{display:inline-block;background:#1e1e1e;color:#fff;font:13px 'Segoe UI',sans-serif;padding:9px 18px;border-top:1px solid #0078d4}
.bar{background:#252526}
.crumbs{color:#a9a9a9;font:12px 'Segoe UI',sans-serif;padding:6px 18px 10px}
.sep{color:#6b6b6b}
.l{white-space:pre;font-size:14px;line-height:21px;padding-right:24px}
.no{display:inline-block;color:#858585;text-align:right;padding:0 22px 0 18px;min-width:${width}ch}
.c{color:#6a9955}.s{color:#ce9178}.k{color:#569cd6}.ty{color:#4ec9b0}.d{color:#b5cea8}.n{color:#dcdcaa}
.t{color:#569cd6}.a{color:#9cdcfe}.e{color:#dcdcaa}.new{color:#73c991}.mod{color:#e2c08d}
</style></head><body><div id="shot"><div class="bar"><span class="tab">${esc(path.basename(file))}</span></div>
<div class="crumbs">${crumbs}</div>${body}</div></body></html>`);
console.log('codeshot:', out);
