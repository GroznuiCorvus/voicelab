// VoiceLab — запись файла Excel (.xlsx) без библиотек (дни 21–22): чек-лист и отчёт о синхронизации.
//   writeXlsx(out, [{ name, head: [...], rows: [[...]], widths: [...] }, ...])
// Листы — SpreadsheetML (XML), упаковка в zip — системным tar Windows, как отчёты .docx (make_report.mjs).
// Числа пишутся числами (их можно считать формулами Excel), остальное — текстом. Строка заголовка закреплена,
// на ней автофильтр; ячейка с текстом «после исправления» или «превышено» подсвечивается жёлтым.
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { execFileSync } from 'node:child_process';

const TAR = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe');
const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const colName = i => (i >= 26 ? String.fromCharCode(64 + Math.floor(i / 26)) : '') + String.fromCharCode(65 + (i % 26));
const MARK = /после исправления|превышено/;

function sheetXml(s) {
    const cell = (v, c, r, style) => typeof v === 'number' && isFinite(v)
        ? `<c r="${colName(c)}${r}" s="${style}"><v>${v}</v></c>`
        : `<c r="${colName(c)}${r}" s="${style}" t="inlineStr"><is><t xml:space="preserve">${esc(v == null ? '' : v)}</t></is></c>`;
    const all = [s.head, ...s.rows].map((row, ri) => `<row r="${ri + 1}">${row.map((v, ci) =>
        cell(v, ci, ri + 1, ri === 0 ? 1 : MARK.test(String(v)) ? 3 : 2)).join('')}</row>`).join('');
    const cols = s.widths.map((w, i) => `<col min="${i + 1}" max="${i + 1}" width="${w}" customWidth="1"/>`).join('');
    return `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>
<cols>${cols}</cols><sheetData>${all}</sheetData>
<autoFilter ref="A1:${colName(s.head.length - 1)}${s.rows.length + 1}"/>
</worksheet>`;
}

export function writeXlsx(out, sheets) {
    const files = {
        '[Content_Types].xml': `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
${sheets.map((s, i) => `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`).join('\n')}
<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>`,
        '_rels/.rels': `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>`,
        'xl/workbook.xml': `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets>${sheets.map((s, i) => `<sheet name="${esc(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`).join('')}</sheets>
<definedNames>${sheets.map((s, i) => `<definedName name="_xlnm._FilterDatabase" localSheetId="${i}" hidden="1">'${esc(s.name)}'!$A$1:$${colName(s.head.length - 1)}$${s.rows.length + 1}</definedName>`).join('')}</definedNames>
</workbook>`,
        'xl/_rels/workbook.xml.rels': `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
${sheets.map((s, i) => `<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`).join('\n')}
<Relationship Id="rId${sheets.length + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>`,
        // стили: 0 — обычный, 1 — заголовок (жирный, серый фон), 2 — текст с переносом, 3 — подсветка (жёлтый фон)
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
</styleSheet>`
    };
    sheets.forEach((s, i) => { files[`xl/worksheets/sheet${i + 1}.xml`] = sheetXml(s); });

    const work = fs.mkdtempSync(path.join(os.tmpdir(), 'vl-xlsx-'));
    for (const [name, text] of Object.entries(files)) {
        fs.mkdirSync(path.dirname(path.join(work, name)), { recursive: true });
        fs.writeFileSync(path.join(work, name), text);
    }
    const zip = path.join(work, '..', path.basename(work) + '.zip');   // латинский путь для tar
    execFileSync(TAR, ['-a', '-c', '-f', zip, '-C', work, '[Content_Types].xml', '_rels', 'xl']);
    fs.mkdirSync(path.dirname(out), { recursive: true });
    fs.copyFileSync(zip, out);
    fs.rmSync(zip);
    fs.rmSync(work, { recursive: true, force: true });
}

/** Таблица листа как HTML в стиле Excel — для снимка в отчёте (Excel на компьютере не нужен). */
export function sheetHtml(sheets, active) {
    const s = sheets[active];
    const table = `<table><tr>${s.head.map(x => `<th>${esc(x)}</th>`).join('')}</tr>${s.rows.map(r => `<tr>${r.map(c =>
        `<td${MARK.test(String(c)) ? ' class=y' : ''}>${esc(c == null ? '' : c)}</td>`).join('')}</tr>`).join('')}</table>`;
    const tabs = sheets.map((x, i) => i === active ? `<b>${esc(x.name)}</b>` : esc(x.name)).join(' &nbsp; ');
    return `<!doctype html><meta charset="utf-8"><style>body{margin:0;background:#fff;font:12px Calibri,Segoe UI,sans-serif}#shot{padding:10px;width:1500px}
.tabs{margin-top:6px;color:#333}.tabs b{border-bottom:2px solid #217346;padding:2px 8px}table{border-collapse:collapse;width:100%}
th{background:#e7e6e6;font-weight:700;text-align:left}th,td{border:1px solid #bfbfbf;padding:3px 5px;vertical-align:top}td.y{background:#fff2cc}</style>
<div id="shot">${table}<div class="tabs">${tabs}</div></div>`;
}
