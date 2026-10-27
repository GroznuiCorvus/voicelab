// VoiceLab — разметка WordprocessingML для пояснительной записки (день 24): абзацы, заголовки, списки, рисунки,
// таблицы, листинги и оглавление. Оформление: Times New Roman 14 пт, полуторный интервал, абзацный отступ 1,25 см,
// поля и титульный лист — из образца отчётов колледжа (отчеты/Отчет_ПР_13.docx).
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { execFileSync } from 'node:child_process';

const FONT = '<w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:cs="Times New Roman" w:eastAsia="Times New Roman"/>';
export const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const sz = n => `<w:sz w:val="${n}"/><w:szCs w:val="${n}"/>`;

/** Фрагмент текста; **жирный** внутри строки размечается звёздочками. */
export function runs(text, { size = 28, bold = false, italic = false, font = FONT } = {}) {
    return String(text).split(/(\*\*[^*]+\*\*)/).filter(Boolean).map(part => {
        const b = bold || /^\*\*.*\*\*$/.test(part);
        const t = part.replace(/^\*\*(.*)\*\*$/, '$1');
        return `<w:r><w:rPr>${font}${b ? '<w:b/><w:bCs/>' : ''}${italic ? '<w:i/><w:iCs/>' : ''}${sz(size)}</w:rPr><w:t xml:space="preserve">${esc(t)}</w:t></w:r>`;
    }).join('');
}

const pPr = ({ align = 'both', first = 709, left = 0, before = 0, after = 0, line = 360, keepNext = false, pageBreak = false, outline = null, keepLines = false } = {}) =>
    `<w:pPr>${keepNext ? '<w:keepNext/>' : ''}${keepLines ? '<w:keepLines/>' : ''}${pageBreak ? '<w:pageBreakBefore/>' : ''}`
    + `<w:spacing w:before="${before}" w:after="${after}" w:line="${line}" w:lineRule="auto"/>`
    + `<w:ind w:left="${left}" w:firstLine="${first}"/><w:jc w:val="${align}"/>${outline != null ? `<w:outlineLvl w:val="${outline}"/>` : ''}</w:pPr>`;

export class Doc {
    constructor(root) {
        this.root = root;
        this.parts = [];
        this.images = [];
        this.fig = 0;
        this.tab = 0;
        this.headings = [];      // { level, text } — для оглавления
        this.h1n = 0;
        this.h2n = 0;
    }

    p(text, opt = {}) { this.parts.push(`<w:p>${pPr(opt)}${runs(text, opt)}</w:p>`); return this; }

    /** Заголовок раздела: с новой страницы, по центру, прописными. numbered=false — «ВВЕДЕНИЕ», «ЗАКЛЮЧЕНИЕ». */
    h1(text, numbered = true) {
        const t = numbered ? `${++this.h1n} ${text.toUpperCase()}` : text.toUpperCase();
        this.h2n = 0;
        this.headings.push({ level: 1, text: t });
        this.parts.push(`<w:p>${pPr({ align: 'center', first: 0, after: 240, pageBreak: true, outline: 0, keepNext: true })}${runs(t, { bold: true })}</w:p>`);
        return this;
    }

    h2(text) {
        const t = `${this.h1n}.${++this.h2n} ${text}`;
        this.headings.push({ level: 2, text: t });
        this.parts.push(`<w:p>${pPr({ align: 'left', before: 240, after: 120, outline: 1, keepNext: true, keepLines: true })}${runs(t, { bold: true })}</w:p>`);
        return this;
    }

    /** Перечисление с тире (по ГОСТ 2.105): каждый пункт — отдельный абзац. */
    list(items) {
        for (const it of items) this.parts.push(`<w:p>${pPr({})}${runs('– ' + it)}</w:p>`);
        return this;
    }

    /** Рисунок с подписью «Рисунок N – …» под ним; ширина до 16,5 см, высота до 21 см. */
    figure(file, caption, maxWidthCm = 16.5) {
        const n = ++this.fig;
        const src = path.resolve(this.root, file);
        const b = fs.readFileSync(src);
        const w = b.readUInt32BE(16), h = b.readUInt32BE(20);
        let cx = Math.round(maxWidthCm * 360000);
        let cy = Math.round(cx * h / w);
        const maxH = 21 * 360000;
        if (cy > maxH) { cy = maxH; cx = Math.round(cy * w / h); }
        const rid = `rIdNote${n}`, name = `note_${String(n).padStart(2, '0')}.png`;
        this.images.push({ rid, name, src });
        this.parts.push(`<w:p>${pPr({ align: 'center', first: 0, before: 120, after: 60, line: 240, keepNext: true })}<w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="${cx}" cy="${cy}"/><wp:effectExtent t="0" r="0" b="0" l="0"/><wp:docPr id="${9000 + n}" name="${name}" descr="${esc(caption)}"/><wp:cNvGraphicFramePr><a:graphicFrameLocks xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" noChangeAspect="1"/></wp:cNvGraphicFramePr><a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:nvPicPr><pic:cNvPr id="0" name="${name}"/><pic:cNvPicPr><a:picLocks noChangeAspect="1"/></pic:cNvPicPr></pic:nvPicPr><pic:blipFill><a:blip r:embed="${rid}"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="${cx}" cy="${cy}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:ln w="6350"><a:solidFill><a:srgbClr val="BFBFBF"/></a:solidFill></a:ln></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>`);
        this.parts.push(`<w:p>${pPr({ align: 'center', first: 0, after: 200, line: 276 })}${runs(`Рисунок ${n} – ${caption}`)}</w:p>`);
        return n;
    }

    /** Номер следующего рисунка — для ссылок в тексте до самого рисунка. */
    nextFig() { return this.fig + 1; }
    nextTab() { return this.tab + 1; }

    /** Таблица с подписью «Таблица N – …» над ней; шрифт 12 пт, шапка повторяется на каждой странице. */
    table(caption, head, rows, widths) {
        const n = ++this.tab;
        const total = 9638;
        const sum = widths.reduce((a, b) => a + b, 0);
        const W = widths.map(w => Math.round(w * total / sum));
        const border = '<w:tblBorders>' + ['top', 'left', 'bottom', 'right', 'insideH', 'insideV'].map(s => `<w:${s} w:val="single" w:sz="4" w:space="0" w:color="000000"/>`).join('') + '</w:tblBorders>';
        const cell = (text, i, header) => `<w:tc><w:tcPr><w:tcW w:w="${W[i]}" w:type="dxa"/>${header ? '<w:shd w:val="clear" w:color="auto" w:fill="F2F2F2"/>' : ''}</w:tcPr>`
            + String(text).split('\n').map(line => `<w:p>${pPr({ align: header ? 'center' : 'left', first: 0, line: 240 })}${runs(line, { size: 24, bold: header })}</w:p>`).join('') + '</w:tc>';
        const row = (cells, header) => `<w:tr>${header ? '<w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>' : '<w:trPr><w:cantSplit/></w:trPr>'}${cells.map((c, i) => cell(c, i, header)).join('')}</w:tr>`;
        this.parts.push(`<w:p>${pPr({ align: 'left', first: 0, before: 120, after: 60, keepNext: true })}${runs(`Таблица ${n} – ${caption}`)}</w:p>`);
        this.parts.push(`<w:tbl><w:tblPr><w:tblW w:w="${total}" w:type="dxa"/>${border}<w:tblLayout w:type="fixed"/><w:tblCellMar><w:left w:w="80" w:type="dxa"/><w:right w:w="80" w:type="dxa"/></w:tblCellMar></w:tblPr><w:tblGrid>${W.map(w => `<w:gridCol w:w="${w}"/>`).join('')}</w:tblGrid>`
            + row(head, true) + rows.map(r => row(r, false)).join('') + '</w:tbl>');
        this.parts.push(`<w:p>${pPr({ line: 240, after: 120 })}</w:p>`);
        return n;
    }

    /** Листинг или команды: Courier New 10 пт, одинарный интервал, серый фон. */
    code(lines) {
        const shade = '<w:shd w:val="clear" w:color="auto" w:fill="F2F2F2"/>';
        for (const [i, line] of lines.entries()) {
            this.parts.push(`<w:p><w:pPr>${i < lines.length - 1 ? '<w:keepNext/>' : ''}<w:spacing w:before="0" w:after="${i === lines.length - 1 ? 160 : 0}" w:line="240" w:lineRule="auto"/><w:ind w:left="567" w:firstLine="0"/>${shade}</w:pPr>`
                + runs(line || ' ', { size: 20, font: '<w:rFonts w:ascii="Courier New" w:hAnsi="Courier New" w:cs="Courier New"/>' }) + '</w:p>');
        }
        return this;
    }

    /** Оглавление: заголовки с номерами страниц (pages — карта «заголовок → страница» после первой вёрстки). */
    toc(pages = {}) {
        const out = [`<w:p>${pPr({ align: 'center', first: 0, after: 240, pageBreak: true })}${runs('СОДЕРЖАНИЕ', { bold: true })}</w:p>`];
        for (const h of this.headings) {
            const left = h.level === 1 ? 0 : 425;
            out.push(`<w:p><w:pPr><w:tabs><w:tab w:val="right" w:leader="dot" w:pos="9638"/></w:tabs><w:spacing w:before="0" w:after="0" w:line="360" w:lineRule="auto"/><w:ind w:left="${left}" w:right="567" w:hanging="0"/><w:jc w:val="left"/></w:pPr>`
                + runs(h.text) + `<w:r><w:rPr>${FONT}${sz(28)}</w:rPr><w:tab/><w:t>${pages[h.text] || '0'}</w:t></w:r></w:p>`);
        }
        return out.join('');
    }

    body() { return this.parts.join(''); }
}

/** Подвал с номером страницы справа (на титульном листе номера нет — w:titlePg). */
export const FOOTER = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:p><w:pPr><w:jc w:val="right"/></w:pPr><w:r><w:rPr>${FONT}${sz(24)}</w:rPr><w:fldChar w:fldCharType="begin"/></w:r><w:r><w:rPr>${FONT}${sz(24)}</w:rPr><w:instrText xml:space="preserve"> PAGE </w:instrText></w:r><w:r><w:rPr>${FONT}${sz(24)}</w:rPr><w:fldChar w:fldCharType="separate"/></w:r><w:r><w:rPr>${FONT}${sz(24)}</w:rPr><w:t>2</w:t></w:r><w:r><w:rPr>${FONT}${sz(24)}</w:rPr><w:fldChar w:fldCharType="end"/></w:r></w:p></w:ftr>`;

// ======================== Сборка документа ========================
const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..', '..');
const TAR = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe');

/**
 * Документ на титульном листе образца колледжа (отчеты/Отчет_ПР_13.docx): вид документа (heading) вместо
 * «ОТЧЕТ ПО ПРАКТИЧЕСКОЙ РАБОТЕ», «к проекту по учебному предмету …», название проекта; затем оглавление (toc)
 * и разделы d. Номер страницы — в подвале, кроме титульного листа.
 */
export function assemble(d, out, { heading = 'ПОЯСНИТЕЛЬНАЯ ЗАПИСКА', toc = true } = {}) {
    const work = fs.mkdtempSync(path.join(os.tmpdir(), 'vl-note-'));
    const tmpl = path.join(work, '..', path.basename(work) + '-t.docx');
    fs.copyFileSync(path.join(ROOT, 'отчеты', 'Отчет_ПР_13.docx'), tmpl);
    execFileSync(TAR, ['-xf', tmpl, '-C', work]);
    fs.rmSync(tmpl);

    const docPath = path.join(work, 'word', 'document.xml');
    let xml = fs.readFileSync(docPath, 'utf8');
    // титул: «ПОЯСНИТЕЛЬНАЯ ЗАПИСКА к проекту по учебному предмету …» и название проекта
    const ti = xml.indexOf('ПРАКТИЧЕСКОЙ');
    const ts = xml.lastIndexOf('<w:p ', ti), te = xml.indexOf('</w:p>', ti);
    const title = xml.slice(ts, te).replace('<w:t xml:space="preserve">ОТЧЕТ ПО </w:t>', '<w:t>' + heading + '</w:t>')
        .replace('<w:t>ПРАКТИЧЕСКОЙ</w:t>', '<w:t></w:t>').replace('<w:t xml:space="preserve"> РАБОТЕ</w:t>', '<w:t></w:t>')
        .replace('<w:t xml:space="preserve"> </w:t>', '<w:t></w:t>').replace('<w:t xml:space="preserve">№ </w:t>', '<w:t></w:t>')
        .replace('<w:t>1</w:t>', '<w:t></w:t>').replace('<w:t>3</w:t>', '<w:t></w:t>');
    xml = xml.slice(0, ts) + title + xml.slice(te);
    xml = xml.replace('<w:t>п</w:t>', '<w:t>к проекту п</w:t>');
    const subj = xml.indexOf('</w:p>', xml.indexOf('Технология разработки программного обеспечения')) + 6;
    xml = xml.slice(0, subj) + '<w:p><w:pPr><w:spacing w:before="240" w:line="360" w:lineRule="auto"/><w:jc w:val="center"/></w:pPr>'
        + '<w:r><w:rPr><w:b/><w:sz w:val="28"/><w:szCs w:val="28"/></w:rPr><w:t>«VoiceLab — браузерная игра для совместной переозвучки видео»</w:t></w:r></w:p>' + xml.slice(subj);
    // строка с названием проекта не должна выталкивать год на вторую страницу: убираем две пустые строки шаблона ниже
    for (let k = 0, at = subj; k < 2; k++) {
        const re = /<w:p [^>]*>(?:(?!<\/w:p>)[\s\S])*?<\/w:p>/g;
        re.lastIndex = xml.indexOf('</w:p>', at + 10) + 6;
        let m;
        while ((m = re.exec(xml)) && /<w:t[ >]/.test(m[0])) { /* абзац с текстом — дальше */ }
        if (!m || m.index - at > 3000 || /w:drawing/.test(m[0])) break;     // только пустые строки сразу под названием
        xml = xml.slice(0, m.index) + xml.slice(m.index + m[0].length);
        at = m.index - 10;
    }

    // тело: от «Тема» до параметров раздела — оглавление и разделы
    const start = xml.lastIndexOf('<w:p ', xml.indexOf('>Тема<'));
    const sect = xml.lastIndexOf('<w:sectPr');
    xml = xml.slice(0, start) + (toc ? d.toc(d.pages || {}) : '') + d.body() + xml.slice(sect);
    // номер страницы в подвале, кроме титульного листа
    xml = xml.replace(/<w:sectPr([^>]*)>/, (m) => m + '<w:footerReference w:type="default" r:id="rIdNoteFooter"/>')
        .replace('<w:cols w:space="708"/>', '<w:cols w:space="708"/><w:titlePg/>');
    fs.writeFileSync(docPath, xml);
    fs.writeFileSync(path.join(work, 'word', 'footer_note.xml'), FOOTER);

    const relsPath = path.join(work, 'word', '_rels', 'document.xml.rels');
    let rels = fs.readFileSync(relsPath, 'utf8').replace(/<Relationship [^>]*Type="[^"]*\/image"[^>]*\/>/g, '');
    rels = rels.replace('</Relationships>', '<Relationship Id="rIdNoteFooter" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer_note.xml"/></Relationships>');
    const media = path.join(work, 'word', 'media');
    fs.rmSync(media, { recursive: true, force: true });
    fs.mkdirSync(media);
    for (const im of d.images) {
        fs.copyFileSync(im.src, path.join(media, im.name));
        rels = rels.replace('</Relationships>', `<Relationship Id="${im.rid}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/${im.name}"/></Relationships>`);
    }
    fs.writeFileSync(relsPath, rels);
    const ctPath = path.join(work, '[Content_Types].xml');
    let ct = fs.readFileSync(ctPath, 'utf8');
    if (!ct.includes('Extension="png"')) ct = ct.replace('<Default ', '<Default Extension="png" ContentType="image/png"/><Default ');
    ct = ct.replace('</Types>', '<Override PartName="/word/footer_note.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/></Types>');
    fs.writeFileSync(ctPath, ct);

    const zip = path.join(work, '..', path.basename(work) + '-out.zip');
    const entries = fs.readdirSync(work).sort((a, b) => (a === '[Content_Types].xml' ? -1 : b === '[Content_Types].xml' ? 1 : 0));
    execFileSync(TAR, ['-a', '-c', '-f', zip, '-C', work, ...entries]);
    fs.copyFileSync(zip, out);
    fs.rmSync(zip);
    fs.rmSync(work, { recursive: true, force: true });
}
