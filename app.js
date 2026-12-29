/* RAVAD PWA — control financiero interno offline-first para iglesias. */
(() => {
  'use strict';
  const KEY = 'ravad_state_v1';
  const DEVICE_KEY = 'ravad_device_v1';
  const LEGAL = window.RavadExport.LEGAL_NOTE;
  const DEPTS_SV = ['Ahuachapán','Cabañas','Chalatenango','Cuscatlán','La Libertad','La Paz','La Unión','Morazán','San Miguel','San Salvador','San Vicente','Santa Ana','Sonsonate','Usulután'];
  const INCOME_CATS = ['Ofrendas','Donaciones','Actividades','Diezmos','Aportes','Otros ingresos'];
  const EXPENSE_CATS = ['Insumos para actividades','Compras','Alimentación','Materiales','Servicios','Transporte','Mantenimiento','Ayuda social','Construcción','Otros gastos'];
  const ROLE_LABEL = { ADMIN_GENERAL:'Administrador general', TESORERO:'Tesorero/a', SECRETARIO:'Secretario/a' };
  const STATUS_LABEL = { CONFIRMADO:'Confirmado', CORREGIDO:'Corregido', ANULADO:'Anulado' };

  const blank = () => ({ version:1, church:null, users:[], departments:[], funds:[], categories:[], periods:[], transactions:[], audit:[], session:null });
  let S = load();
  const ui = { tab:'inicio', sheet:null, banner:null, filters:{ q:'', type:null, category:null, status:null, expanded:false }, form:{ deptNames:'Administración General', initialBalance:'0.00', role:'ADMIN_GENERAL', department:'', address:'', municipality:'', position:'' }, report:null, reportForm:null };

  // ---------- Utilidades ----------
  function load() { try { return Object.assign(blank(), JSON.parse(localStorage.getItem(KEY) || '{}')); } catch { return blank(); } }
  function save() { localStorage.setItem(KEY, JSON.stringify(S)); }
  const uid = () => (crypto.randomUUID ? crypto.randomUUID() : 'id-' + Date.now() + '-' + Math.random().toString(16).slice(2));
  const h = (s) => String(s ?? '').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');
  const money = (c) => '$' + (c / 100).toLocaleString('en-US', { minimumFractionDigits:2, maximumFractionDigits:2 });
  function parseMoney(input) {
    let raw = String(input ?? '').trim().replace(/[$ ]/g,'');
    if (!raw || !/^[\d.,]+$/.test(raw) || /[.,]$/.test(raw)) return null;
    if (raw.includes('.') && raw.includes(',')) { if (raw.lastIndexOf('.') < raw.lastIndexOf(',')) return null; raw = raw.replace(/,/g,''); }
    else if (raw.includes(',')) raw = raw.replace(',', '.');
    else if (/^\d{1,3}(\.\d{3})+$/.test(raw)) raw = raw.replace(/\./g,'');
    const n = Number(raw);
    if (!Number.isFinite(n) || n <= 0 || Math.round(n * 100) / 100 !== n) return null;
    return Math.round(n * 100);
  }
  function todayISO() {
    try { return new Intl.DateTimeFormat('en-CA', { timeZone:'America/El_Salvador', year:'numeric', month:'2-digit', day:'2-digit' }).format(new Date()); }
    catch { return new Date().toISOString().slice(0,10); }
  }
  const isoToDisplay = (iso) => { const p = String(iso||'').split('-'); return p.length===3 ? `${p[2]}/${p[1]}/${p[0]}` : iso; };
  function addDays(iso, n) { const d = new Date(iso + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0,10); }
  function rangeFor(preset) {
    const t = todayISO(), d = new Date(t + 'T12:00:00Z');
    if (preset === 'DIARIO') return [t, t];
    if (preset === 'SEMANAL') { const dow = (d.getUTCDay() + 6) % 7; const s = addDays(t, -dow); return [s, addDays(s, 6)]; }
    if (preset === 'ANUAL') return [t.slice(0,4) + '-01-01', t.slice(0,4) + '-12-31'];
    return [t.slice(0,7) + '-01-01', new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth()+1, 0)).toISOString().slice(0,10)];
  }
  const deviceCode = () => {
    let v = localStorage.getItem(DEVICE_KEY);
    if (!v) { v = Array.from(crypto.getRandomValues(new Uint8Array(2))).map(x => x.toString(16).padStart(2,'0')).join('').toUpperCase(); localStorage.setItem(DEVICE_KEY, v); }
    return v;
  };
  function banner(msg, kind='info') { ui.banner = { msg, kind }; render(); }
  function clearBanner() { ui.banner = null; }
  function audit(action, entityType, entityId, reason='', before=null, after=null) {
    S.audit.unshift({ id:uid(), churchId:S.church?.id||'', userId:S.session?.userId||'', userName:currentUser()?.fullName||'', action, entityType, entityId, reason, before, after, createdAt:Date.now() });
  }
  const currentUser = () => S.users.find(u => u.id === S.session?.userId) || null;
  const isAdmin = () => currentUser()?.role === 'ADMIN_GENERAL';
  const scopedDepts = () => isAdmin() ? S.departments.map(d => d.id) : (currentUser()?.departments || []).map(d => d.departmentId);
  const can = (perm) => isAdmin() || (currentUser()?.role === 'TESORERO'
    ? ['VER_MOVIMIENTOS','REGISTRAR_INGRESOS','REGISTRAR_EGRESOS','ADMINISTRAR_FONDOS','GENERAR_REPORTES','SINCRONIZAR'].includes(perm)
    : ['VER_MOVIMIENTOS','REGISTRAR_INGRESOS','REGISTRAR_EGRESOS','REVISAR_OPERACIONES','GENERAR_REPORTES','SINCRONIZAR'].includes(perm));
  const fundBalance = (f) => f.initialBalanceCents + S.transactions
    .filter(t => t.status === 'CONFIRMADO' && t.fundId === f.id)
    .reduce((a, t) => a + (t.type === 'INGRESO' ? t.amountCents : -t.amountCents), 0);
  const accessibleFunds = () => S.funds.filter(f => scopedDepts().includes(f.departmentId) && f.status === 'ACTIVO');
  const accessibleTx = () => S.transactions.filter(t => scopedDepts().includes(t.departmentId));
  const deptName = (id) => S.departments.find(d => d.id === id)?.name || 'Sin departamento';
  const fundName = (id) => S.funds.find(f => f.id === id)?.name || 'Sin fondo';

  async function hashSecret(secret, saltB64) {
    let salt;
    if (saltB64) salt = Uint8Array.from(atob(saltB64), c => c.charCodeAt(0));
    else { salt = crypto.getRandomValues(new Uint8Array(16)); saltB64 = btoa(String.fromCharCode(...salt)); }
    const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(secret), 'PBKDF2', false, ['deriveBits']);
    const bits = await crypto.subtle.deriveBits({ name:'PBKDF2', salt, iterations:120000, hash:'SHA-256' }, key, 256);
    return { salt:saltB64, hash:btoa(String.fromCharCode(...new Uint8Array(bits))) };
  }
  async function verifySecret(secret, user, kind='password') {
    const salt = kind === 'pin' ? user.pinSalt : user.passwordSalt;
    const hash = kind === 'pin' ? user.pinHash : user.passwordHash;
    if (!salt || !hash) return false;
    const res = await hashSecret(secret, salt);
    return res.hash === hash;
  }
  function nextMovementNumber(type, date) {
    const prefix = type === 'INGRESO' ? 'ING' : 'EGR';
    const year = date.slice(0,4);
    const base = `${prefix}-${year}-${deviceCode()}-`;
    const count = S.transactions.filter(t => t.number.startsWith(base)).length + 1;
    return base + String(count).padStart(6,'0');
  }
  function openPeriod(date) { return S.periods.find(p => p.status === 'ABIERTO' && date >= p.startDate && date <= p.endDate); }

  // ---------- Registro inicial y login ----------
  async function register(form) {
    if (form.fullName.trim().length < 3) throw new Error('El nombre completo debe tener al menos 3 caracteres.');
    if (!/^[a-z0-9._-]{4,}$/.test(form.username.trim().toLowerCase())) throw new Error('Usuario: mínimo 4 caracteres, minúsculas, números, punto, guion o guion bajo.');
    if (form.password.length < 8 || !/[a-z]/i.test(form.password) || !/\d/.test(form.password)) throw new Error('La contraseña debe tener al menos 8 caracteres con letras y números.');
    if (form.password !== form.passwordConfirm) throw new Error('Las contraseñas no coinciden.');
    if (form.pin && (form.pin.length !== 6 || !/^\d{6}$/.test(form.pin))) throw new Error('El PIN debe tener exactamente 6 dígitos.');
    if (form.churchName.trim().length < 3) throw new Error('Indique el nombre de la iglesia.');
    if (form.pastorName.trim().length < 3) throw new Error('Indique el nombre del pastor.');
    const deptNames = form.deptNames.split('\n').map(s => s.trim()).filter(s => s.length >= 3);
    if (!deptNames.length) throw new Error('Agregue al menos un departamento al que pertenece.');
    const pass = await hashSecret(form.password);
    const pin = form.pin ? await hashSecret(form.pin) : null;
    const churchId = uid(), userId = uid();
    S = blank();
    S.church = { id:churchId, name:form.churchName.trim(), address:(form.address||'').trim(), municipality:(form.municipality||'').trim(), department:form.department||'', pastorName:form.pastorName.trim(), status:'ACTIVA', createdAt:Date.now(), updatedAt:Date.now() };
    const departments = deptNames.map(n => ({ id:uid(), churchId, name:n, description:'', status:'ACTIVO', createdAt:Date.now(), updatedAt:Date.now() }));
    S.departments = departments;
    S.users = [{ id:userId, churchId, fullName:form.fullName.trim(), username:form.username.trim().toLowerCase(), role:form.role || 'ADMIN_GENERAL', position:(form.position||'').trim() || ROLE_LABEL[form.role||'ADMIN_GENERAL'], passwordHash:pass.hash, passwordSalt:pass.salt, pinHash:pin?.hash||null, pinSalt:pin?.salt||null, departments:departments.map(d => ({ departmentId:d.id, role:form.role === 'SECRETARIO' ? 'SECRETARIO' : 'TESORERO' })), status:'ACTIVO', createdAt:Date.now() }];
    const initial = parseMoney(form.initialBalance || '0.00') ?? 0;
    S.funds = departments.map(d => ({ id:uid(), churchId, departmentId:d.id, name:'Fondo general', description:'', initialBalanceCents:initial, status:'ACTIVO', createdAt:Date.now(), updatedAt:Date.now() }));
    S.categories = [
      ...INCOME_CATS.map(name => ({ id:uid(), churchId, name, type:'INGRESO', active:true })),
      ...EXPENSE_CATS.map(name => ({ id:uid(), churchId, name, type:'EGRESO', active:true }))
    ];
    const [start, end] = rangeFor('ANUAL');
    S.periods = [{ id:uid(), churchId, name:'Período ' + start.slice(0,4), startDate:start, endDate:end, status:'ABIERTO', createdAt:Date.now(), updatedAt:Date.now() }];
    S.session = { userId, activeDepartmentId:departments[0].id, startedAt:Date.now(), lastActivity:Date.now() };
    audit('REGISTRO_INICIAL','USUARIO',userId);
    save(); ui.banner = { msg:'Cuenta creada. Fondos y período abierto listos para registrar.', kind:'ok' }; ui.tab = 'inicio'; render();
  }

  async function login(form) {
    const u = S.users.find(x => x.username === form.username.trim().toLowerCase() && x.status === 'ACTIVO');
    if (!u) throw new Error('Usuario o credencial incorrecta.');
    const isPin = /^\d{6}$/.test(form.credential);
    const ok = await verifySecret(form.credential, u, isPin ? 'pin' : 'password');
    if (!ok) throw new Error('Usuario o credencial incorrecta.');
    const depts = (u.departments || []).filter(d => S.departments.some(x => x.id === d.departmentId && x.status === 'ACTIVO'));
    S.session = { userId:u.id, activeDepartmentId:depts.length === 1 ? depts[0].departmentId : (depts[0]?.departmentId || null), startedAt:Date.now(), lastActivity:Date.now() };
    save(); ui.tab = 'inicio'; clearBanner(); render();
  }
  function logout() { S.session = null; save(); ui.sheet = null; ui.report = null; ui.tab = 'inicio'; render(); }
  function selectDept(id) { S.session.activeDepartmentId = id; save(); ui.sheet = null; render(); }

  // ---------- Movimientos ----------
  function submitTx(form) {
    const type = form.type === 'EGRESO' ? 'EGRESO' : 'INGRESO';
    const amount = parseMoney(form.amount);
    if (!amount) throw new Error('Monto inválido. Escriba por ejemplo 125.50 (mayor que cero).');
    if (form.description.trim().length < 3) throw new Error('La descripción debe tener al menos 3 caracteres.');
    const date = form.date || todayISO();
    if (!openPeriod(date)) throw new Error('La fecha no está cubierta por un período financiero Abierto.');
    const fund = S.funds.find(f => f.id === form.fundId && f.status === 'ACTIVO');
    if (!fund) throw new Error('Seleccione un fondo activo.');
    const cat = S.categories.find(c => c.id === form.categoryId && c.type === type);
    if (!cat) throw new Error('Seleccione una categoría.');
    const overspend = type === 'EGRESO' && amount > fundBalance(fund);
    if (overspend) {
      if (!isAdmin() || !can('AUTORIZAR_SOBREGIRO') && !isAdmin()) throw new Error('Saldo insuficiente: se requiere autorización del administrador general.');
      if (!form.authorize) throw new Error('Saldo insuficiente: marque la autorización de sobregiro.');
      if ((form.justification || '').trim().length < 10) throw new Error('Justifique el sobregiro (mínimo 10 caracteres).');
    }
    if (form.replacesId) {
      const orig = S.transactions.find(t => t.id === form.replacesId);
      if (!orig || orig.status !== 'CONFIRMADO') throw new Error('El movimiento original no existe o no está confirmado.');
      if ((form.reason || '').trim().length < 5) throw new Error('Indique el motivo de la corrección (mínimo 5 caracteres).');
      orig.status = 'CORREGIDO'; orig.supersededByTransactionId = uid(); orig.updatedAt = Date.now();
      audit('CORRECCION', 'MOVIMIENTO', orig.id, form.reason.trim(), orig, null);
    }
    const tx = {
      id:uid(), churchId:S.church.id, departmentId:fund.departmentId, fundId:fund.id,
      number:nextMovementNumber(type, date), type, status:'CONFIRMADO', date,
      description:form.description.trim(), amountCents:amount, categoryId:cat.id, categoryName:cat.name,
      beneficiary:(form.beneficiary||'').trim() || null, receiptNumber:(form.receiptNumber||'').trim() || null,
      observations:(form.observations||'').trim() || null,
      overspendAuthorizedBy:overspend ? currentUser().fullName : null,
      overspendJustification:overspend ? form.justification.trim() : null,
      responsibleUserId:currentUser().id, responsibleName:currentUser().fullName,
      replacesTransactionId:form.replacesId || null, supersededByTransactionId:null,
      receiptCount:0, createdAt:Date.now(), updatedAt:Date.now()
    };
    S.transactions.push(tx);
    if (form.replacesId) { const orig = S.transactions.find(t => t.id === form.replacesId); if (orig) orig.supersededByTransactionId = tx.id; }
    audit(form.replacesId ? 'CORRECCION_NUEVO' : 'REGISTRO_' + type, 'MOVIMIENTO', tx.id, form.reason || '', null, tx);
    save(); ui.sheet = null; ui.banner = { msg:`${type === 'INGRESO' ? 'Entrada' : 'Salida'} guardada (${tx.number}).`, kind:'ok' }; render();
  }
  function reverseTx(id, reason) {
    const tx = S.transactions.find(t => t.id === id);
    if (!tx || tx.status !== 'CONFIRMADO') throw new Error('El movimiento no está confirmado.');
    if (reason.trim().length < 5) throw new Error('Indique un motivo de al menos 5 caracteres.');
    const before = JSON.stringify(tx);
    tx.status = 'ANULADO'; tx.updatedAt = Date.now();
    audit('ANULACION', 'MOVIMIENTO', tx.id, reason.trim(), before, tx);
    save(); ui.sheet = null; ui.banner = { msg:'Movimiento anulado; permanece visible en el historial.', kind:'ok' }; render();
  }

  // ---------- Reportes ----------
  function buildReport(rf) {
    const [start, end] = [rf.start, rf.end];
    if (start > end) throw new Error('La fecha de inicio no puede ser posterior a la de fin.');
    const scope = rf.scope === 'GENERAL' ? 'GENERAL' : 'DEPARTAMENTO';
    let deptIds = scopedDepts();
    if (scope === 'DEPARTAMENTO') {
      if (!rf.departmentId || !deptIds.includes(rf.departmentId)) throw new Error('Seleccione un departamento válido.');
      deptIds = [rf.departmentId];
    }
    const partialNotice = !isAdmin() && scopedDepts().length < S.departments.length ? 'Este reporte incluye únicamente los departamentos a los que el usuario tiene acceso.' : null;
    const txs = accessibleTx().filter(t => deptIds.includes(t.departmentId) && t.date >= start && t.date <= end)
      .sort((a,b) => a.date.localeCompare(b.date) || a.createdAt - b.createdAt);
    const openings = S.funds.filter(f => deptIds.includes(f.departmentId))
      .map(f => f.initialBalanceCents + S.transactions.filter(t => t.status === 'CONFIRMADO' && t.fundId === f.id && t.date < start)
        .reduce((a,t) => a + (t.type === 'INGRESO' ? t.amountCents : -t.amountCents), 0))
      .reduce((a,b) => a + b, 0);
    const conf = txs.filter(t => t.status === 'CONFIRMADO');
    const income = conf.filter(t => t.type === 'INGRESO').reduce((a,t) => a + t.amountCents, 0);
    const expense = conf.filter(t => t.type === 'EGRESO').reduce((a,t) => a + t.amountCents, 0);
    return {
      churchName:S.church.name, title: scope === 'GENERAL' ? 'Reporte general de ingresos y egresos' : 'Reporte por departamento',
      scopeLabel: scope === 'GENERAL' ? (partialNotice ? 'Departamentos autorizados' : 'Toda la iglesia') : deptName(rf.departmentId),
      periodLabel:`${isoToDisplay(start)} al ${isoToDisplay(end)}`,
      elaboratedBy:`${currentUser().fullName} (${ROLE_LABEL[currentUser().role]})`,
      reviewedBy: scope === 'DEPARTAMENTO' ? (S.departments.find(d => d.id === rf.departmentId)?.treasurerName || '') : '',
      authorizedBy:'', partialNotice, transactions:txs,
      summary:{ opening:openings, income, expense, closing:openings + income - expense }
    };
  }

  // ---------- Respaldos cifrados (Web Crypto) ----------
  async function createBackup(phrase) {
    if (phrase.length < 8) throw new Error('La frase debe tener al menos 8 caracteres.');
    const salt = crypto.getRandomValues(new Uint8Array(16)), nonce = crypto.getRandomValues(new Uint8Array(12));
    const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(phrase), 'PBKDF2', false, ['deriveKey']);
    const aes = await crypto.subtle.deriveKey({ name:'PBKDF2', salt, iterations:200000, hash:'SHA-256' }, key, { name:'AES-GCM', length:256 }, false, ['encrypt']);
    const plain = new TextEncoder().encode(JSON.stringify(S));
    const cipher = new Uint8Array(await crypto.subtle.encrypt({ name:'AES-GCM', iv:nonce }, aes, plain));
    const magic = new TextEncoder().encode('RAVBK1');
    const out = new Uint8Array(magic.length + salt.length + nonce.length + cipher.length);
    out.set(magic,0); out.set(salt,magic.length); out.set(nonce,magic.length+16); out.set(cipher,magic.length+28);
    return new Blob([out], { type:'application/octet-stream' });
  }
  async function restoreBackup(file, phrase) {
    if (phrase.length < 8) throw new Error('La frase debe tener al menos 8 caracteres.');
    const buf = new Uint8Array(await file.arrayBuffer());
    const magic = new TextDecoder().decode(buf.slice(0,6));
    if (magic !== 'RAVBK1' || buf.length < 6+16+12+16) throw new Error('El archivo no es un respaldo válido de RAVAD o está dañado.');
    const salt = buf.slice(6,22), nonce = buf.slice(22,34), cipher = buf.slice(34);
    const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(phrase), 'PBKDF2', false, ['deriveKey']);
    const aes = await crypto.subtle.deriveKey({ name:'PBKDF2', salt, iterations:200000, hash:'SHA-256' }, key, { name:'AES-GCM', length:256 }, false, ['decrypt']);
    let plain;
    try { plain = new Uint8Array(await crypto.subtle.decrypt({ name:'AES-GCM', iv:nonce }, aes, cipher)); }
    catch { throw new Error('Frase incorrecta o archivo de respaldo dañado.'); }
    const parsed = JSON.parse(new TextDecoder().decode(plain));
    if (!parsed || !parsed.church || !Array.isArray(parsed.users) || !Array.isArray(parsed.transactions)) throw new Error('El respaldo no contiene datos válidos.');
    S = Object.assign(blank(), parsed); S.session = null; save(); ui.sheet = null; ui.tab = 'inicio';
    ui.banner = { msg:'Respaldo restaurado. Inicie sesión nuevamente.', kind:'ok' }; render();
  }

  // ---------- Render ----------
  function render() {
    const root = document.getElementById('app');
    const b = ui.banner ? `<div class="banner ${ui.banner.kind}">${h(ui.banner.msg)} <button data-act="clear-banner" style="float:right;border:0;background:none;color:inherit">✕</button></div>` : '';
    if (!S.session) { root.innerHTML = renderAuth(b); bind(); return; }
    const titles = { inicio:'Inicio', movimientos:'Movimientos', fondos:'Fondos', reportes:'Reportes', mas:'Más' };
    const active = S.session.activeDepartmentId;
    const needDept = !active && scopedDepts().length > 1;
    const searchBtn = ui.tab === 'movimientos'
      ? `<button class="icon-btn ${ui.filters.expanded ? 'active' : ''}" data-act="toggle-search" title="Buscar y filtrar">${ui.filters.expanded ? '✕' : '🔍'}</button>` : '';
    let body = '';
    if (needDept) body = `<div class="card"><div class="title">Seleccionar departamento</div><p class="muted">Perteneces a varios departamentos; elige con cuál trabajar.</p>${scopedDepts().map(id => `<button class="btn sec" data-act="select-dept" data-id="${id}">${h(deptName(id))}</button>`).join('')}<button class="btn danger" data-act="logout">Cerrar sesión</button></div>`;
    else body = ({ inicio:renderInicio, movimientos:renderMovimientos, fondos:renderFondos, reportes:renderReportes, mas:renderMas })[ui.tab]();
    const tabs = [['inicio','🏠','Inicio'],['movimientos','📋','Movim.'],['fondos','💰','Fondos'],['reportes','📊','Reportes'],['mas','⋯','Más']]
      .map(([k,ic,label]) => `<button class="${ui.tab===k?'sel':''}" data-act="tab" data-tab="${k}"><span class="ic">${ic}</span>${label}</button>`).join('');
    root.innerHTML = `<header class="topbar"><div style="flex:1;min-width:0"><h1>${titles[ui.tab]}</h1><div class="sub">RAVAD · ${h(S.church?.name||'')}${active ? ' · ' + h(deptName(active)) : ''}</div></div>${searchBtn}</header>
      <main class="content">${b}${body}</main><nav class="tabs">${tabs}</nav>${ui.sheet ? `<div class="sheet-backdrop" data-act="close-sheet-bg"><div class="sheet" data-stop="1">${ui.sheet}</div></div>` : ''}`;
    bind();
  }
  function bind() {
    const root = document.getElementById('app');
    root.querySelectorAll('[data-field]').forEach(el => {
      if (el.type === 'file') el.addEventListener('change', onFileField);
      else el.addEventListener('input', (e) => { ui.form[el.dataset.field] = e.target.value; });
    });
    root.querySelectorAll('[data-rfield]').forEach(el => {
      el.addEventListener('input', (e) => { ui.reportForm[el.dataset.rfield] = e.target.value; });
    });
    const q = root.querySelector('#tx-search');
    if (q) q.addEventListener('input', () => { ui.filters.q = q.value; renderTxList(); });
  }
  async function onFileField(e) {
    const field = e.target.dataset.field;
    if (field === 'backupFile') ui.form.backupFile = e.target.files[0];
  }

  function renderAuth(b) {
    const f = ui.form;
    return `<div class="content auth">
      ${b}
      <img class="logo" src="icons/icon-192.png" alt="RAVAD">
      <h2 class="title-lg">RAVAD</h2>
      <p class="muted center">Ríos de Agua Viva · Control financiero interno, sin Internet.</p>
      <div class="card">
        <div class="title">${S.users.length ? 'Iniciar sesión' : 'Primer registro sencillo'}</div>
        ${!S.users.length ? `
          <div class="title" style="margin-top:4px">1. Datos personales</div>
          <div class="field"><label>Nombre completo</label><input data-field="fullName" value="${h(f.fullName||'')}" placeholder="Nombre y apellido"></div>
          <div class="field"><label>Usuario</label><input data-field="username" value="${h(f.username||'')}" autocomplete="username" placeholder="minúsculas, sin espacios"></div>
          <div class="field"><label>Contraseña</label><input data-field="password" type="password" value="${h(f.password||'')}" placeholder="mínimo 8, letras y números"></div>
          <div class="field"><label>Confirmar contraseña</label><input data-field="passwordConfirm" type="password" value="${h(f.passwordConfirm||'')}"></div>
          <div class="field"><label>PIN de 6 dígitos (opcional)</label><input data-field="pin" type="password" inputmode="numeric" maxlength="6" value="${h(f.pin||'')}"></div>
          <div class="title" style="margin-top:8px">2. Iglesia a la que pertenece y pastor</div>
          <div class="field"><label>Nombre de la iglesia</label><input data-field="churchName" value="${h(f.churchName||'')}"></div>
          <div class="field"><label>Nombre del pastor</label><input data-field="pastorName" value="${h(f.pastorName||'')}"></div>
          <div class="field"><label>Dirección (opcional)</label><input data-field="address" value="${h(f.address||'')}"></div>
          <div class="field"><label>Municipio (opcional)</label><input data-field="municipality" value="${h(f.municipality||'')}"></div>
          <div class="field"><label>Departamento de El Salvador</label><select data-field="department"><option value="">Seleccione…</option>${DEPTS_SV.map(d => `<option ${f.department===d?'selected':''}>${d}</option>`).join('')}</select></div>
          <div class="field"><label>Saldo inicial del fondo (USD)</label><input data-field="initialBalance" inputmode="decimal" value="${h(f.initialBalance||'0.00')}"></div>
          <div class="title" style="margin-top:8px">3. Cargo y departamento(s)</div>
          <div class="field"><label>Cargo principal</label><select data-field="role">${Object.entries(ROLE_LABEL).map(([k,v]) => `<option value="${k}" ${(f.role||'ADMIN_GENERAL')===k?'selected':''}>${v}</option>`).join('')}</select></div>
          <div class="field"><label>Departamentos (uno por línea)</label><textarea data-field="deptNames" rows="3" placeholder="Administración General">${h(f.deptNames||'Administración General')}</textarea></div>
          <button class="btn" data-act="do-register">Crear cuenta y comenzar</button>
        ` : `
          <div class="field"><label>Usuario</label><input data-field="username" value="${h(f.username||'')}" autocomplete="username"></div>
          <div class="field"><label>Contraseña o PIN</label><input data-field="credential" type="password" value="${h(f.credential||'')}" autocomplete="current-password"></div>
          <button class="btn" data-act="do-login">Ingresar</button>
        `}
      </div>
      <div class="card">
        <div class="title">Restaurar respaldo cifrado (.ravad)</div>
        <div class="field"><label>Archivo de respaldo</label><input type="file" data-field="backupFile" accept=".ravad,application/octet-stream"></div>
        <div class="field"><label>Frase de respaldo</label><input type="password" data-field="restorePhrase" value="${h(f.restorePhrase||'')}"></div>
        <button class="btn sec" data-act="do-restore-login">Restaurar respaldo</button>
      </div>
      <p class="muted center small">Datos guardados solo en este dispositivo · No sustituye la contabilidad formal.</p>
    </div>`;
  }

  function renderInicio() {
    const funds = accessibleFunds();
    const total = funds.reduce((a,f) => a + fundBalance(f), 0);
    const today = todayISO(), [ms, me] = rangeFor('MENSUAL');
    const mt = accessibleTx().filter(t => t.status === 'CONFIRMADO' && t.date >= ms && t.date <= me);
    const inc = mt.filter(t => t.type === 'INGRESO').reduce((a,t) => a + t.amountCents, 0);
    const exp = mt.filter(t => t.type === 'EGRESO').reduce((a,t) => a + t.amountCents, 0);
    const recent = accessibleTx().sort((a,b) => b.createdAt - a.createdAt).slice(0,6);
    return `
      <div class="hero"><div class="label">Saldo disponible</div><div class="amount">${money(total)}</div><div class="note">Saldo = saldo inicial + entradas − salidas (confirmados)</div></div>
      <div class="btn-row">
        ${can('REGISTRAR_INGRESOS') ? '<button class="btn gold" data-act="new-tx" data-type="INGRESO">+ Registrar entrada</button>' : ''}
        ${can('REGISTRAR_EGRESOS') ? '<button class="btn sec" data-act="new-tx" data-type="EGRESO">− Registrar salida</button>' : ''}
      </div>
      <div class="btn-row"><button class="btn sec" data-act="tab" data-tab="movimientos">Ver movimientos</button>${scopedDepts().length > 1 ? '<button class="btn sec" data-act="ask-dept">Cambiar departamento</button>' : ''}</div>
      <div class="card"><div class="title">Resumen del mes</div>
        <div class="kv"><span>Entradas confirmadas</span><span class="green">+${money(inc)}</span></div>
        <div class="kv"><span>Salidas confirmadas</span><span class="red">−${money(exp)}</span></div>
      </div>
      <div class="title">Fondos activos</div>
      ${funds.length ? funds.map(f => `<div class="card"><div class="row"><div class="grow"><div class="bold">${h(f.name)}</div><div class="muted">${h(deptName(f.departmentId))}</div></div><div class="right bold">${money(fundBalance(f))}</div></div></div>`).join('') : '<div class="card empty">No hay fondos activos.</div>'}
      <div class="title">Movimientos recientes</div>
      ${recent.length ? recent.map(txRow).join('') : '<div class="card empty">Aún no hay movimientos.</div>'}
    `;
  }

  function txRow(t) {
    const inc = t.type === 'INGRESO';
    const badge = t.status === 'CONFIRMADO' ? '' : `<span class="badge ${t.status==='CORREGIDO'?'corr':'anul'}">${STATUS_LABEL[t.status]}</span>`;
    return `<button class="tx" data-act="tx-detail" data-id="${t.id}">
      <div class="dot ${inc?'in':'out'}">${inc?'↑':'↓'}</div>
      <div class="body"><div class="desc">${h(t.description)}</div><div class="meta">${isoToDisplay(t.date)} · ${h(t.categoryName||'')} · ${h(t.number)} ${badge}</div></div>
      <div class="right bold ${t.status!=='CONFIRMADO'?'muted':(inc?'green':'red')}">${t.status==='CONFIRMADO' ? (inc?'+':'−') : ''}${money(t.amountCents)}</div>
    </button>`;
  }

  function filteredTx() {
    const f = ui.filters, q = f.q.trim().toLowerCase();
    return accessibleTx().filter(t => {
      if (f.type && t.type !== f.type) return false;
      if (f.category && t.categoryName !== f.category) return false;
      if (f.status && t.status !== f.status) return false;
      if (q && ![t.description,t.number,t.categoryName,t.responsible,t.fundId].some(v => String(v||'').toLowerCase().includes(q))) return false;
      return true;
    }).sort((a,b) => b.date.localeCompare(a.date) || b.createdAt - a.createdAt);
  }
  function renderTxList() {
    const list = document.getElementById('tx-list');
    const sum = document.getElementById('tx-summary');
    if (!list) return;
    const txs = filteredTx();
    const inc = txs.filter(t => t.status === 'CONFIRMADO' && t.type === 'INGRESO').reduce((a,t) => a + t.amountCents, 0);
    const exp = txs.filter(t => t.status === 'CONFIRMADO' && t.type === 'EGRESO').reduce((a,t) => a + t.amountCents, 0);
    if (sum) sum.textContent = `Entradas ${money(inc)} · Salidas ${money(exp)} (${txs.length} movimientos)`;
    list.innerHTML = txs.length ? txs.map(txRow).join('') : '<div class="card empty">Sin movimientos que coincidan con los filtros.</div>';
  }
  function renderMovimientos() {
    const f = ui.filters;
    const cats = [...new Set(accessibleTx().map(t => t.categoryName).filter(Boolean))].sort();
    const panel = f.expanded ? `
      <div class="field"><input id="tx-search" value="${h(f.q)}" placeholder="Buscar descripción, categoría o fondo…"></div>
      <div class="chips">
        <button class="chip ${!f.type?'sel':''}" data-act="f-type" data-val="">Todos</button>
        <button class="chip ${f.type==='INGRESO'?'sel':''}" data-act="f-type" data-val="INGRESO">Entradas</button>
        <button class="chip ${f.type==='EGRESO'?'sel':''}" data-act="f-type" data-val="EGRESO">Salidas</button>
        <button class="chip ${f.category?'sel':''}" data-act="f-cat">${h(f.category||'Categoría ▾')}</button>
        <button class="chip ${f.status?'sel':''}" data-act="f-status">${f.status?STATUS_LABEL[f.status]:'Estado ▾'}</button>
        ${(f.q||f.type||f.category||f.status) ? '<button class="chip" data-act="f-clear">Limpiar</button>' : ''}
      </div>` : '';
    return `${panel}<div id="tx-summary" class="muted"></div><div id="tx-list" style="display:flex;flex-direction:column;gap:9px"></div>`;
  }

  function renderFondos() {
    const funds = accessibleFunds();
    return `<div class="hero"><div class="label">Saldo total en fondos activos</div><div class="amount">${money(funds.reduce((a,f)=>a+fundBalance(f),0))}</div></div>
      ${can('ADMINISTRAR_FONDOS') ? '<button class="btn sec" data-act="new-fund">+ Nuevo fondo</button>' : ''}
      ${funds.length ? funds.map(f => {
        const tx = S.transactions.filter(t => t.status==='CONFIRMADO' && t.fundId===f.id);
        const inc = tx.filter(t=>t.type==='INGRESO').reduce((a,t)=>a+t.amountCents,0);
        const exp = tx.filter(t=>t.type==='EGRESO').reduce((a,t)=>a+t.amountCents,0);
        return `<div class="card"><div class="row"><div class="grow"><div class="bold">${h(f.name)}</div><div class="muted">${h(deptName(f.departmentId))}</div></div><div class="right bold">${money(fundBalance(f))}</div></div>
          <div class="divider"></div>
          <div class="kv"><span>Saldo inicial</span><span>${money(f.initialBalanceCents)}</span></div>
          <div class="kv"><span>Entradas confirmadas</span><span class="green">+${money(inc)}</span></div>
          <div class="kv"><span>Salidas confirmadas</span><span class="red">−${money(exp)}</span></div>
          ${can('ADMINISTRAR_FONDOS') ? `<button class="btn sec" data-act="edit-fund" data-id="${f.id}">Editar fondo</button>` : ''}
        </div>`;
      }).join('') : '<div class="card empty">Sin fondos activos.</div>'}`;
  }

  function renderReportes() {
    const rf = ui.reportForm || (ui.reportForm = { scope:'DEPARTAMENTO', departmentId:S.session.activeDepartmentId||scopedDepts()[0]||'', preset:'MENSUAL', start:rangeFor('MENSUAL')[0], end:rangeFor('MENSUAL')[1] });
    const rep = ui.report;
    return `<div class="card">
      <div class="title">Reporte sencillo</div>
      <div class="field"><label>Ámbito</label><select data-rfield="scope">
        <option value="DEPARTAMENTO" ${rf.scope==='DEPARTAMENTO'?'selected':''}>Por departamento</option>
        <option value="GENERAL" ${rf.scope==='GENERAL'?'selected':''}>General de la iglesia</option>
      </select></div>
      ${rf.scope==='DEPARTAMENTO' ? `<div class="field"><label>Departamento</label><select data-rfield="departmentId">${scopedDepts().map(id => `<option value="${id}" ${rf.departmentId===id?'selected':''}>${h(deptName(id))}</option>`).join('')}</select></div>` : ''}
      <div class="chip-grid">${[['DIARIO','Hoy'],['SEMANAL','Semana'],['MENSUAL','Mes'],['ANUAL','Año']].map(([k,l]) => `<button class="chip ${rf.preset===k?'sel':''}" data-act="r-preset" data-val="${k}">${l}</button>`).join('')}</div>
      <div class="field"><label>Desde</label><input type="date" data-rfield="start" value="${h(rf.start)}"></div>
      <div class="field"><label>Hasta</label><input type="date" data-rfield="end" value="${h(rf.end)}"></div>
      <button class="btn" data-act="r-generate">Generar reporte</button>
      <p class="muted small">Solo suman los movimientos Confirmados. El reporte termina con firmas y nota legal.</p>
    </div>
    ${rep ? `<div class="title">Vista previa</div>
      <div class="card"><div class="bold" style="color:var(--navy)">${h(rep.churchName)}</div><div class="bold">${h(rep.title)}</div>
        <div class="kv"><span>Alcance</span><span>${h(rep.scopeLabel)}</span></div>
        <div class="kv"><span>Período</span><span>${h(rep.periodLabel)}</span></div></div>
      ${rep.partialNotice ? `<div class="banner">${h(rep.partialNotice)}</div>` : ''}
      <div class="card">
        ${rep.summary.opening!==null ? `<div class="kv"><span>Saldo inicial</span><span>${money(rep.summary.opening)}</span></div>` : ''}
        <div class="kv"><span>Entradas</span><span class="green">+${money(rep.summary.income)}</span></div>
        <div class="kv"><span>Salidas</span><span class="red">−${money(rep.summary.expense)}</span></div>
        ${rep.summary.closing!==null ? `<div class="kv"><span>Saldo final</span><span class="bold">${money(rep.summary.closing)}</span></div>` : ''}
      </div>
      <div class="title">Movimientos (${rep.transactions.length})</div>
      ${rep.transactions.length ? rep.transactions.map(txRow).join('') : '<div class="card empty">No hay movimientos en este rango.</div>'}
      <div class="card"><div class="title">Firmas</div>
        <div class="kv"><span>Elaborado por</span><span>${h(rep.elaboratedBy)}</span></div>
        <div class="kv"><span>Revisado por</span><span>${h(rep.reviewedBy||'________________')}</span></div>
        <div class="kv"><span>Autorizado por</span><span>${h(rep.authorizedBy||'________________')}</span></div>
        <div class="divider"></div><p class="muted small">${h(LEGAL)}</p></div>
      <div class="title">Exportar</div>
      <div class="btn-row"><button class="btn sec" data-act="exp" data-fmt="pdf">PDF</button><button class="btn sec" data-act="exp" data-fmt="xlsx">Excel</button><button class="btn sec" data-act="exp" data-fmt="csv">CSV</button></div>
    ` : ''}`;
  }

  function renderMas() {
    const u = currentUser();
    return `<div class="card"><div class="title">Mi cuenta</div>
        <div class="kv"><span>Nombre</span><span>${h(u.fullName)}</span></div>
        <div class="kv"><span>Usuario</span><span>${h(u.username)}</span></div>
        <div class="kv"><span>Rol</span><span>${ROLE_LABEL[u.role]}</span></div>
        <div class="kv"><span>Iglesia</span><span>${h(S.church.name)}</span></div>
        <div class="btn-row"><button class="btn sec" data-act="open-profile">Mi perfil</button><button class="btn sec" data-act="open-about">Acerca de</button></div>
      </div>
      <div class="title">Administración</div>
      <div class="card">
        ${isAdmin() ? `<button class="btn sec" data-act="manage-depts">Departamentos (${S.departments.length})</button>
        <button class="btn sec" data-act="manage-cats">Categorías (${S.categories.length})</button>
        <button class="btn sec" data-act="manage-periods">Períodos financieros (${S.periods.length})</button>` : ''}
        <button class="btn sec" data-act="open-audit">Auditoría (${S.audit.length})</button>
        <button class="btn sec" data-act="open-backups">Respaldos cifrados</button>
        <button class="btn danger" data-act="logout">Cerrar sesión</button>
      </div>
      <div class="banner info">RAVAD funciona sin Internet en este dispositivo. Haga respaldos cifrados periódicamente: si borra los datos del navegador, la información local se pierde.</div>`;
  }

  // ---------- Hojas (formularios y diálogos) ----------
  function sheetWrap(title, inner) { return `<div class="sheet-head"><h2>${h(title)}</h2><button class="sheet-close" data-act="close-sheet">✕</button></div>${inner}`; }
  function openTxForm(type, replacesId=null) {
    const orig = replacesId ? S.transactions.find(t => t.id === replacesId) : null;
    if (orig) type = orig.type;
    const tabs = orig ? [] : ['INGRESO','EGRESO'];
    const cats = S.categories.filter(c => c.type === type && c.active);
    const defaultCat = cats.find(c => type === 'INGRESO' ? c.name === 'Ofrendas' : c.name === 'Insumos para actividades') || cats[0];
    ui.form = { type, replacesId, date:orig?orig.date:todayISO(), amount:orig?(orig.amountCents/100).toFixed(2):'', description:orig?orig.description:'',
      fundId:orig?orig.fundId:(accessibleFunds()[0]?.id||''), categoryId:orig?orig.categoryId:(defaultCat?.id||''),
      beneficiary:orig?.beneficiary||'', receiptNumber:orig?.receiptNumber||'', observations:orig?.observations||'',
      reason:'', authorize:false, justification:'' };
    const f = ui.form;
    const fund = S.funds.find(x => x.id === f.fundId);
    ui.sheet = sheetWrap(orig ? 'Corregir movimiento' : (type === 'INGRESO' ? 'Registrar entrada' : 'Registrar salida'), `
      ${orig ? `<div class="banner">Corrección de ${h(orig.number)}. El original quedará como Corregido y se creará un reemplazo.</div>` : `
        <div class="chip-grid">${tabs.map(t => `<button class="chip ${type===t?'sel':''}" data-act="form-type" data-val="${t}">${t==='INGRESO'?'↑ Entrada':'↓ Salida'}</button>`).join('')}</div>`}
      <div class="title">${type==='INGRESO'?'Tipo de entrada':'Tipo de salida'}</div>
      <div class="chip-grid">${cats.map(c => `<button class="chip ${f.categoryId===c.id?'sel':''}" data-act="form-cat" data-val="${c.id}">${h(c.name)}</button>`).join('')}</div>
      <div class="field"><label>Monto (USD)</label><input data-field="amount" inputmode="decimal" value="${h(f.amount)}" placeholder="0.00"></div>
      <div class="field"><label>Descripción</label><input data-field="description" value="${h(f.description)}" placeholder="${type==='INGRESO'?'Ofrenda del culto o donación':'Compra de insumos para actividad'}"></div>
      <div class="field"><label>Fecha contable</label><input type="date" data-field="date" value="${h(f.date)}"></div>
      <div class="field"><label>Fondo</label><select data-field="fundId">${accessibleFunds().map(x => `<option value="${x.id}" ${f.fundId===x.id?'selected':''}>${h(x.name)} — ${money(fundBalance(x))}</option>`).join('')}</select></div>
      ${type==='EGRESO' ? `<div class="field"><label>Beneficiario (opcional)</label><input data-field="beneficiary" value="${h(f.beneficiary)}"></div>` : ''}
      <div class="field"><label>N.° de comprobante (opcional)</label><input data-field="receiptNumber" value="${h(f.receiptNumber)}"></div>
      <div class="field"><label>Observaciones (opcional)</label><textarea data-field="observations" rows="2">${h(f.observations)}</textarea></div>
      ${orig ? `<div class="field"><label>Motivo de la corrección</label><textarea data-field="reason" rows="2"></textarea></div>` : ''}
      <div id="overspend-box"></div>
      <button class="btn" data-act="save-tx">${orig?'Guardar corrección':(type==='INGRESO'?'Guardar entrada':'Guardar salida')}</button>
    `);
    render(); updateOverspendBox();
  }
  function updateOverspendBox() {
    const box = document.getElementById('overspend-box'); if (!box) return;
    const f = ui.form, fund = S.funds.find(x => x.id === f.fundId), amt = parseMoney(f.amount);
    if (f.type !== 'EGRESO' || !fund || !amt || amt <= fundBalance(fund)) { box.innerHTML = ''; return; }
    box.innerHTML = isAdmin()
      ? `<div class="banner err">El monto supera el saldo disponible (${money(fundBalance(fund))}). Puede autorizar el sobregiro como administrador general.</div>
         <label class="kv"><span>Autorizo este egreso</span><input type="checkbox" data-field="authorize" ${f.authorize?'checked':''}></label>
         <div class="field"><label>Justificación (mínimo 10 caracteres)</label><textarea data-field="justification" rows="2"></textarea></div>`
      : `<div class="banner err">Saldo insuficiente (${money(fundBalance(fund))}). Se requiere autorización del administrador general.</div>`;
    box.querySelectorAll('[data-field]').forEach(el => el.addEventListener('input', () => { ui.form[el.dataset.field] = el.type==='checkbox'?el.checked:el.value; }));
  }
  function openTxDetail(id) {
    const t = S.transactions.find(x => x.id === id); if (!t) return;
    ui.sheet = sheetWrap('Detalle del movimiento', `
      <div class="row"><div class="grow bold" style="color:var(--navy)">${h(t.type==='INGRESO'?'Entrada':'Salida')}</div>
        <span class="badge ${t.status==='CONFIRMADO'?'':(t.status==='CORREGIDO'?'corr':'anul')}">${STATUS_LABEL[t.status]}</span></div>
      <div style="font-size:24px;font-weight:800" class="${t.status!=='CONFIRMADO'?'muted':(t.type==='INGRESO'?'green':'red')}">${t.status==='CONFIRMADO'?(t.type==='INGRESO'?'+':'−'):''}${money(t.amountCents)}</div>
      <div>${h(t.description)}</div>
      <div class="divider"></div>
      <div class="kv"><span>N.º movimiento</span><span>${h(t.number)}</span></div>
      <div class="kv"><span>Fecha</span><span>${isoToDisplay(t.date)}</span></div>
      <div class="kv"><span>Departamento / Fondo</span><span>${h(deptName(t.departmentId))} · ${h(fundName(t.fundId))}</span></div>
      <div class="kv"><span>Categoría</span><span>${h(t.categoryName||'—')}</span></div>
      <div class="kv"><span>Responsable</span><span>${h(t.responsibleName)}</span></div>
      ${t.beneficiary ? `<div class="kv"><span>Beneficiario</span><span>${h(t.beneficiary)}</span></div>` : ''}
      ${t.receiptNumber ? `<div class="kv"><span>N.° comprobante</span><span>${h(t.receiptNumber)}</span></div>` : ''}
      ${t.overspendAuthorizedBy ? `<div class="banner err">Sobregiro autorizado por ${h(t.overspendAuthorizedBy)}: ${h(t.overspendJustification)}</div>` : ''}
      ${t.status==='CONFIRMADO' ? `<div class="divider"></div><div class="btn-row">
        ${can('CORREGIR_MOVIMIENTOS') ? '<button class="btn sec" data-act="correct-tx" data-id="'+t.id+'">Corregir</button>' : ''}
        ${can('ANULAR_MOVIMIENTOS') ? '<button class="btn danger" data-act="reverse-tx" data-id="'+t.id+'">Anular</button>' : ''}
      </div>` : `<div class="banner">${t.status==='CORREGIDO' ? 'Movimiento corregido; el reemplazo es el que afecta el saldo.' : 'Movimiento anulado; conservado para trazabilidad.'}</div>`}
    `); render();
  }
  function openReverse(id) {
    ui.form = { reason:'' };
    ui.sheet = sheetWrap('Anular movimiento', `<div class="banner err">El movimiento quedará Anulado y dejará de afectar el saldo, pero no se elimina.</div>
      <div class="field"><label>Motivo de la anulación</label><textarea data-field="reason" rows="3" placeholder="Mínimo 5 caracteres"></textarea></div>
      <button class="btn solid-danger" data-act="confirm-reverse" data-id="${id}">Anular movimiento</button>`);
    render();
  }
  function openFundForm(id=null) {
    const f = id ? S.funds.find(x => x.id === id) : null;
    ui.form = { id, name:f?.name||'', description:f?.description||'', initialBalance:f?(f.initialBalanceCents/100).toFixed(2):'0.00', departmentId:f?.departmentId||(scopedDepts()[0]||''), status:f?.status||'ACTIVO' };
    const x = ui.form;
    ui.sheet = sheetWrap(f ? 'Editar fondo' : 'Nuevo fondo', `
      <div class="field"><label>Nombre</label><input data-field="name" value="${h(x.name)}"></div>
      <div class="field"><label>Departamento</label><select data-field="departmentId">${scopedDepts().map(d => `<option value="${d}" ${x.departmentId===d?'selected':''}>${h(deptName(d))}</option>`).join('')}</select></div>
      <div class="field"><label>Descripción (opcional)</label><input data-field="description" value="${h(x.description)}"></div>
      ${f ? '' : `<div class="field"><label>Saldo inicial (USD)</label><input data-field="initialBalance" inputmode="decimal" value="${h(x.initialBalance)}"></div>`}
      ${f ? `<div class="field"><label>Estado</label><select data-field="status"><option ${x.status==='ACTIVO'?'selected':''}>ACTIVO</option><option ${x.status==='INACTIVO'?'selected':''}>INACTIVO</option></select></div>` : ''}
      <button class="btn" data-act="save-fund">Guardar fondo</button>`);
    render();
  }
  function openManage(kind) {
    if (kind === 'depts') {
      ui.sheet = sheetWrap('Departamentos', `<div class="banner info">Los departamentos separan fondos y movimientos. Actualmente: ${S.departments.map(d=>h(d.name)).join(', ')}</div>
        <div class="field"><label>Nuevo departamento</label><input data-field="newName" placeholder="Nombre del departamento"></div>
        <button class="btn" data-act="add-dept">Agregar departamento</button>`);
    } else if (kind === 'cats') {
      ui.sheet = sheetWrap('Categorías', `
        <div class="title">Entradas</div>${S.categories.filter(c=>c.type==='INGRESO').map(c=>`<div class="kv"><span>${h(c.name)}</span><button class="chip ${c.active?'sel':''}" data-act="toggle-cat" data-id="${c.id}">${c.active?'Activa':'Inactiva'}</button></div>`).join('')}
        <div class="title">Salidas</div>${S.categories.filter(c=>c.type==='EGRESO').map(c=>`<div class="kv"><span>${h(c.name)}</span><button class="chip ${c.active?'sel':''}" data-act="toggle-cat" data-id="${c.id}">${c.active?'Activa':'Inactiva'}</button></div>`).join('')}
        <div class="field"><label>Nueva categoría</label><input data-field="newCat" placeholder="Nombre"></div>
        <div class="field"><label>Tipo</label><select data-field="newCatType"><option value="INGRESO">Entrada</option><option value="EGRESO">Salida</option></select></div>
        <button class="btn" data-act="add-cat">Agregar categoría</button>`);
    } else if (kind === 'periods') {
      const [s,e] = rangeFor('ANUAL');
      ui.form = { name:'Período '+todayISO().slice(0,4), start:s, end:e };
      ui.sheet = sheetWrap('Períodos financieros', `${S.periods.map(p => `<div class="kv"><span>${h(p.name)} (${isoToDisplay(p.startDate)} – ${isoToDisplay(p.endDate)})</span><span class="badge ${p.status==='ABIERTO'?'':'anul'}">${p.status}</span></div>`).join('')}
        <div class="divider"></div><div class="title">Nuevo período</div>
        <div class="field"><label>Nombre</label><input data-field="name" value="${h(ui.form.name)}"></div>
        <div class="field"><label>Desde</label><input type="date" data-field="start" value="${s}"></div>
        <div class="field"><label>Hasta</label><input type="date" data-field="end" value="${e}"></div>
        <button class="btn" data-act="add-period">Crear período abierto</button>`);
    } else if (kind === 'audit') {
      ui.sheet = sheetWrap('Auditoría (solo lectura)', S.audit.length ? S.audit.slice(0,60).map(a => `<div class="card small"><div class="bold">${h(a.action)}</div><div class="muted">${h(a.userName||'')} · ${new Date(a.createdAt).toLocaleString('es-SV')}</div>${a.reason?`<div>${h(a.reason)}</div>`:''}</div>`).join('') : '<p class="muted">Sin registros.</p>');
    } else if (kind === 'backups') {
      ui.form = { backupFile:null };
      ui.sheet = sheetWrap('Respaldos cifrados', `
        <div class="banner info">El respaldo incluye toda la información de este dispositivo, cifrada con AES-256-GCM y PBKDF2 (200 000 iteraciones). Guarde la frase: no se puede recuperar.</div>
        <div class="title">Crear respaldo</div>
        <div class="field"><label>Frase de respaldo (mínimo 8 caracteres)</label><input type="password" data-field="pass" value=""></div>
        <button class="btn" data-act="create-backup">Crear y descargar respaldo (.ravad)</button>
        <div class="divider"></div><div class="title">Restaurar respaldo</div>
        <div class="field"><label>Archivo .ravad</label><input type="file" data-field="backupFile" accept=".ravad,application/octet-stream"></div>
        <div class="field"><label>Frase de respaldo</label><input type="password" data-field="restorePhrase" value=""></div>
        <button class="btn danger" data-act="do-restore-sheet">Restaurar (reemplaza todos los datos)</button>`);
    } else if (kind === 'profile') {
      ui.form = { current:'', newPass:'', confirm:'', newPin:'' };
      ui.sheet = sheetWrap('Mi perfil y seguridad', `
        <div class="kv"><span>Nombre</span><span>${h(currentUser().fullName)}</span></div>
        <div class="divider"></div><div class="title">Cambiar contraseña</div>
        <div class="field"><label>Contraseña actual</label><input type="password" data-field="current"></div>
        <div class="field"><label>Nueva contraseña</label><input type="password" data-field="newPass"></div>
        <div class="field"><label>Confirmar nueva contraseña</label><input type="password" data-field="confirm"></div>
        <button class="btn" data-act="change-pass">Actualizar contraseña</button>
        <div class="divider"></div><div class="title">Cambiar o quitar PIN</div>
        <div class="field"><label>Nuevo PIN de 6 dígitos (vacío = quitar)</label><input type="password" inputmode="numeric" maxlength="6" data-field="newPin"></div>
        <button class="btn sec" data-act="change-pin">Guardar PIN</button>`);
    } else if (kind === 'about') {
      ui.sheet = sheetWrap('Acerca de RAVAD', `
        <div class="card"><div class="bold">RAVAD — Ríos de Agua Viva</div><div class="muted small">Versión PWA 1.0 · 100 % local y sin Internet</div></div>
        <div class="title">Nota legal</div><div class="banner">${h(LEGAL)}</div>
        <div class="title">Puntos a validar con contador o abogado tributario en El Salvador</div>
        <ul class="small muted">${[
          'Código Tributario: deberes formales, documentación y plazos de conservación.',
          'Ley de Impuesto sobre la Renta: tratamiento de entidades religiosas y retenciones.',
          'Libros contables: si la iglesia está obligada a contabilidad formal y libros legalizados.',
          'Documentos tributarios: esta app no emite DTE ni CCF.',
          'Protección de datos personales de miembros y proveedores.'
        ].map(x=>`<li>${x}</li>`).join('')}</ul>
        <p class="muted small">Nota: esta PWA guarda sus datos en este navegador/Dispositivo. No comparte la sincronización Wi-Fi de la app Android; para pasar datos use un respaldo.</p>`);
    }
    render();
  }

  // ---------- Eventos ----------
  document.addEventListener('click', async (e) => {
    const el = e.target.closest('[data-act]'); if (!el) return;
    const act = el.dataset.act, id = el.dataset.id, val = el.dataset.val;
    try {
      switch (act) {
        case 'clear-banner': clearBanner(); render(); break;
        case 'tab': ui.tab = el.dataset.tab; clearBanner(); render(); break;
        case 'close-sheet': ui.sheet = null; render(); break;
        case 'close-sheet-bg': if (e.target === el) { ui.sheet = null; render(); } break;
        case 'do-register': await register(ui.form); break;
        case 'do-login': await login(ui.form); break;
        case 'logout': logout(); break;
        case 'select-dept': selectDept(id); break;
        case 'ask-dept': openManage('select-dept'); ui.sheet = sheetWrap('Cambiar departamento', scopedDepts().map(d => `<button class="btn sec" data-act="select-dept" data-id="${d}">${h(deptName(d))}</button>`).join('')); render(); break;
        case 'new-tx': openTxForm(el.dataset.type); break;
        case 'form-type': openTxForm(val); break;
        case 'form-cat': ui.form.categoryId = val; render(); break;
        case 'save-tx': ui.form.authorize = document.querySelector('[data-field="authorize"]')?.checked || false;
          ui.form.justification = document.querySelector('[data-field="justification"]')?.value || ui.form.justification || '';
          submitTx(ui.form); break;
        case 'tx-detail': openTxDetail(id); break;
        case 'correct-tx': openTxForm('CORRECCION', id); break;
        case 'reverse-tx': openReverse(id); break;
        case 'confirm-reverse': reverseTx(id, ui.form.reason || document.querySelector('[data-field="reason"]')?.value || ''); break;
        case 'toggle-search': ui.filters.expanded = !ui.filters.expanded; if (!ui.filters.expanded) ui.filters = { q:'', type:null, category:null, status:null, expanded:false }; render(); break;
        case 'f-type': ui.filters.type = val || null; render(); break;
        case 'f-cat': {
          const cats = [...new Set(accessibleTx().map(t => t.categoryName).filter(Boolean))].sort();
          const i = cats.indexOf(ui.filters.category);
          ui.filters.category = i < 0 ? cats[0] : (i + 1 < cats.length ? cats[i+1] : null);
          render(); break;
        }
        case 'f-status': {
          const order = [null,'CONFIRMADO','CORREGIDO','ANULADO'];
          ui.filters.status = order[(order.indexOf(ui.filters.status) + 1) % order.length];
          render(); break;
        }
        case 'f-clear': ui.filters = { q:'', type:null, category:null, status:null, expanded:true }; render(); break;
        case 'new-fund': openFundForm(); break;
        case 'edit-fund': openFundForm(id); break;
        case 'save-fund': {
          const f = ui.form, name = (f.name||'').trim();
          if (name.length < 3) throw new Error('El nombre del fondo debe tener al menos 3 caracteres.');
          if (f.id) { const fund = S.funds.find(x=>x.id===f.id); fund.name = name; fund.description = (f.description||'').trim(); fund.status = f.status; audit('EDITAR_FONDO','FONDO',fund.id); }
          else { const initial = parseMoney(f.initialBalance || '0.00'); if (initial === null) throw new Error('Saldo inicial inválido.');
            S.funds.push({ id:uid(), churchId:S.church.id, departmentId:f.departmentId, name, description:(f.description||'').trim(), initialBalanceCents:initial, status:'ACTIVO', createdAt:Date.now(), updatedAt:Date.now() });
            audit('CREAR_FONDO','FONDO',name); }
          save(); ui.sheet = null; ui.banner = { msg:'Fondo guardado.', kind:'ok' }; render(); break;
        }
        case 'r-preset': { const [start,end] = rangeFor(val); ui.reportForm.start = start; ui.reportForm.end = end; ui.reportForm.preset = val; render(); break; }
        case 'r-generate': ui.report = buildReport(ui.reportForm); render(); break;
        case 'exp': {
          if (!ui.report) throw new Error('Primero genere el reporte.');
          const base = `RAVAD_${ui.reportForm.scope}_${ui.reportForm.start}_${ui.reportForm.end}`;
          const blob = el.dataset.fmt === 'pdf' ? window.RavadExport.exportPdf(ui.report)
            : el.dataset.fmt === 'xlsx' ? window.RavadExport.exportXlsx(ui.report)
            : window.RavadExport.exportCsv(ui.report);
          window.RavadExport.download(blob, base + '.' + el.dataset.fmt);
          ui.banner = { msg:'Reporte ' + el.dataset.fmt.toUpperCase() + ' descargado.', kind:'ok' }; render(); break;
        }
        case 'manage-depts': openManage('depts'); break;
        case 'manage-cats': openManage('cats'); break;
        case 'manage-periods': openManage('periods'); break;
        case 'open-audit': openManage('audit'); break;
        case 'open-backups': openManage('backups'); break;
        case 'open-profile': openManage('profile'); break;
        case 'open-about': openManage('about'); break;
        case 'add-dept': {
          const name = (document.querySelector('[data-field="newName"]')?.value||'').trim();
          if (name.length < 3 || S.departments.some(d => d.name.toLowerCase() === name.toLowerCase())) throw new Error('Nombre inválido o repetido.');
          const d = { id:uid(), churchId:S.church.id, name, description:'', status:'ACTIVO', createdAt:Date.now(), updatedAt:Date.now() };
          S.departments.push(d);
          if (isAdmin()) S.users.find(u=>u.id===currentUser().id).departments.push({ departmentId:d.id, role:'TESORERO' });
          S.funds.push({ id:uid(), churchId:S.church.id, departmentId:d.id, name:'Fondo general', description:'', initialBalanceCents:0, status:'ACTIVO', createdAt:Date.now(), updatedAt:Date.now() });
          audit('CREAR_DEPARTAMENTO','DEPARTAMENTO',d.id); save(); openManage('depts'); ui.banner = { msg:'Departamento creado.', kind:'ok' }; render(); break;
        }
        case 'toggle-cat': { const c = S.categories.find(x=>x.id===id); c.active = !c.active; save(); openManage('cats'); break; }
        case 'add-cat': {
          const name = (document.querySelector('[data-field="newCat"]')?.value||'').trim();
          const type = document.querySelector('[data-field="newCatType"]')?.value || 'INGRESO';
          if (name.length < 3) throw new Error('Nombre de categoría inválido.');
          S.categories.push({ id:uid(), churchId:S.church.id, name, type, active:true });
          save(); openManage('cats'); break;
        }
        case 'add-period': {
          const name = (document.querySelector('[data-field="name"]')?.value||'').trim();
          const start = document.querySelector('[data-field="start"]')?.value, end = document.querySelector('[data-field="end"]')?.value;
          if (name.length < 3 || !start || !end || start > end) throw new Error('Revise el nombre y el rango de fechas.');
          if (S.periods.some(p => p.status==='ABIERTO' && start <= p.endDate && end >= p.startDate)) throw new Error('El período se superpone con otro Abierto.');
          S.periods.push({ id:uid(), churchId:S.church.id, name, startDate:start, endDate:end, status:'ABIERTO', createdAt:Date.now(), updatedAt:Date.now() });
          audit('CREAR_PERIODO','PERIODO',name); save(); ui.sheet = null; ui.banner = { msg:'Período creado.', kind:'ok' }; render(); break;
        }
        case 'create-backup': {
          const phrase = document.querySelector('[data-field="pass"]')?.value || '';
          const blob = await createBackup(phrase);
          window.RavadExport.download(blob, 'RAVAD_respaldo_' + todayISO() + '.ravad');
          ui.banner = { msg:'Respaldo cifrado descargado.', kind:'ok' }; render(); break;
        }
        case 'do-restore-login':
        case 'do-restore-sheet': {
          const phrase = document.querySelector('[data-field="restorePhrase"]')?.value || ui.form.restorePhrase || '';
          const file = ui.form.backupFile;
          if (!file) throw new Error('Seleccione un archivo .ravad.');
          await restoreBackup(file, phrase); break;
        }
        case 'change-pass': {
          const cur = document.querySelector('[data-field="current"]')?.value||'';
          const np = document.querySelector('[data-field="newPass"]')?.value||'';
          const cp = document.querySelector('[data-field="confirm"]')?.value||'';
          const u = currentUser();
          if (!(await verifySecret(cur, u, 'password'))) throw new Error('Contraseña actual incorrecta.');
          if (np.length < 8 || !/[a-z]/i.test(np) || !/\d/.test(np)) throw new Error('La nueva contraseña debe tener al menos 8 caracteres con letras y números.');
          if (np !== cp) throw new Error('Las contraseñas no coinciden.');
          const p = await hashSecret(np); u.passwordHash = p.hash; u.passwordSalt = p.salt;
          audit('CAMBIAR_CONTRASENA','USUARIO',u.id); save(); ui.sheet = null; ui.banner = { msg:'Contraseña actualizada.', kind:'ok' }; render(); break;
        }
        case 'change-pin': {
          const pin = document.querySelector('[data-field="newPin"]')?.value||'';
          const u = currentUser();
          if (pin && !/^\d{6}$/.test(pin)) throw new Error('El PIN debe tener 6 dígitos o dejarlo vacío.');
          if (pin) { const p = await hashSecret(pin); u.pinHash = p.hash; u.pinSalt = p.salt; }
          else { u.pinHash = null; u.pinSalt = null; }
          audit('CAMBIAR_PIN','USUARIO',u.id); save(); ui.sheet = null; ui.banner = { msg:'PIN actualizado.', kind:'ok' }; render(); break;
        }
      }
    } catch (err) {
      ui.banner = { msg:err.message || 'Ocurrió un error', kind:'err' }; render();
      const sheet = document.querySelector('.sheet'); if (sheet) sheet.scrollTop = sheet.scrollHeight;
    }
  });
  document.addEventListener('change', (e) => {
    if (e.target.dataset.field) ui.form[e.target.dataset.field] = e.target.type === 'checkbox' ? e.target.checked : (e.target.type === 'file' ? e.target.files[0] : e.target.value);
    if (e.target.dataset.field === 'authorize') ui.form.authorize = e.target.checked;
    if (e.target.dataset.field === 'backupFile') ui.form.backupFile = e.target.files[0];
    if (e.target.dataset.field === 'fundId') { ui.form.fundId = e.target.value; updateOverspendBox(); }
    if (e.target.dataset.rfield === 'scope' || e.target.dataset.rfield === 'departmentId') { ui.reportForm[e.target.dataset.rfield] = e.target.value; ui.report = null; render(); }
  });
  document.addEventListener('input', (e) => {
    if (e.target.dataset.field === 'amount') updateOverspendBox();
  });

  // Registrar service worker para uso offline
  if ('serviceWorker' in navigator && (location.protocol === 'https:' || location.hostname === 'localhost')) {
    window.addEventListener('load', () => navigator.serviceWorker.register('sw.js').catch(() => {}));
  }
  render();
})();
