/* Exportadores reales y offline para RAVAD PWA: CSV, XLSX (OOXML) y PDF. */
window.RavadExport = (() => {
  const LEGAL_NOTE = 'Documento de control financiero interno. No constituye un libro contable legalizado ni sustituye la contabilidad formal, los comprobantes tributarios (CCF/DTE) u otras obligaciones de la legislación salvadoreña. Montos en dólares de los Estados Unidos (USD). Revisar y validar con el contador o asesor fiscal de la iglesia.';

  const fmt = (cents) => (cents / 100).toFixed(2);
  const signed = (cents) => (cents < 0 ? '' : '') + fmt(cents);
  const escXml = (s) => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;').replace(/'/g, '&apos;');
  const cleanDate = (iso) => {
    const p = String(iso).split('-');
    return p.length === 3 ? `${p[2]}/${p[1]}/${p[0]}` : iso;
  };

  function csvCell(v) {
    const s = String(v ?? '');
    return /[;"\n\r]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
  }

  function exportCsv(report) {
    const lines = [];
    const add = (...cells) => lines.push(cells.map(csvCell).join(';') + '\r\n');
    add('RAVAD - REPORTE FINANCIERO');
    add('Iglesia', report.churchName);
    add('Reporte', report.title);
    add('Alcance', report.scopeLabel);
    add('Período', report.periodLabel);
    add('Generado por', report.elaboratedBy);
    if (report.partialNotice) add('Aviso', report.partialNotice);
    add('');
    add('RESUMEN');
    add('Concepto', 'Monto USD');
    if (report.summary.opening !== null) add('Saldo inicial', fmt(report.summary.opening));
    add('Entradas confirmadas', fmt(report.summary.income));
    add('Salidas confirmadas', fmt(report.summary.expense));
    if (report.summary.closing !== null) add('Saldo final', fmt(report.summary.closing));
    add('');
    add('MOVIMIENTOS DEL PERÍODO');
    add('Fecha', 'N.º movimiento', 'Tipo', 'Estado', 'Descripción', 'Responsable', 'Monto USD');
    report.transactions.forEach((t) => {
      const amount = t.status === 'CONFIRMADO' ? signed(t.type === 'INGRESO' ? t.amount : -t.amount) : fmt(t.amount);
      add(cleanDate(t.date), t.number, t.type === 'INGRESO' ? 'Entrada' : 'Salida', t.status, t.description, t.responsible, amount);
    });
    add('');
    add('FIRMAS');
    add('Elaborado por', report.elaboratedBy);
    add('Revisado por', report.reviewedBy || '');
    add('Autorizado por', report.authorizedBy || '');
    add('');
    add('NOTA LEGAL');
    add(LEGAL_NOTE);
    return new Blob(['\uFEFF' + lines.join('')], { type: 'text/csv;charset=utf-8' });
  }

  // ---------- ZIP mínimo (store) para OOXML ----------
  const crcTable = (() => {
    const t = new Uint32Array(256);
    for (let n = 0; n < 256; n++) {
      let c = n;
      for (let k = 0; k < 8; k++) c = (c & 1) ? (0xEDB88320 ^ (c >>> 1)) : (c >>> 1);
      t[n] = c >>> 0;
    }
    return t;
  })();
  function crc32(bytes) {
    let c = 0xFFFFFFFF;
    for (let i = 0; i < bytes.length; i++) c = crcTable[(c ^ bytes[i]) & 0xFF] ^ (c >>> 8);
    return (c ^ 0xFFFFFFFF) >>> 0;
  }
  function zipStore(files) {
    const enc = new TextEncoder();
    const locals = [], centrals = [];
    let offset = 0;
    files.forEach(([name, content]) => {
      const nb = enc.encode(name), db = enc.encode(content), crc = crc32(db);
      const local = new Uint8Array(30 + nb.length + db.length);
      const lv = new DataView(local.buffer);
      lv.setUint32(0, 0x04034b50, true); lv.setUint16(4, 20, true); lv.setUint16(6, 0x0800, true);
      lv.setUint32(14, crc, true); lv.setUint32(18, db.length, true); lv.setUint32(22, db.length, true);
      lv.setUint16(26, nb.length, true);
      local.set(nb, 30); local.set(db, 30 + nb.length);
      locals.push(local);
      const central = new Uint8Array(46 + nb.length);
      const cv = new DataView(central.buffer);
      cv.setUint32(0, 0x02014b50, true); cv.setUint16(4, 20, true); cv.setUint16(6, 20, true);
      cv.setUint16(8, 0x0800, true); cv.setUint32(16, crc, true);
      cv.setUint32(20, db.length, true); cv.setUint32(24, db.length, true);
      cv.setUint16(28, nb.length, true); cv.setUint32(42, offset, true);
      central.set(nb, 46);
      centrals.push(central);
      offset += local.length;
    });
    const cdSize = centrals.reduce((a, b) => a + b.length, 0);
    const end = new Uint8Array(22);
    const ev = new DataView(end.buffer);
    ev.setUint32(0, 0x06054b50, true); ev.setUint16(8, files.length, true);
    ev.setUint16(10, files.length, true); ev.setUint32(12, cdSize, true); ev.setUint32(16, offset, true);
    return new Blob([...locals, ...centrals, end], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' });
  }

  class Sheet {
    constructor(widths) { this.widths = widths; this.rows = []; }
    add(cells) { this.rows.push(cells); }
    blank() { this.rows.push([]); }
    xml() {
      let out = '<cols>' + this.widths.map((w, i) => `<col min="${i + 1}" max="${i + 1}" width="${w}" customWidth="1"/>`).join('') + '</cols><sheetData>';
      this.rows.forEach((cells, r) => {
        if (!cells.length) return;
        out += `<row r="${r + 1}">`;
        cells.forEach((c, i) => {
          const ref = String.fromCharCode(65 + i) + (r + 1);
          if (typeof c === 'number') out += `<c r="${ref}" s="1"><v>${c.toFixed(2)}</v></c>`;
          else out += `<c r="${ref}" t="inlineStr"><is><t xml:space="preserve">${escXml(c)}</t></is></c>`;
        });
        out += '</row>';
      });
      return '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
        '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">' + out + '</sheetData></worksheet>';
    }
  }

  function exportXlsx(report) {
    const s1 = new Sheet([34, 28]);
    s1.add([report.churchName]); s1.add([report.title]);
    s1.add(['Alcance: ' + report.scopeLabel]); s1.add(['Período: ' + report.periodLabel]);
    s1.add(['Generado: ' + report.elaboratedBy]);
    if (report.partialNotice) s1.add(['Aviso: ' + report.partialNotice]);
    s1.blank(); s1.add(['RESUMEN']); s1.add(['Concepto', 'Monto USD']);
    if (report.summary.opening !== null) s1.add(['Saldo inicial', report.summary.opening / 100]);
    s1.add(['Entradas confirmadas', report.summary.income / 100]);
    s1.add(['Salidas confirmadas', report.summary.expense / 100]);
    if (report.summary.closing !== null) s1.add(['Saldo final', report.summary.closing / 100]);
    s1.blank(); s1.add(['FIRMAS']);
    s1.add(['Elaborado por', report.elaboratedBy]);
    s1.add(['Revisado por', report.reviewedBy || '']);
    s1.add(['Autorizado por', report.authorizedBy || '']);
    s1.blank(); s1.add(['NOTA LEGAL']); s1.add([LEGAL_NOTE]);

    const s2 = new Sheet([12, 22, 12, 12, 48, 24, 16]);
    s2.add(['MOVIMIENTOS DEL PERÍODO · ' + report.scopeLabel + ' · ' + report.periodLabel]);
    s2.add(['Fecha', 'N.º movimiento', 'Tipo', 'Estado', 'Descripción', 'Responsable', 'Monto USD']);
    report.transactions.forEach((t) => {
      const amount = t.status === 'CONFIRMADO' ? (t.type === 'INGRESO' ? t.amount : -t.amount) / 100 : t.amount / 100;
      s2.add([cleanDate(t.date), t.number, t.type === 'INGRESO' ? 'Entrada' : 'Salida', t.status, t.description, t.responsible, amount]);
    });
    if (!report.transactions.length) s2.add(['No hay movimientos registrados en el período seleccionado.']);

    const styles = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">' +
      '<numFmts count="1"><numFmt numFmtId="164" formatCode="#,##0.00"/></numFmts>' +
      '<fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>' +
      '<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>' +
      '<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>' +
      '<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>' +
      '<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>' +
      '<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs></styleSheet>';
    return zipStore([
      ['[Content_Types].xml', '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>'],
      ['_rels/.rels', '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>'],
      ['xl/workbook.xml', '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Resumen" sheetId="1" r:id="rId1"/><sheet name="Movimientos" sheetId="2" r:id="rId2"/></sheets></workbook>'],
      ['xl/_rels/workbook.xml.rels', '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>'],
      ['xl/styles.xml', styles],
      ['xl/worksheets/sheet1.xml', s1.xml()],
      ['xl/worksheets/sheet2.xml', s2.xml()]
    ]);
  }

  // ---------- PDF mínimo válido (A4 vertical, Helvetica) ----------
  function pdfEsc(s) {
    return String(s ?? '').replace(/[^\x20-\xFF]/g, '?').replace(/\\/g, '\\\\').replace(/\(/g, '\\(').replace(/\)/g, '\\)');
  }
  function wrapText(text, maxChars) {
    const words = String(text).split(/\s+/), lines = [];
    let cur = '';
    words.forEach((w) => {
      if ((cur + ' ' + w).trim().length > maxChars) { if (cur) lines.push(cur); cur = w; } else cur = (cur + ' ' + w).trim();
      while (cur.length > maxChars) { lines.push(cur.slice(0, maxChars)); cur = cur.slice(maxChars); }
    });
    if (cur) lines.push(cur);
    return lines;
  }
  function exportPdf(report) {
    const cmds = [];
    let y = 800;
    const text = (str, x, size = 10, bold = false) => {
      cmds.push(`BT /${bold ? 'F2' : 'F1'} ${size} Tf 1 0 0 1 ${x} ${y} Tm (${pdfEsc(str)}) Tj ET`);
    };
    const rule = () => cmds.push(`0.85 0.87 0.90 RG 0.6 w 40 ${y} m 555 ${y} l S`);
    text('RAVAD', 40, 16, true); y -= 20;
    text(report.churchName, 40, 12, true); y -= 16;
    text(report.title + ' · ' + report.periodLabel, 40, 10); y -= 14;
    text('Alcance: ' + report.scopeLabel, 40, 9); y -= 12;
    text('Generado por: ' + report.elaboratedBy, 40, 9); y -= 18;
    rule(); y -= 16;
    text('RESUMEN', 40, 11, true); y -= 16;
    if (report.summary.opening !== null) { text('Saldo inicial: $' + fmt(report.summary.opening), 40, 10); y -= 15; }
    text('Entradas confirmadas: $' + fmt(report.summary.income), 40, 10); y -= 15;
    text('Salidas confirmadas: $' + fmt(report.summary.expense), 40, 10); y -= 15;
    if (report.summary.closing !== null) { text('Saldo final: $' + fmt(report.summary.closing), 40, 10, true); y -= 18; }
    rule(); y -= 18;
    text('MOVIMIENTOS DEL PERÍODO', 40, 11, true); y -= 16;
    text('Fecha        N.º movimiento      Descripción                                   Monto', 40, 8, true); y -= 12;
    rule(); y -= 13;
    let omitted = 0;
    report.transactions.forEach((t) => {
      if (y < 130) { omitted++; return; }
      const amount = t.status === 'CONFIRMADO' ? signed(t.type === 'INGRESO' ? t.amount : -t.amount) : fmt(t.amount);
      const desc = (t.status === 'CONFIRMADO' ? '' : '[' + t.status + '] ') + t.description;
      text(cleanDate(t.date).slice(0, 10), 40, 8);
      text(t.number.slice(0, 22), 100, 8);
      text(desc.slice(0, 48), 245, 8);
      text('$' + amount, 500, 8);
      y -= 13;
    });
    if (!report.transactions.length) text('No hay movimientos en el período seleccionado.', 40, 9);
    else if (omitted) text(`(${omitted} movimientos más: exporte CSV o Excel para el detalle completo)`, 40, 8);
    y -= 16;
    y = Math.min(y - 18, 170);
    rule(); y -= 18;
    text('FIRMAS', 40, 11, true); y -= 22;
    const cols = [40, 215, 390];
    ['Elaborado por', 'Revisado por', 'Autorizado por'].forEach((l, i) => {
      text(l, cols[i], 9, true);
      cmds.push(`0.6 0.65 0.72 RG 0.6 w ${cols[i]} ${y - 6} m ${cols[i] + 150} ${y - 6} l S`);
      text([report.elaboratedBy, report.reviewedBy || '', report.authorizedBy || ''][i].slice(0, 30), cols[i], 8);
    });
    y -= 36;
    text('NOTA LEGAL', 40, 9, true); y -= 12;
    wrapText(LEGAL_NOTE, 92).forEach((ln) => { if (y > 40) { text(ln, 40, 8); y -= 10; } });

    const stream = cmds.join('\n');
    const objs = [
      '<< /Type /Catalog /Pages 2 0 R >>',
      '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
      '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R /F2 5 0 R >> >> /Contents 6 0 R >>',
      '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>',
      '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>',
      `<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`
    ];
    let pdf = '%PDF-1.4\n';
    const offsets = [0];
    objs.forEach((o, i) => { offsets.push(pdf.length); pdf += `${i + 1} 0 obj\n${o}\nendobj\n`; });
    const xref = pdf.length;
    pdf += `xref\n0 ${objs.length + 1}\n0000000000 65535 f \n`;
    for (let i = 1; i <= objs.length; i++) pdf += String(offsets[i]).padStart(10, '0') + ' 00000 n \n';
    pdf += `trailer\n<< /Size ${objs.length + 1} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF`;
    const bytes = new Uint8Array(pdf.length);
    for (let i = 0; i < pdf.length; i++) bytes[i] = pdf.charCodeAt(i) & 0xFF;
    return new Blob([bytes], { type: 'application/pdf' });
  }

  function download(blob, filename) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url; a.download = filename;
    document.body.appendChild(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 15000);
  }

  return { LEGAL_NOTE, exportCsv, exportXlsx, exportPdf, download };
})();
