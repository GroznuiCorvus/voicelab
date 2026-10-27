// VoiceLab — какие публичные классы и методы без Javadoc (день 23).
//   node tools/javadoc-check.mjs        → список «файл:строка объявление»; код выхода 1, если что-то найдено
// Не считаются: геттеры и сеттеры моделей (getX/setX/isX в одну строку), переопределения (@Override),
// конструкторы и методы внутри enum. Javadoc-сборка (mvn javadoc:javadoc) проверяет разметку комментариев,
// а этот скрипт — что они вообще есть.
import fs from 'node:fs';
import path from 'node:path';

const root = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..', 'src', 'main', 'java');
const found = [];

function walk(dir) {
    for (const f of fs.readdirSync(dir)) {
        const p = path.join(dir, f);
        if (fs.statSync(p).isDirectory()) walk(p);
        else if (f.endsWith('.java') && f !== 'package-info.java') check(p);
    }
}

function documented(lines, i) {
    let k = i - 1;
    while (k >= 0 && /^\s*@/.test(lines[k])) {          // аннотации между комментарием и объявлением
        if (/@Override/.test(lines[k])) return true;
        k--;
    }
    return k >= 0 && /\*\/\s*$/.test(lines[k]);
}

function check(file) {
    const lines = fs.readFileSync(file, 'utf8').split(/\r?\n/);
    const cls = path.basename(file, '.java');
    lines.forEach((line, i) => {
        const decl = line.match(/^\s*public\s+(?:static\s+|final\s+|abstract\s+|synchronized\s+)*(?:(class|interface|enum)\s+(\w+)|[\w<>,\[\]. ?]+\s+(\w+)\s*\()/);
        if (!decl) return;
        const name = decl[2] || decl[3];
        if (!decl[1] && name === cls) return;                                        // конструктор
        if (!decl[1] && /^(get|set|is)[A-Z]/.test(name) && /\{.*\}\s*$/.test(line)) return;   // геттер или сеттер в одну строку
        if (!decl[1] && /^\s{8,}public/.test(line) && /enum|static final class/.test(lines.slice(0, i).reverse().find(l => /^\s{4}\S/.test(l)) || '')) return;
        if (!documented(lines, i)) found.push(path.relative(root, file).replace(/\\/g, '/') + ':' + (i + 1) + '  ' + line.trim().replace(/\s*\{.*$/, ''));
    });
}

walk(root);
found.forEach(f => console.log(f));
console.log('без описания: ' + found.length);
process.exitCode = found.length ? 1 : 0;
