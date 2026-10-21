// VoiceLab — сборка отчёта по практической работе (.docx) по образцу «Отчет_ПР_13.docx».
// Титульный лист, поля, шрифты и стили берутся из образца; содержание — из описания дня (JSON):
// {
//   "pr": 15, "out": "отчеты/Отчет_ПР_15.docx",
//   "topic": "Автоматизированные системы.", "goal": "…",
//   "files": [["Файл (новый)", "где", "назначение"], …],
//   "steps": [{"text": "Сделал…", "where": "VS Code, файл …", "image": ".shots/x.png", "caption": "…"}, …],
//   "conclusion": "В ходе работы я …"
// }
//   node tools/report/make_report.mjs <spec.json>
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { execFileSync } from 'node:child_process';

// Системный tar Windows (bsdtar): умеет zip; tar из Git Bash принимает «C:» за адрес сервера
const TAR = path.join(process.env.SystemRoot || 'C:\Windows', 'System32', 'tar.exe');
const root = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..', '..');
const spec = JSON.parse(fs.readFileSync(path.resolve(root, process.argv[2]), 'utf8'));
const template = path.join(root, 'отчеты', 'Отчет_ПР_13.docx');
const work = fs.mkdtempSync(path.join(os.tmpdir(), 'vl-report-'));
// tar в Windows не понимает кириллицу в путях — работаем через копию с латинским именем
const tmpTemplate = path.join(work, '..', path.basename(work) + '-template.docx');
fs.copyFileSync(template, tmpTemplate);
execFileSync(TAR, ['-xf', tmpTemplate, '-C', work]);
fs.rmSync(tmpTemplate);

const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const SZ = '<w:sz w:val="28"/><w:szCs w:val="28"/>';
const run = (text, extra = '') => `<w:r><w:rPr>${extra}${SZ}</w:rPr><w:t xml:space="preserve">${esc(text)}</w:t></w:r>`;

// ======================== Абзацы в оформлении образца ========================

const labeled = (label, text, spacing) =>
    `<w:p><w:pPr>${spacing}<w:jc w:val="both"/></w:pPr>${run(label, '<w:b/><w:bCs/>')}${run(':', '<w:b/><w:bCs/>')}${run(' ' + text)}</w:p>`;
const empty = '<w:p><w:pPr><w:spacing w:line="276" w:lineRule="auto"/><w:jc w:val="both"/></w:pPr></w:p>';
const step = text =>
    `<w:p><w:pPr><w:pStyle w:val="aff9"/><w:keepNext/><w:numPr><w:ilvl w:val="0"/><w:numId w:val="25"/></w:numPr><w:spacing w:before="120" w:line="276" w:lineRule="auto"/><w:contextualSpacing w:val="0"/><w:jc w:val="both"/></w:pPr>${run(text)}</w:p>`;
const where = text =>
    `<w:p><w:pPr><w:keepNext/><w:spacing w:line="276" w:lineRule="auto"/><w:ind w:left="1134"/></w:pPr>${run('Где: ' + text, '<w:i/><w:iCs/>')}</w:p>`;
const caption = (n, text) =>
    `<w:p><w:pPr><w:spacing w:after="200"/><w:jc w:val="center"/></w:pPr>${run(`Рис. ${n} ${text}`)}</w:p>`;

function pngSize(file) {
    const b = fs.readFileSync(file);
    return { w: b.readUInt32BE(16), h: b.readUInt32BE(20) };
}

const images = [];
function picture(file, title) {
    const n = images.length + 1;
    const rid = `rIdVL${n}`;
    const name = `vl_${String(n).padStart(2, '0')}.png`;
    images.push({ rid, name, src: path.resolve(root, file) });
    const { w, h } = pngSize(path.resolve(root, file));
    // Ширина как у рисунков образца: до 16 см (6096000 EMU), не больше чем 0,64 мм на пиксель; высота — до 22 см
    let cx = Math.min(6096000, Math.round(w * 6096));
    let cy = Math.round(cx * h / w);
    if (cy > 8000000) { cy = 8000000; cx = Math.round(cy * w / h); }
    return `<w:p><w:pPr><w:keepNext/><w:spacing w:before="120" w:after="60"/><w:jc w:val="center"/></w:pPr><w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="${cx}" cy="${cy}"/><wp:effectExtent t="0" r="0" b="0" l="0"/><wp:docPr id="${7000 + n}" name="${name}" descr="${esc(title)}" title="${esc(title)}"/><wp:cNvGraphicFramePr><a:graphicFrameLocks xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" noChangeAspect="1"/></wp:cNvGraphicFramePr><a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:nvPicPr><pic:cNvPr id="0" name="${name}" descr=""/><pic:cNvPicPr><a:picLocks noChangeAspect="1" noChangeArrowheads="1"/></pic:cNvPicPr></pic:nvPicPr><pic:blipFill><a:blip r:embed="${rid}" cstate="none"/><a:srcRect/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr bwMode="auto"><a:xfrm><a:off x="0" y="0"/><a:ext cx="${cx}" cy="${cy}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>`;
}

function filesTable(rows) {
    const border = '<w:tblBorders><w:top w:val="single" w:sz="4" w:space="0" w:color="000000"/><w:left w:val="single" w:sz="4" w:space="0" w:color="000000"/><w:bottom w:val="single" w:sz="4" w:space="0" w:color="000000"/><w:right w:val="single" w:sz="4" w:space="0" w:color="000000"/><w:insideH w:val="single" w:sz="4" w:space="0" w:color="000000"/><w:insideV w:val="single" w:sz="4" w:space="0" w:color="000000"/></w:tblBorders>';
    const widths = [2700, 3000, 3938];
    const cell = (text, i, bold) => `<w:tc><w:tcPr><w:tcW w:w="${widths[i]}" w:type="dxa"/></w:tcPr><w:p><w:pPr>${bold ? '<w:jc w:val="center"/>' : ''}</w:pPr><w:r><w:rPr>${bold ? '<w:b/><w:bCs/>' : ''}<w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr><w:t xml:space="preserve">${esc(text)}</w:t></w:r></w:p></w:tc>`;
    const row = (cells, bold) => `<w:tr>${cells.map((c, i) => cell(c, i, bold)).join('')}</w:tr>`;
    return `<w:p><w:pPr><w:spacing w:after="60"/></w:pPr>${run('Таблица 1 – Созданные и изменённые файлы')}</w:p>`
        + `<w:tbl><w:tblPr><w:tblW w:w="9638" w:type="dxa"/>${border}<w:tblLayout w:type="fixed"/><w:tblCellMar><w:left w:w="80" w:type="dxa"/><w:right w:w="80" w:type="dxa"/></w:tblCellMar></w:tblPr><w:tblGrid>${widths.map(w => `<w:gridCol w:w="${w}"/>`).join('')}</w:tblGrid>`
        + row(['Файл', 'Где находится', 'Назначение'], true) + rows.map(r => row(r, false)).join('') + '</w:tbl>';
}

// ======================== Сборка document.xml ========================

const docPath = path.join(work, 'word', 'document.xml');
let xml = fs.readFileSync(docPath, 'utf8');

// Титул: номер работы (в образце «1» и «3» — отдельные фрагменты)
const ti = xml.indexOf('ПРАКТИЧЕСКОЙ');
const ts = xml.lastIndexOf('<w:p ', ti), te = xml.indexOf('</w:p>', ti);
let title = xml.slice(ts, te).replace('<w:t>1</w:t>', `<w:t>${spec.pr}</w:t>`).replace('<w:t>3</w:t>', '<w:t></w:t>');
xml = xml.slice(0, ts) + title + xml.slice(te);

// Всё от абзаца «Тема» до параметров раздела заменяется новым содержанием
const start = xml.lastIndexOf('<w:p ', xml.indexOf('>Тема<'));
const sect = xml.lastIndexOf('<w:sectPr');
let body = labeled('Тема', spec.topic, '<w:spacing w:line="360" w:lineRule="exact"/>')
    + labeled('Цель занятия', spec.goal, '<w:spacing w:line="276" w:lineRule="auto"/>') + empty;
if (spec.files && spec.files.length) body += filesTable(spec.files) + empty;
body += `<w:p><w:pPr><w:keepNext/><w:spacing w:before="120" w:after="60"/></w:pPr>${run('Ход работы', '<w:b/><w:bCs/>')}</w:p>`;
let fig = 0;
for (const s of spec.steps) {
    body += step(s.text);
    if (s.where) body += where(s.where);
    if (s.image) { fig++; body += picture(s.image, s.caption) + caption(fig, s.caption); }
}
body += empty + labeled('Вывод', spec.conclusion, '<w:spacing w:line="360" w:lineRule="exact"/>');
xml = xml.slice(0, start) + body + xml.slice(sect);
fs.writeFileSync(docPath, xml);

// ======================== Картинки: старые убрать, новые добавить ========================

const relsPath = path.join(work, 'word', '_rels', 'document.xml.rels');
let rels = fs.readFileSync(relsPath, 'utf8').replace(/<Relationship [^>]*Type="[^"]*\/image"[^>]*\/>/g, '');
const media = path.join(work, 'word', 'media');
fs.rmSync(media, { recursive: true, force: true });
fs.mkdirSync(media);
for (const im of images) {
    fs.copyFileSync(im.src, path.join(media, im.name));
    rels = rels.replace('</Relationships>', `<Relationship Id="${im.rid}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/${im.name}"/></Relationships>`);
}
fs.writeFileSync(relsPath, rels);

// ======================== Упаковка ========================

const out = path.resolve(root, spec.out);
fs.rmSync(out, { force: true });
const zip = path.join(work, '..', path.basename(work) + '-out.zip'); // латинский путь для tar
const entries = fs.readdirSync(work).sort((a, b) => (a === '[Content_Types].xml' ? -1 : b === '[Content_Types].xml' ? 1 : 0));
execFileSync(TAR, ['-a', '-c', '-f', zip, '-C', work, ...entries]);
fs.copyFileSync(zip, out);
fs.rmSync(zip);
fs.rmSync(work, { recursive: true, force: true });
console.log(`отчёт: ${out} — шагов ${spec.steps.length}, рисунков ${images.length}`);
