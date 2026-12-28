/**
 * Brivio versi web (PWA) untuk uji coba tanpa instal APK.
 * Alur, teks, dan logika layar mengikuti aplikasi Android v0.3.2-uji:
 * Beranda, Checklist, Review, Riwayat, Analisis, Barang, Ubah Aktivitas, dan layar pembuka.
 */
import { Apriori, FreqGroup, FrequencyScorer, HARI, RoutineTime, Thresholds, WeekdayPattern } from './reco.js';
import * as store from './store.js';
import { EMOJI_CHOICES, ItemSource, SessionStatus, SuggestionResponse, SuggestionType } from './store.js';
import { analyze, dashboard, itemStats, summaries } from './insights.js';

export const VERSION = '0.4-web';

// ======================================================================
// Utilitas
// ======================================================================
const $app = document.getElementById('app');
const $modal = document.getElementById('modal');

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const pct = (v) => `${Math.round(v * 100)}%`;
const tint = (key) => `tint-${(((Number(key) || 0) % 6) + 6) % 6}`;
const DAYS = ['Min', 'Sen', 'Sel', 'Rab', 'Kam', 'Jum', 'Sab'];
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'Mei', 'Jun', 'Jul', 'Agu', 'Sep', 'Okt', 'Nov', 'Des'];
const pad2 = (n) => String(n).padStart(2, '0');
const fmtDate = (t) => {
  const d = new Date(t);
  return `${DAYS[d.getDay()]}, ${d.getDate()} ${MONTHS[d.getMonth()]} ${d.getFullYear()} · ${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
};
const EPS = 1e-9;

/** Mode uji: buka dengan ?uji=1 supaya pengingat review muncul 1 menit (bukan 3 jam) untuk black-box testing. */
(() => {
  const q = new URLSearchParams(location.search).get('uji');
  if (q === '1') localStorage.setItem('brivio-uji', '1');
  if (q === '0') localStorage.removeItem('brivio-uji');
})();
const REVIEW_REMINDER_MS = (localStorage.getItem('brivio-uji') === '1' ? 1 : 180) * 60 * 1000;

const I = {
  home: '<path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/>',
  list: '<path d="M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z"/>',
  date: '<path d="M9 11H7v2h2v-2zm4 0h-2v2h2v-2zm4 0h-2v2h2v-2zm2-7h-1V2h-2v2H8V2H6v2H5c-1.11 0-1.99.9-1.99 2L3 20c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 16H5V9h14v11z"/>',
  chart: '<path d="M5 9.2h3V19H5zM10.6 5h2.8v14h-2.8zM16.2 13H19v6h-2.8z"/>',
  add: '<path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"/>',
  edit: '<path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"/>',
  play: '<path d="M8 5v14l11-7z"/>',
  back: '<path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/>',
  close: '<path d="M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/>',
  check: '<path d="M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z"/>',
  chevron: '<path d="M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"/>',
  delete: '<path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/>',
  search: '<path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/>',
  star: '<path d="M12 17.27 18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z"/>',
  starO: '<path d="m22 9.24-7.19-.62L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21 12 17.27 18.18 21l-1.63-7.03L22 9.24zM12 15.4l-3.76 2.27 1-4.28-3.32-2.88 4.38-.38L12 6.1l1.71 4.04 4.38.38-3.32 2.88 1 4.28L12 15.4z"/>',
};
const icon = (name) => `<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">${I[name]}</svg>`;

const badge = (emoji, key, size = 52, cls = null, style = '') =>
  `<div class="badge ${cls ?? tint(key)}" style="width:${size}px;height:${size}px;border-radius:${size * 0.3}px;font-size:${size * 0.5}px;${style}">${emoji}</div>`;

const pill = (text, kind = 'primary', extra = '') => `<span class="pill ${kind}" ${extra}>${esc(text)}</span>`;

function ring(progress, center, color, { size = 84, stroke = 10, small = false } = {}) {
  const r = (size - stroke) / 2;
  const c = 2 * Math.PI * r;
  const p = Math.max(0, Math.min(1, progress ?? 0));
  const arc = p > 0
    ? `<circle cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" stroke="${color}" stroke-width="${stroke}" stroke-linecap="round" stroke-dasharray="${c * p} ${c}" transform="rotate(-90 ${size / 2} ${size / 2})"/>`
    : '';
  return `<div class="ring ${small ? 'small' : ''}" style="width:${size}px;height:${size}px">
    <svg width="${size}" height="${size}"><circle cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" stroke="var(--surface-var)" stroke-width="${stroke}"/>${arc}</svg>
    <span>${esc(center)}</span></div>`;
}

const rcheck = (on, tertiary = false) => `<span class="rcheck ${on ? 'on' : ''} ${tertiary ? 'tertiary' : ''}">${on ? icon('check') : ''}</span>`;
const box = (on) => `<span class="box ${on ? 'on' : ''}">${on ? icon('check') : ''}</span>`;

function toast(text) {
  const el = document.createElement('div');
  el.className = 'toast';
  el.textContent = text;
  document.body.appendChild(el);
  setTimeout(() => el.remove(), 2600);
}

// ======================================================================
// Navigasi
// ======================================================================
const TABS = ['home', 'items', 'history', 'analysis'];
let route = parseRoute();
let lastKey = null;

function parseRoute() {
  const h = location.hash.replace(/^#\/?/, '');
  const [name, arg] = h.split('/');
  return { name: name || 'home', arg: arg ?? null };
}

function go(path, { replace = false } = {}) {
  const url = `#/${path}`;
  if (replace) history.replaceState(null, '', url);
  else history.pushState({ inApp: true }, '', url);
  onRoute();
}

function back() {
  if (history.state?.inApp) history.back();
  else go('home', { replace: true });
}

window.addEventListener('popstate', onRoute);
// Posisi gulir diatur sendiri oleh render(), bukan dipulihkan browser.
if ('scrollRestoration' in history) history.scrollRestoration = 'manual';

// Badge Netlify disisipkan setelah halaman dimuat; tandai <html> supaya area bawah diberi ruang.
const markBadge = () => document.documentElement.classList.toggle('has-badge', !!document.getElementById('nl-badge-frame'));
new MutationObserver(markBadge).observe(document.body, { childList: true });
markBadge();

function onRoute() {
  const prev = route;
  route = parseRoute();
  if (prev.name === 'checklist' && !(route.name === 'checklist' && route.arg === prev.arg)) ctxs.delete(Number(prev.arg));
  closeModal();
  render();
}

// ======================================================================
// Render
// ======================================================================
let renderQueued = false;
function scheduleRender() {
  if (renderQueued) return;
  renderQueued = true;
  queueMicrotask(() => {
    renderQueued = false;
    render();
  });
}
store.onChange(scheduleRender);

function render() {
  if (!store.meta().consentAt) {
    if (route.name !== 'onboarding') history.replaceState(null, '', '#/onboarding');
    route = { name: 'onboarding', arg: null };
  } else if (route.name === 'onboarding') {
    route = { name: 'home', arg: null };
    history.replaceState(null, '', '#/home');
  }
  const key = `${route.name}/${route.arg}`;
  const y = window.scrollY;
  const screen = SCREENS[route.name] ?? SCREENS.home;
  $app.innerHTML = screen(route.arg);
  window.scrollTo(0, key === lastKey ? y : 0);
  lastKey = key;
}

function tabbar(active) {
  const tabs = [
    ['home', 'Beranda', 'home'],
    ['items', 'Barang', 'list'],
    ['history', 'Riwayat', 'date'],
    ['analysis', 'Analisis', 'chart'],
  ];
  return `<nav class="tabbar"><div class="tabbar-inner">${tabs
    .map(([r, label, ic]) => `<button class="tab ${r === active ? 'active' : ''}" data-act="tab" data-to="${r}">${icon(ic)}<span>${label}</span></button>`)
    .join('')}</div></nav>`;
}

function topbar(title, actionsHtml = '') {
  return `<header class="topbar"><button class="icon-btn" data-act="back" aria-label="Kembali">${icon('back')}</button>
    <div class="title">${esc(title)}</div>${actionsHtml}</header>`;
}

// ======================================================================
// Dialog
// ======================================================================
let dlg = null; // status dialog yang sedang terbuka

function openModal(html, state = {}) {
  dlg = state;
  $modal.innerHTML = `<div class="scrim" data-act="${state.dismissable === false ? 'noop' : 'closeModal'}"><div class="dialog" data-act="noop" role="dialog">${html}</div></div>`;
  const first = $modal.querySelector('[data-autofocus]');
  if (first) setTimeout(() => first.focus(), 50);
}

function closeModal() {
  const onClose = dlg?.onClose;
  dlg = null;
  $modal.innerHTML = '';
  if (onClose) onClose();
}

function confirmDialog({ title, text, ok, cancel, onOk, onCancel }) {
  openModal(`<h2>${esc(title)}</h2><div class="muted">${esc(text)}</div>
    <div class="actions"><button class="btn text" data-act="dlgCancel">${esc(cancel)}</button><button class="btn" data-act="dlgOk">${esc(ok)}</button></div>`,
  { onOk, onCancel });
}

// ======================================================================
// Layar pembuka
// ======================================================================
const isStandalone = () => window.matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;
const isIOS = () => /iphone|ipad|ipod/i.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);

function onboardingScreen() {
  const step = (emoji, text, key) => `<div class="card pad-14 grow">${badge(emoji, key, 44)}<div class="t-label-l" style="margin-top:10px">${text}</div></div>`;
  const info = (emoji, text) => `<div class="row gap-10" style="align-items:flex-start"><span style="font-size:16px">${emoji}</span><div class="t-body-s muted">${text}</div></div>`;
  const iosNote = isIOS() && !isStandalone()
    ? info('📲', '<b>Pengguna iPhone:</b> pasang dulu ke Layar Utama (ikon Bagikan di Safari → Tambahkan ke Layar Utama), lalu buka Brivio dari ikon itu. Data di Safari dan di ikon tersimpan terpisah.')
    : '';
  return `<div class="screen" style="padding-top:calc(var(--safe-top) + 24px);gap:16px;padding-bottom:40px">
    <div class="logo" style="width:72px;height:72px;border-radius:22px;font-size:36px">🎒</div>
    <div><h1 class="h-large">Halo! Ini Brivio 👋</h1>
      <div class="t-body-l muted" style="margin-top:4px">Checklist barang yang makin pintar tiap kamu pakai.</div></div>
    <div class="row gap-10">${step('✅', 'Centang barang', 0)}${step('🚀', 'Tekan Berangkat', 1)}</div>
    <div class="row gap-10">${step('📝', 'Review singkat', 2)}${step('✨', 'Saran makin pas', 4)}</div>
    <div class="card pad col gap-12">
      <div class="t-title">Privasi kamu</div>
      ${info('🔒', 'Semua data tersimpan di HP kamu (di browser ini) dan tidak dikirim ke mana pun.')}
      ${info('📵', 'Tidak mengambil lokasi, kontak, foto, atau data pribadi lain.')}
      ${info('🌐', 'Selama uji coba, pakai satu browser yang sama dan jangan hapus data browser, supaya riwayatmu tidak hilang.')}
      ${iosNote}
      ${info('🎓', 'Brivio dibuat untuk penelitian pre-thesis Computer Science BINUS Semarang. Setelah mencoba, isi Google Form dari peneliti ya.')}
    </div>
    <button class="btn big" data-act="consent">Mulai pakai Brivio</button>
    <div class="t-label-s muted center">Brivio web v${VERSION}</div>
  </div>`;
}

// ======================================================================
// Beranda
// ======================================================================
let installPrompt = null;
window.addEventListener('beforeinstallprompt', (e) => {
  e.preventDefault();
  installPrompt = e;
  scheduleRender();
});
window.addEventListener('appinstalled', () => {
  installPrompt = null;
  scheduleRender();
});

function homeScreen() {
  const data = store.getDb();
  const d = dashboard(data);
  const hour = new Date().getHours();
  const greeting = hour >= 4 && hour <= 10 ? 'Selamat pagi ☀️' : hour >= 11 && hour <= 14 ? 'Selamat siang 🌤️' : hour >= 15 && hour <= 17 ? 'Selamat sore 🌇' : 'Selamat malam 🌙';
  const now = new Date();

  const header = `<div class="row" style="padding:12px 0 4px">
    <div class="logo">🎒</div>
    <div class="grow" style="margin-left:12px"><div class="wordmark">Brivio</div><div class="muted ellipsis">${greeting}</div></div>
    <div class="cal" style="margin-left:12px"><div class="top">${DAYS[now.getDay()].toUpperCase()}</div><div class="day">${now.getDate()}</div><div class="mon">${MONTHS[now.getMonth()].toUpperCase()}</div></div>
  </div>`;

  const tile = (label, value, caption, color) => `<div class="card stat"><div class="t-label muted ellipsis">${label}</div>
    <div class="v" style="color:${color}">${value}</div><div class="t-label-s muted ellipsis">${caption}</div></div>`;
  const stats = `<div class="row gap-10" style="align-items:stretch">
    ${tile('Minggu ini', d.sessionsThisWeek, `sesi · ${d.sessionsTotal} total`, 'var(--primary)')}
    ${tile('Kesiapan', d.avgReadiness != null ? pct(d.avgReadiness) : '–', '10 sesi terakhir', 'var(--success)')}
    ${tile('Terpakai', d.usageRate != null ? pct(d.usageRate) : '–', 'dari yg dibawa', 'var(--secondary)')}
  </div>`;

  const insight = d.insight
    ? `<div class="card pad row">${badge('💡', 3, 40)}<div style="margin-left:12px"><div class="t-label c-warning">Insight</div><div>${esc(d.insight)}</div></div></div>`
    : '';

  const progress = d.inProgress.map((p) => `<div class="card pad clickable" data-act="openChecklist" data-id="${p.session.id}">
      <div class="row"><div class="grow"><div class="t-label c-primary">Checklist belum selesai</div>
        <div class="t-title">${esc(p.session.label)}</div><div class="t-body-s">${p.carried} dari ${p.planned} barang siap</div></div>
        <button class="btn tonal" data-act="openChecklist" data-id="${p.session.id}">Lanjutkan</button></div>
      <div class="progress thin" style="margin-top:12px"><div style="width:${(p.readiness ?? 0) * 100}%"></div></div>
    </div>`).join('');

  const awaiting = store.awaitingUsage().map((s) => `<div class="card pad tertiary">
      <div class="t-title">${esc(s.label)} sudah selesai? 🏁</div>
      <div>Tandai barang yang dibawa tapi tidak terpakai, biar daftarmu makin pas.</div>
      <div class="row" style="justify-content:flex-end;margin-top:8px;gap:8px">
        <button class="btn text" data-act="skipUsage" data-id="${s.id}">Lewati</button>
        <button class="btn" data-act="openReview" data-id="${s.id}">Tandai</button></div>
    </div>`).join('');

  let install = '';
  if (!isStandalone() && !store.meta().installDismissed) {
    const how = installPrompt
      ? 'Biar bisa dibuka dari ikon seperti aplikasi biasa.'
      : isIOS()
        ? 'Di Safari, ketuk ikon Bagikan lalu pilih <b>Tambahkan ke Layar Utama</b>.'
        : 'Buka menu ⋮ di Chrome, lalu pilih <b>Tambahkan ke layar utama</b> atau <b>Instal aplikasi</b>.';
    install = `<div class="card pad row gap-12" style="align-items:flex-start">${badge('📲', 4, 40)}
      <div class="grow"><div class="t-title-s">Pasang Brivio di layar utama</div><div class="t-body-s muted" style="margin-top:2px">${how}</div>
      <div class="row gap-8" style="margin-top:8px">${installPrompt ? '<button class="btn small" data-act="install">Pasang</button>' : ''}
        <button class="btn text small" data-act="dismissInstall">Nanti</button></div></div></div>`;
  }

  const quick = `<button class="hero" data-act="quick">${badge('⚡', 0, 48, '', 'background:rgba(255,255,255,.22)')}
    <div class="grow"><div class="t-title">Quick Checklist</div><div class="t-body-s" style="opacity:.85">Buat kegiatan dadakan, tanpa ribet</div></div>
    <span style="width:24px;height:24px;display:flex">${icon('chevron')}</span></button>`;

  const acts = store.activeActivities();
  const cards = acts.map((a) => {
    const itemCount = data.activityItems.filter((l) => l.activityId === a.id).length;
    const sessionCount = store.sessionCountFor(a.id);
    return `<div class="card pad-14 clickable" data-act="start" data-id="${a.id}">
      <div class="row">${badge(esc(a.emoji), a.id)}
        <div class="grow" style="margin-left:14px"><div class="t-title">${esc(a.name)}</div>
          <div class="t-body-s muted">${itemCount} barang · ${sessionCount}× dipakai</div></div>
        <button class="icon-btn" data-act="editActivity" data-id="${a.id}" aria-label="Ubah ${esc(a.name)}">${icon('edit')}</button>
        <button class="icon-btn filled" data-act="start" data-id="${a.id}" aria-label="Mulai ${esc(a.name)}">${icon('play')}</button>
      </div>${learningStrip(sessionCount)}</div>`;
  }).join('');

  return `<main class="screen">${header}${stats}${insight}${progress}${awaiting}${morningCard()}${quick}${install}
    <h2 class="h-title">Aktivitas kamu</h2>
    ${acts.length ? cards : '<div class="muted">Belum ada aktivitas. Tekan tombol + Aktivitas untuk membuat.</div>'}
  </main>
  <button class="fab" data-act="newActivity">${icon('add')}Aktivitas</button>${tabbar('home')}`;
}

/**
 * v0.4 — Pengingat pagi di Beranda (versi web tidak punya notifikasi terjadwal tanpa server).
 * Muncul bila aktivitas punya jam berangkat rutin di hari ini, sekarang 2 jam sebelum s.d. 30 menit
 * sesudah jam itu, aktivitas belum dimulai hari ini, dan belum ditutup dengan "Nanti".
 */
function morningCard() {
  const t = new Date();
  const day = t.getDay();
  const nowMin = t.getHours() * 60 + t.getMinutes();
  const today = t.toDateString();
  const dis = store.meta().routineDismissed;
  const dismissedIds = dis?.date === today ? dis.ids : [];
  let best = null;
  for (const a of store.activeActivities()) {
    if (dismissedIds.includes(a.id) || store.startedToday(a.id)) continue;
    const usual = RoutineTime.usual(store.departureMinutesForActivityDay(a.id, day));
    if (usual == null || !RoutineTime.isDue(usual, nowMin)) continue;
    const dist = Math.abs(usual - nowMin);
    if (!best || dist < best.dist) best = { a, usual, dist };
  }
  if (!best) return '';
  const { a, usual } = best;
  // Barang khas hari ini (pola hari), kalau ada.
  const dayHist = store.historyForActivityDay(a.id, day, -1);
  const universe = new Set();
  dayHist.forEach((h) => h.used.forEach((x) => universe.add(x)));
  const wp = WeekdayPattern.find(dayHist, FrequencyScorer.score(store.historyForActivity(a.id, -1), universe))[0];
  const itemName = wp ? store.getItem(wp.itemId)?.name : null;
  const jam = `${pad2(Math.floor(usual / 60))}.${pad2(usual % 60)}`;
  const extra = itemName ? ` Jangan lupa <b>${esc(itemName)}</b>, tiap ${HARI[day]} kamu bawa ini.` : '';
  return `<div class="card pad row gap-12" style="align-items:flex-start">${badge('⏰', a.id, 40)}
    <div class="grow"><div class="t-label c-primary">Pengingat ${HARI[day]}</div>
      <div class="t-title">Mau ${esc(a.name)}? ${esc(a.emoji)}</div>
      <div class="t-body-s muted" style="margin-top:2px">Biasanya kamu berangkat sekitar ${jam}.${extra}</div>
      <div class="row gap-8" style="margin-top:8px"><button class="btn small" data-act="start" data-id="${a.id}">Mulai checklist</button>
        <button class="btn text small" data-act="dismissRoutine" data-id="${a.id}">Nanti</button></div></div></div>`;
}

function learningStrip(sessions) {
  const need = Thresholds.APRIORI_MIN_SESSIONS;
  const done = sessions >= need;
  const color = done ? 'var(--success)' : 'var(--primary)';
  const label = sessions < Thresholds.FREQ_MIN_SESSIONS
    ? `Pakai ${Thresholds.FREQ_MIN_SESSIONS - sessions}× lagi biar Brivio hafal`
    : sessions < need
      ? `Urutan hafal ✓ · saran ${need - sessions}× lagi`
      : '✨ Brivio sudah hafal kebiasaanmu di sini';
  const blocks = done ? '' : `<div class="blocks">${Array.from({ length: need }, (_, i) =>
    `<i style="background:${color};opacity:${i < sessions ? 1 : 0.22}"></i>`).join('')}</div>`;
  return `<div class="learn" style="background:color-mix(in srgb, ${color} 10%, transparent)">${blocks}
    <div class="t-label ellipsis" style="color:${color}">${label}</div></div>`;
}

function quickDialog() {
  openModal(`<h2>Quick Checklist</h2><div>📍 Mau ke mana? (opsional)</div>
    <input class="field" id="quickLabel" placeholder="mis. Kondangan" data-autofocus data-enter="quickStart" autocomplete="off">
    <div class="actions"><button class="btn text" data-act="closeModal">Batal</button><button class="btn" data-act="quickStart">Mulai</button></div>`);
}

// ======================================================================
// Checklist (port ChecklistViewModel + ChecklistScreen)
// ======================================================================
const ctxs = new Map();

function loadCtx(sessionId) {
  const s = store.getSession(sessionId);
  if (!s) return null;
  const activity = s.activityId != null ? store.getActivity(s.activityId) : null;
  // Sesi lama yang dibuka dari Riwayat hanya ditampilkan: tidak menghitung ulang skor,
  // tidak menimpa snapshot, dan tidak mencatat saran baru.
  const editable = s.status === SessionStatus.CHECKING;
  const useGlobal = s.isQuick || s.activityId == null;
  const hist = !editable ? [] : useGlobal ? store.historyAll(sessionId) : store.historyForActivity(s.activityId, sessionId);
  const n = editable ? hist.length : s.historySize;
  if (editable) store.setHistorySize(sessionId, n);
  const universe = new Set();
  hist.forEach((h) => h.carried.forEach((x) => universe.add(x)));
  store.sessionItems(sessionId).forEach((si) => universe.add(si.itemId));
  const scores = FrequencyScorer.score(hist, universe);
  // Transaksi Apriori = barang yang benar-benar dipakai (sama dengan dasar skor F).
  const rules = editable && Apriori.isActive(n) ? Apriori.rules(hist.map((h) => h.used)) : [];
  const personalized = editable && FrequencyScorer.isActive(n);
  if (personalized) store.saveScoreSnapshot(sessionId, scores);
  // v0.4 — pola per hari, hanya untuk aktivitas (bukan Quick Checklist).
  const day = new Date(s.startedAt).getDay();
  const weekday = editable && !useGlobal
    ? WeekdayPattern.find(store.historyForActivityDay(s.activityId, day, sessionId), scores)
    : [];
  return {
    sessionId,
    editable,
    n,
    scores,
    rules,
    personalized,
    aprioriActive: Apriori.isActive(n),
    isQuick: s.isQuick,
    activityId: s.activityId,
    title: activity?.name ?? s.label,
    emoji: activity?.emoji ?? '⚡',
    day,
    weekday,
    weekdayLogs: new Map(),
    dismissedWeekday: new Set(),
    aprioriLogs: new Map(),
    removeLogs: new Map(),
    quickLogs: new Map(),
    dismissedApriori: new Set(),
    dismissedRemove: new Set(),
  };
}

function getCtx(sessionId) {
  if (!ctxs.has(sessionId)) {
    const c = loadCtx(sessionId);
    if (!c) return null;
    ctxs.set(sessionId, c);
  }
  return ctxs.get(sessionId);
}

function buildChecklist(ctx) {
  const data = store.getDb();
  const sid = ctx.sessionId;
  const session = store.getSession(sid);
  const items = store.sessionItems(sid);
  const names = new Map(data.items.map((i) => [i.id, i.name]));
  // Barang yang dihapus di Kelola Barang tidak disarankan lagi.
  const archived = new Set(data.items.filter((i) => i.archived).map((i) => i.id));
  const byId = new Map(items.map((si) => [si.itemId, si]));
  const ordered = ctx.personalized ? FrequencyScorer.order(items.map((si) => si.itemId), ctx.scores).map((id) => byId.get(id)) : items;
  const rows = ordered.map((si) => ({
    itemId: si.itemId,
    name: names.get(si.itemId) ?? '?',
    carried: si.carried,
    source: si.source,
    score: ctx.personalized ? ctx.scores.get(si.itemId) ?? null : null,
  }));
  const inSession = new Set(items.map((si) => si.itemId));
  const checked = new Set(items.filter((si) => si.carried).map((si) => si.itemId));

  // Saran Apriori: "Bawa … juga?"
  const exclude = new Set([...ctx.dismissedApriori, ...archived]);
  const rule = Apriori.suggestionsFor(checked, ctx.rules, exclude)[0];
  let apriori = null;
  if (rule) {
    if (!ctx.aprioriLogs.has(rule.consequent)) {
      ctx.aprioriLogs.set(rule.consequent, store.logSuggestion({
        sessionId: sid,
        itemId: rule.consequent,
        type: SuggestionType.APRIORI,
        antecedent: [...rule.antecedent].sort((a, b) => a - b).join(';'),
        confidence: rule.confidence,
        lift: rule.lift,
      }));
    }
    apriori = {
      logId: ctx.aprioriLogs.get(rule.consequent),
      itemId: rule.consequent,
      itemName: names.get(rule.consequent) ?? '?',
      because: rule.antecedent.map((a) => names.get(a)).filter(Boolean),
      confidence: rule.confidence,
    };
  }

  // v0.4 — saran pola hari: "Tiap Jumat kamu bawa …". Satu saran, barang yang belum dicentang.
  let weekday = null;
  const wp = ctx.weekday.find((p) => !checked.has(p.itemId) && !archived.has(p.itemId)
    && !ctx.dismissedWeekday.has(p.itemId) && names.has(p.itemId));
  if (wp) {
    if (!ctx.weekdayLogs.has(wp.itemId)) {
      ctx.weekdayLogs.set(wp.itemId, store.logSuggestion({ sessionId: sid, itemId: wp.itemId, type: SuggestionType.WEEKDAY, confidence: wp.fDay }));
    }
    weekday = { logId: ctx.weekdayLogs.get(wp.itemId), itemId: wp.itemId, itemName: names.get(wp.itemId), usedDays: wp.usedDays, days: wp.days, dayName: HARI[ctx.day] };
  }

  // Saran hapus: barang yang sering dibawa tapi jarang dipakai (W ≥ 0,60).
  let remove = null;
  if (ctx.editable && ctx.personalized && !ctx.isQuick && ctx.activityId != null) {
    let best = null;
    for (const si of items) {
      const sc = ctx.scores.get(si.itemId);
      if (!sc || !sc.suggestRemove || ctx.dismissedRemove.has(sc.itemId)) continue;
      if (!best || sc.w > best.w) best = sc;
    }
    if (best) {
      if (!ctx.removeLogs.has(best.itemId)) {
        ctx.removeLogs.set(best.itemId, store.logSuggestion({ sessionId: sid, itemId: best.itemId, type: SuggestionType.REMOVE }));
      }
      remove = { logId: ctx.removeLogs.get(best.itemId), itemId: best.itemId, itemName: names.get(best.itemId) ?? '?', usedCount: best.usedCount, carriedCount: best.carriedCount };
    }
  }

  // Quick Checklist: barang yang paling sering dipakai di semua aktivitas.
  let quick = [];
  if (ctx.editable && ctx.isQuick && ctx.personalized) {
    quick = [...ctx.scores.values()]
      .filter((sc) => sc.f >= Thresholds.LOW - EPS && !inSession.has(sc.itemId) && !archived.has(sc.itemId) && names.has(sc.itemId))
      .sort((a, b) => b.f - a.f)
      .slice(0, Thresholds.QUICK_MAX_SUGGESTIONS)
      .map((sc) => {
        if (!ctx.quickLogs.has(sc.itemId)) {
          ctx.quickLogs.set(sc.itemId, store.logSuggestion({ sessionId: sid, itemId: sc.itemId, type: SuggestionType.QUICK }));
        }
        return { itemId: sc.itemId, name: names.get(sc.itemId) };
      });
  }

  return {
    status: session?.status ?? SessionStatus.CHECKING,
    rows,
    weekday,
    apriori,
    remove,
    quick,
    checkedCount: rows.filter((r) => r.carried).length,
    total: rows.length,
  };
}

function checklistScreen(arg) {
  const sid = Number(arg);
  const ctx = getCtx(sid);
  if (!ctx) return `${topbar('Checklist')}<div class="detail"><div class="empty"><div class="big">🤔</div><div class="t-title">Checklist tidak ditemukan</div></div></div>`;
  const st = buildChecklist(ctx);
  const readOnly = st.status !== SessionStatus.CHECKING;

  const info = ctx.isQuick && !ctx.personalized ? '⚡ Tambah barang yang mau dibawa'
    : ctx.isQuick ? '⚡ Saran dari semua aktivitasmu'
      : !ctx.personalized ? `🌱 ${Thresholds.FREQ_MIN_SESSIONS - ctx.n}× pakai lagi, urutan barang ikut kebiasaanmu`
        : !ctx.aprioriActive ? `📋 Urutan ikut kebiasaanmu · saran muncul ${Thresholds.APRIORI_MIN_SESSIONS - ctx.n}× lagi`
          : `💡 Urutan & saran dari ${ctx.n}× terakhir kamu pakai`;

  const sugg = (emoji, title, body, accept, dismissLabel, actA, actD, tertiaryCard) => `<div class="sugg ${tertiaryCard ? 'card tertiary' : 'card secondary'}">
      ${badge(emoji, 0, 40, '', 'background:var(--surface)')}
      <div class="grow"><div class="t-title-s">${esc(title)}</div><div class="t-label-s muted ellipsis">${esc(body)}</div></div>
      <button class="btn small" data-act="${actA}">${accept}</button>
      <button class="icon-btn" data-act="${actD}" aria-label="${dismissLabel}">${icon('close')}</button></div>`;

  let body = '';
  if (!readOnly) body += `<div>${pill(info)}</div>`;
  if (!readOnly && st.remove) {
    const r = st.remove;
    body += sugg('🗑️', `${r.itemName} jarang dipakai`, `Dipakai ${r.usedCount} dari ${r.carriedCount}× dibawa`, 'Hapus', 'Tetap simpan', 'acceptRemove', 'dismissRemove', true);
  }
  if (!readOnly && st.weekday) {
    const w = st.weekday;
    body += sugg('📅', `Tiap ${w.dayName} kamu bawa ${w.itemName}`, `Dipakai ${w.usedDays} dari ${w.days} ${w.dayName} terakhir · bawa juga?`, 'Tambah', 'Abaikan', 'acceptWeekday', 'dismissWeekday', false);
  }
  if (!readOnly && st.apriori) {
    const a = st.apriori;
    body += sugg('💡', `Bawa ${a.itemName} juga?`, `Biasanya ikut ${a.because.join(' + ')} · ${Math.floor(a.confidence * 100)}%`, 'Tambah', 'Abaikan', 'acceptApriori', 'dismissApriori', false);
  }
  if (!readOnly && ctx.isQuick && st.quick.length) {
    body += `<div style="padding:4px 0"><div class="t-label-l c-primary" style="margin-bottom:6px">Saran barang</div>
      <div class="row wrap gap-8">${st.quick.map((q) => `<button class="chip" data-act="acceptQuick" data-id="${q.itemId}">${icon('add')}${esc(q.name)}</button>`).join('')}</div>
      <div class="divider"></div></div>`;
  }
  const label = { SERING: 'Sering dibawa', KADANG: 'Kadang dibawa', JARANG: 'Lainnya' };
  let lastGroup = null;
  for (const row of st.rows) {
    const g = row.score?.group;
    if (ctx.personalized && g && g !== lastGroup) {
      lastGroup = g;
      body += `<div class="group-h">${label[g]}</div>`;
    }
    const count = row.score && row.score.sessions > 0 ? `<span class="t-label muted">${row.score.usedCount}/${row.score.sessions}</span>` : '';
    body += `<button class="check-row ${row.carried ? 'on' : ''}" ${readOnly ? 'disabled' : `data-act="toggle" data-id="${row.itemId}"`} role="checkbox" aria-checked="${row.carried}">
      ${rcheck(row.carried)}<span class="grow t-body-l name">${esc(row.name)}</span>${count}</button>`;
  }
  body += readOnly
    ? `<div style="margin-top:12px">${pill('✅ Checklist selesai', 'success')}</div>`
    : `<div><button class="btn text" data-act="addItem" style="margin-top:4px">${icon('add')}Tambah barang</button></div>`;

  let bottom = '';
  if (!readOnly) {
    const ready = st.total > 0 && st.checkedCount === st.total;
    const accent = ready ? 'var(--success)' : 'var(--primary)';
    const progress = st.total === 0 ? 0 : st.checkedCount / st.total;
    bottom = `<div class="bottombar"><div class="bottombar-inner">
      <div class="row"><div class="grow t-title">${ready ? 'Siap berangkat! 🎉' : `Kesiapan ${st.checkedCount}/${st.total}`}</div>
        <div class="t-title" style="color:${accent}">${Math.floor(progress * 100)}%</div></div>
      <div class="progress" style="margin:10px 0"><div style="width:${progress * 100}%;background:${accent}"></div></div>
      <button class="btn big" style="background:${accent}" data-act="depart" ${st.total > 0 ? '' : 'disabled'}>Berangkat</button>
    </div></div>`;
  }
  const actions = readOnly ? '' : '<button class="btn text" data-act="cancelChecklist">Batalkan</button>';
  return `${topbar(`${ctx.emoji} ${ctx.title}`, actions)}<main class="detail">${body}</main>${bottom}`;
}

function currentCtx() {
  return route.name === 'checklist' ? ctxs.get(Number(route.arg)) : null;
}

function doDepart() {
  const ctx = currentCtx();
  if (!ctx) return;
  if (ctx.personalized) store.saveScoreSnapshot(ctx.sessionId, ctx.scores);
  store.depart(ctx.sessionId);
  if (ctx.isQuick) saveQuickDialog(ctx);
  else back();
}

function addItemDialog(ctx) {
  const canSave = !ctx.isQuick && ctx.activityId != null;
  openModal(`<h2>Tambah barang</h2>
    <input class="field" id="addName" placeholder="Nama barang" data-autofocus data-in="addItemInput" data-enter="addItemOk" autocomplete="off">
    <div class="col" data-region="addMatches"></div>
    ${canSave ? `<div class="checkline" data-act="toggleDlgSave">${box(true)}<span>Simpan juga ke daftar aktivitas</span></div>` : ''}
    <div class="actions"><button class="btn text" data-act="closeModal">Batal</button><button class="btn" data-act="addItemOk" id="addOk" disabled>Tambah</button></div>`,
  { kind: 'addItem', save: canSave, canSave, ctx });
}

function saveQuickDialog(ctx) {
  const name = ctx.title !== 'Aktivitas mendadak' ? ctx.title : '';
  openModal(`<h2>Simpan sebagai aktivitas?</h2>
    <div>Kalau kegiatan ini bakal terulang, simpan supaya lain kali tinggal tekan.</div>
    <div><div class="field-label">Nama aktivitas</div><input class="field" id="sqName" value="${esc(name)}" data-in="sqInput" autocomplete="off"></div>
    ${emojiPicker(EMOJI_CHOICES[0])}
    <div class="actions"><button class="btn outline" data-act="sqSkip">${icon('close')}Tidak</button>
      <button class="btn" data-act="sqSave" id="sqOk" ${name.trim() ? '' : 'disabled'}>Simpan</button></div>`,
  { kind: 'saveQuick', emoji: EMOJI_CHOICES[0], ctx, dismissable: false });
}

function emojiPicker(selected) {
  return `<div class="emoji-grid">${EMOJI_CHOICES.map((e) => `<button class="emoji-opt ${e === selected ? 'on' : ''}" data-act="pickEmoji" data-e="${e}">${e}</button>`).join('')}</div>`;
}

// ======================================================================
// Review setelah kegiatan (port UsageScreen)
// ======================================================================
let review = null;

function reviewState(sid) {
  if (!review || review.sid !== sid) {
    review = { sid, unused: new Set(), forgotten: new Set(), forgottenNew: [], addToActivity: true, rating: null, note: '', newText: '' };
  }
  return review;
}

function reviewData(sid) {
  const s = store.getSession(sid);
  if (!s) return null;
  const names = new Map(store.getDb().items.map((i) => [i.id, i.name]));
  const rows = store.sessionItems(sid);
  return {
    s,
    items: rows.filter((r) => r.carried).map((r) => ({ itemId: r.itemId, name: names.get(r.itemId) ?? '?' })),
    notCarried: rows.filter((r) => !r.carried).map((r) => ({ itemId: r.itemId, name: names.get(r.itemId) ?? '?' })),
  };
}

function reviewScreen(arg) {
  const sid = Number(arg);
  const d = reviewData(sid);
  if (!d) return `${topbar('Review')}<div class="detail"><div class="empty"><div class="big">🤔</div><div class="t-title">Sesi tidak ditemukan</div></div></div>`;
  const rv = reviewState(sid);
  const planned = d.items.length + d.notCarried.length;

  let html = `<div class="card pad row">${ring(planned === 0 ? 0 : d.items.length / planned, `${d.items.length}/${planned}`, 'var(--success)', { size: 64, stroke: 7 })}
      <div style="margin-left:16px"><div class="t-title">Barang dibawa</div><div class="t-label-s muted">Isi seperlunya, semuanya opsional</div></div></div>`;

  html += `<div class="t-title" style="margin-top:16px">🎒 Tandai barang yang kepake</div><div class="t-body-s muted">Awalnya semua dianggap kepake, ganti ke "Nggak" kalau tadi nggak dipakai</div>`;
  if (!d.items.length) html += '<div class="muted">Tidak ada barang dibawa</div>';
  html += d.items.map((it) => {
    const unused = rv.unused.has(it.itemId);
    return `<div class="check-row ${unused ? 'unused-on' : ''}" style="margin:3px 0">
      <span class="grow t-body-l">${esc(it.name)}</span>
      <span class="seg" role="radiogroup" aria-label="${esc(it.name)}">
        <button class="${unused ? '' : 'on'}" data-act="setUsed" data-id="${it.itemId}" data-v="1" role="radio" aria-checked="${!unused}">Kepake</button>
        <button class="${unused ? 'on no' : ''}" data-act="setUsed" data-id="${it.itemId}" data-v="0" role="radio" aria-checked="${unused}">Nggak</button>
      </span></div>`;
  }).join('');

  html += `<div class="divider"></div><div class="t-title" style="margin-top:8px">😬 Ada yang ketinggalan?</div>`;
  if (d.notCarried.length) {
    html += `<div class="t-body-s muted">Dari checklist yang nggak dibawa:</div>
      <div class="row wrap gap-8" style="margin:4px 0">${d.notCarried.map((nc) => `<button class="chip ${rv.forgotten.has(nc.itemId) ? 'on' : ''}" data-act="toggleForgotten" data-id="${nc.itemId}">${rv.forgotten.has(nc.itemId) ? icon('check') : ''}${esc(nc.name)}</button>`).join('')}</div>`;
  }
  html += `<div class="t-body-s muted" style="margin-top:4px">Atau barang lain:</div>
    <div class="row gap-8"><input class="field grow" id="forgotInput" placeholder="mis. Payung" value="${esc(rv.newText)}" data-in="forgotInput" data-enter="addForgotten" autocomplete="off">
      <button class="icon-btn" data-act="addForgotten" aria-label="Tambah barang ketinggalan">${icon('add')}</button></div>
    <div class="col" data-region="forgotMatches">${forgotMatches(d, rv)}</div>`;
  if (rv.forgottenNew.length) {
    html += `<div class="row wrap gap-8" style="margin-top:4px">${rv.forgottenNew.map((n, i) => `<button class="chip on" data-act="removeForgottenNew" data-i="${i}">${esc(n)}  ✕</button>`).join('')}</div>`;
  }
  if (d.s.activityId != null && (rv.forgotten.size || rv.forgottenNew.length)) {
    html += `<div class="checkline" data-act="toggleAddToActivity">${box(rv.addToActivity)}<span>Masukkan ke daftar ${esc(d.s.label)}</span></div>`;
  }

  const ratingText = ['Ketuk bintang untuk menilai', 'Banyak yang kurang', 'Kurang siap', 'Cukup', 'Siap', 'Sangat siap'][rv.rating ?? 0];
  html += `<div class="divider"></div><div class="t-title" style="margin-top:8px">⭐ Seberapa siap tadi?</div>
    <div class="stars">${[1, 2, 3, 4, 5].map((v) => `<button class="star ${(rv.rating ?? 0) >= v ? 'on' : ''}" data-act="rate" data-v="${v}" aria-label="Nilai ${v}">${icon((rv.rating ?? 0) >= v ? 'star' : 'starO')}</button>`).join('')}</div>
    <div class="t-body-s muted">${ratingText}</div>
    <div style="margin-top:12px"><div class="field-label">Catatan (opsional)</div><textarea class="field" id="reviewNote" rows="2" data-in="reviewNote">${esc(rv.note)}</textarea></div>`;

  const bottom = `<div class="bottombar"><div class="bottombar-inner row gap-12">
    <button class="btn big outline" data-act="reviewSkip">Lewati</button><button class="btn big" data-act="reviewSave">Simpan review</button></div></div>`;
  return `${topbar(`Review: ${d.s.label}`)}<main class="detail" style="padding-bottom:calc(110px + var(--safe-bottom))">${html}</main>${bottom}`;
}

function forgotMatches(d, rv) {
  const q = rv.newText.trim().toLowerCase();
  if (!q) return '';
  const taken = new Set([...rv.forgottenNew, ...d.items.map((i) => i.name)].map((x) => x.toLowerCase()));
  return store.catalogNames()
    .filter((n) => n.toLowerCase().includes(q) && !taken.has(n.toLowerCase()))
    .slice(0, 4)
    .map((m) => `<button class="match" data-act="addForgottenName" data-name="${esc(m)}">+ ${esc(m)}</button>`)
    .join('');
}

/** Tambah barang ketinggalan yang tidak ada di checklist. */
function addForgottenName(raw) {
  const name = raw.trim();
  const rv = review;
  const d = reviewData(rv.sid);
  if (!name || rv.forgottenNew.some((n) => n.toLowerCase() === name.toLowerCase())) return false;
  const existing = [...d.notCarried, ...d.items].find((x) => x.name.toLowerCase() === name.toLowerCase());
  if (existing) {
    if (d.notCarried.some((x) => x.itemId === existing.itemId)) rv.forgotten.add(existing.itemId);
    return true;
  }
  rv.forgottenNew.push(name);
  return true;
}

// ======================================================================
// Riwayat
// ======================================================================
const QUICK_FILTER = -2;
let historyFilter = null;

function historyScreen() {
  const data = store.getDb();
  const activities = new Map(data.activities.map((a) => [a.id, a]));
  const all = [...summaries(data).values()]
    .filter((x) => x.finished)
    .sort((a, b) => (b.session.startedAt - a.session.startedAt) || (b.session.id - a.session.id));
  const filters = [[null, 'Semua']];
  [...new Set(all.map((x) => x.session.activityId).filter((x) => x != null))].forEach((id) => {
    const a = activities.get(id);
    if (a) filters.push([id, `${a.emoji} ${a.name}`]);
  });
  if (all.some((x) => x.session.activityId == null)) filters.push([QUICK_FILTER, '⚡ Quick']);
  const valid = filters.some(([id]) => id === historyFilter) ? historyFilter : null;
  const entries = all.filter((x) => valid == null || (valid === QUICK_FILTER ? x.session.activityId == null : x.session.activityId === valid));

  const chips = filters.length > 1
    ? `<div class="hscroll">${filters.map(([id, label]) => `<button class="chip ${valid === id ? 'on' : ''}" data-act="historyFilter" data-id="${id ?? ''}">${valid === id ? icon('check') : ''}${esc(label)}</button>`).join('')}</div>`
    : '';
  const fact = (e, v) => `<span class="fact">${e}${v ? ` ${esc(v)}` : ''}</span>`;
  const cards = entries.map((sm) => {
    const s = sm.session;
    const emoji = s.activityId != null ? activities.get(s.activityId)?.emoji ?? '📋' : s.isQuick ? '⚡' : '📋';
    const awaiting = s.status === SessionStatus.AWAITING_USAGE;
    const tag = awaiting ? pill('Review', 'tertiary') : !s.usageConfirmed ? pill('Dilewati', 'muted') : '';
    const v = sm.readiness ?? 0;
    return `<div class="card pad-14 row clickable" data-act="${awaiting ? 'openReview' : 'openChecklist'}" data-id="${s.id}">
      ${badge(esc(emoji), s.activityId ?? 0, 46)}
      <div class="grow" style="margin-left:12px">
        <div class="row gap-8"><span class="t-title ellipsis">${esc(s.label)}</span>${tag}</div>
        <div class="t-label-s muted">${fmtDate(s.departedAt ?? s.startedAt)}</div>
        <div class="row wrap gap-6" style="margin-top:8px">${fact('✅', `${sm.carried}/${sm.planned} dibawa`)}${sm.used != null ? fact('🎒', `${sm.used} dipakai`) : ''}${sm.forgotten > 0 ? fact('😬', `${sm.forgotten} lupa`) : ''}${s.rating != null ? fact('⭐', `${s.rating}/5`) : ''}${s.note ? fact('💬', 'catatan') : ''}</div>
      </div>
      ${ring(v, pct(v), v >= 0.999 ? 'var(--success)' : 'var(--primary)', { size: 44, stroke: 4, small: true })}
    </div>`;
  }).join('');
  const empty = entries.length ? '' : '<div class="empty"><div class="big">🗓️</div><div class="t-title" style="margin-top:8px">Belum ada riwayat</div></div>';
  return `<main class="screen" style="padding-top:calc(var(--safe-top) + 12px);gap:10px">${chips}${empty}${cards}</main>${tabbar('history')}`;
}

// ======================================================================
// Analisis
// ======================================================================
let analysisFilter = null;

function analysisScreen() {
  const data = store.getDb();
  const activities = store.activeActivities();
  const valid = activities.some((a) => a.id === analysisFilter) ? analysisFilter : null;
  const a = analyze(data, valid);
  const chips = `<div class="hscroll"><button class="chip ${valid == null ? 'on' : ''}" data-act="analysisFilter" data-id="">${valid == null ? icon('check') : ''}Semua</button>${activities
    .map((x) => `<button class="chip ${valid === x.id ? 'on' : ''}" data-act="analysisFilter" data-id="${x.id}">${valid === x.id ? icon('check') : ''}${esc(x.emoji)} ${esc(x.name)}</button>`).join('')}</div>`;
  if (a.sessionCount === 0) {
    return `<main class="screen" style="padding-top:calc(var(--safe-top) + 12px)">${chips}
      <div class="empty"><div class="big">📊</div><div class="t-title" style="margin-top:8px">Belum ada data</div><div class="muted">Selesaikan satu checklist dulu, ya</div></div></main>${tabbar('analysis')}`;
  }
  const scope = valid == null ? `Semua aktivitas · ${Thresholds.QUICK_WINDOW} sesi terakhir` : `${Thresholds.WINDOW} sesi terakhir`;
  const section = (title, emoji, hint, content) => `<div class="card pad-18">
    <div class="row"><span style="font-size:18px">${emoji}</span><span class="t-title" style="margin-left:8px">${title}</span></div>
    ${hint ? `<div class="t-label-s muted" style="margin-top:2px">${hint}</div>` : ''}<div style="margin-top:14px">${content}</div></div>`;

  const rating = a.avgRating != null ? a.avgRating.toFixed(1).replace('.', ',') : '–';
  const summary = section('Ringkasan', '📊', scope, `<div class="row" style="justify-content:space-between">
      <div class="col center" style="align-items:center">${ring(a.avgReadiness, a.avgReadiness != null ? pct(a.avgReadiness) : '–', 'var(--success)')}<div class="t-label muted" style="margin-top:6px">Kesiapan</div></div>
      <div class="col center" style="align-items:center">${ring(a.usageRate, a.usageRate != null ? pct(a.usageRate) : '–', 'var(--secondary)')}<div class="t-label muted" style="margin-top:6px">Terpakai</div></div>
      <div class="col center" style="align-items:center">${ring(a.avgRating != null ? a.avgRating / 5 : null, rating, 'var(--warning)')}<div class="t-label muted" style="margin-top:6px">Nilai ★</div></div>
    </div>
    <div class="row wrap gap-8" style="margin-top:14px">${pill(`${a.sessionCount} sesi`)}${pill(`${a.confirmedCount} direview`)}${a.forgottenTotal > 0 ? pill(`${a.forgottenTotal} ketinggalan`, 'danger') : ''}</div>`);

  let trend = '';
  if (a.readinessTrend.length >= 2) {
    const vals = a.readinessTrend;
    const avgV = vals.reduce((x, y) => x + y, 0) / vals.length;
    trend = section('Tren kesiapan', '📈', 'Per sesi, lama → baru', `<div class="colchart">${vals.map((v, i) => `<div class="c"><div class="tr"><div style="height:${Math.max(0.03, Math.min(1, v)) * 100}%;background:${v >= 0.999 ? 'var(--success)' : 'var(--primary)'}"></div></div><div class="n">${i + 1}</div></div>`).join('')}</div>
      <div class="row gap-8" style="margin-top:10px">${pill(`Terakhir ${pct(vals[vals.length - 1])}`)}${pill(`Rata-rata ${pct(avgV)}`, 'muted')}</div>`);
  }

  const gc = { SERING: 'var(--primary)', KADANG: 'var(--secondary)', JARANG: 'var(--outline)' };
  const bar = (label, frac, value, color) => `<div class="bar-row"><div class="label">${esc(label)}</div>
    <div class="track"><div style="width:${Math.max(0.04, Math.min(1, frac)) * (frac > 0 ? 100 : 0)}%;background:${color}"></div></div>
    <div class="val" style="color:${color}">${value}</div></div>`;
  const items = section('Seberapa sering dipakai', '🎒', null, `<div class="legend"><span><i style="background:${gc.SERING}"></i>Sering</span><span><i style="background:${gc.KADANG}"></i>Kadang</span><span><i style="background:${gc.JARANG}"></i>Jarang</span></div>
    ${a.items.length ? '' : '<div class="muted">Belum ada data barang</div>'}
    ${a.items.map((p) => bar(p.suggestRemove ? `🗑️ ${p.name}` : p.name, p.f, pct(p.f), gc[p.group])).join('')}
    ${a.items.some((p) => p.suggestRemove) ? '<div class="t-label-s muted" style="margin-top:6px">🗑️ sering dibawa tapi jarang dipakai</div>' : ''}`);

  let forgot = '';
  if (a.mostForgotten.length) {
    const max = Math.max(1, ...a.mostForgotten.map(([, c]) => c));
    forgot = section('Sering ketinggalan', '😬', null, a.mostForgotten.map(([n, c]) => bar(n, c / max, `${c}×`, 'var(--danger)')).join(''));
  }
  return `<main class="screen" style="padding-top:calc(var(--safe-top) + 12px)">${chips}${summary}${trend}${items}${forgot}</main>${tabbar('analysis')}`;
}

// ======================================================================
// Barang
// ======================================================================
let itemQuery = '';

function itemsScreen() {
  const data = store.getDb();
  const stats = itemStats(data);
  return `<main class="screen" style="padding:calc(var(--safe-top) + 12px) 16px 110px;gap:8px">
    <div class="search-wrap">${icon('search')}<input class="field search" placeholder="Cari barang" value="${esc(itemQuery)}" data-in="itemSearch" autocomplete="off"></div>
    <div class="t-label muted" style="margin:2px 0 0 4px">${stats.length} barang</div>
    <div class="col gap-8" data-region="itemList">${itemList(stats)}</div>
  </main><button class="fab" data-act="newItem">${icon('add')}Barang</button>${tabbar('items')}`;
}

function itemList(stats = itemStats(store.getDb())) {
  const acts = new Map(store.activeActivities().map((a) => [a.id, a.emoji]));
  const q = itemQuery.trim().toLowerCase();
  const shown = stats.filter((s) => !q || s.name.toLowerCase().includes(q));
  if (!shown.length) return `<div class="muted">${q ? `Tidak ada barang bernama "${esc(itemQuery)}".` : 'Belum ada barang.'}</div>`;
  return shown.map((it) => {
    const emojis = it.activityIds.map((id) => acts.get(id)).filter(Boolean);
    const rate = it.carried === 0 ? null : it.used / it.carried;
    const right = rate == null
      ? pill('Belum dibawa', 'muted')
      : `<div class="col" style="width:76px;align-items:flex-end"><div class="t-title c-primary">${pct(rate)}</div>
          <div class="progress thin" style="width:100%;margin-top:4px"><div style="width:${Math.min(1, rate) * 100}%"></div></div>
          <div class="t-label-s muted" style="margin-top:2px;white-space:nowrap">${it.used}/${it.carried} dipakai</div></div>`;
    return `<div class="card row clickable" style="padding:12px 16px" data-act="editItem" data-id="${it.itemId}">
      <div class="grow"><div class="t-title">${esc(it.name)}</div>
        <div class="row gap-8" style="margin-top:4px"><span style="font-size:14px">${emojis.length ? emojis.map(esc).join(' ') : '—'}</span>${it.forgotten > 0 ? pill(`😬 ${it.forgotten}`, 'danger') : ''}</div></div>
      ${right}</div>`;
  }).join('');
}

function itemDialog(itemId) {
  const stat = itemId != null ? itemStats(store.getDb()).find((s) => s.itemId === itemId) : null;
  const selected = new Set(stat?.activityIds ?? []);
  const acts = store.activeActivities();
  openModal(`<h2>${stat ? 'Ubah barang' : 'Barang baru'}</h2>
    <div><div class="field-label">Nama barang</div><input class="field" id="itemName" value="${esc(stat?.name ?? '')}" data-in="itemNameInput" data-enter="itemSave" autocomplete="off" ${stat ? '' : 'data-autofocus'}>
      <div class="field-error" id="itemErr" hidden></div></div>
    <div class="t-title-s">Dibawa untuk aktivitas</div>
    <div class="col">${acts.map((a) => `<div class="checkline" data-act="toggleItemAct" data-id="${a.id}">${box(selected.has(a.id))}<span>${esc(a.emoji)} ${esc(a.name)}</span></div>`).join('')}</div>
    ${stat ? '<div><button class="btn danger-text" data-act="itemDelete">Hapus barang</button></div>' : ''}
    <div class="actions"><button class="btn text" data-act="closeModal">Batal</button><button class="btn" data-act="itemSave" id="itemOk" ${stat ? '' : 'disabled'}>Simpan</button></div>`,
  { kind: 'item', itemId, selected, name: stat?.name ?? '' });
}

// ======================================================================
// Ubah / buat aktivitas
// ======================================================================
let edit = null;

function editState(arg) {
  const id = arg === 'new' ? null : Number(arg);
  if (!edit || edit.key !== arg) {
    const a = id != null ? store.getActivity(id) : null;
    edit = {
      key: arg,
      id,
      isNew: id == null,
      name: a?.name ?? '',
      emoji: a?.emoji ?? EMOJI_CHOICES[0],
      items: a ? store.itemsOf(id).map((i) => i.name) : [],
      newItem: '',
    };
  }
  return edit;
}

function editScreen(arg) {
  const e = editState(arg);
  const actions = e.isNew ? '' : `<button class="icon-btn" data-act="deleteActivity" aria-label="Hapus aktivitas" style="color:var(--on-bg)">${icon('delete')}</button>`;
  return `${topbar(e.isNew ? 'Aktivitas baru' : 'Ubah aktivitas', actions)}
  <main class="detail" style="padding:16px 16px calc(110px + var(--safe-bottom));gap:4px">
    <div><div class="field-label">Nama aktivitas</div><input class="field" id="actName" value="${esc(e.name)}" data-in="actName" autocomplete="off"></div>
    <div style="margin:12px 0">${emojiPicker(e.emoji)}</div>
    <div class="t-title-s">Barang yang dibawa</div>
    <div class="row gap-8" style="margin-top:4px"><input class="field grow" id="newItem" placeholder="mis. Payung" value="${esc(e.newItem)}" data-in="newItem" data-enter="addEditItem" autocomplete="off">
      <button class="icon-btn" data-act="addEditItem" aria-label="Tambah barang">${icon('add')}</button></div>
    <div class="col" data-region="editMatches">${editMatches()}</div>
    <div class="col" style="margin-top:8px" data-region="editItems">${editItems()}</div>
  </main>
  <div class="bottombar"><div class="bottombar-inner"><button class="btn big" data-act="saveActivity" id="saveAct" ${e.name.trim() ? '' : 'disabled'}>Simpan</button></div></div>`;
}

function editMatches() {
  const q = edit.newItem.trim().toLowerCase();
  if (!q) return '';
  const existing = new Set(edit.items.map((x) => x.toLowerCase()));
  return store.catalogNames()
    .filter((n) => n.toLowerCase().includes(q) && !existing.has(n.toLowerCase()))
    .slice(0, 5)
    .map((m) => `<button class="match" data-act="addEditItemName" data-name="${esc(m)}">+ ${esc(m)}</button>`)
    .join('');
}

function editItems() {
  if (!edit.items.length) return '<div class="muted">Belum ada barang.</div>';
  return edit.items.map((n, i) => `<div class="list-line"><span class="t-body-l">${esc(n)}</span>
    <button class="icon-btn" data-act="removeEditItem" data-i="${i}" aria-label="Hapus ${esc(n)}">${icon('close')}</button></div>`).join('');
}

function addEditItem(raw) {
  const name = raw.trim();
  if (!name || edit.items.some((x) => x.toLowerCase() === name.toLowerCase())) return false;
  edit.items.push(name);
  return true;
}

function refreshRegion(name, html) {
  const el = document.querySelector(`[data-region="${name}"]`);
  if (el) el.innerHTML = html;
}

// ======================================================================
// Pengingat review (pengganti notifikasi Android)
// ======================================================================
function checkReviewPrompt() {
  if (!store.meta().consentAt || dlg || document.hidden) return;
  if (!TABS.includes(route.name)) return;
  const prompted = store.meta().promptedReview ?? [];
  const due = store.awaitingUsage().find((s) => s.departedAt && Date.now() - s.departedAt >= REVIEW_REMINDER_MS && !prompted.includes(s.id));
  if (!due) return;
  store.markReviewPrompted(due.id);
  confirmDialog({
    title: `${due.label} sudah selesai? 🏁`,
    text: 'Isi review singkat: barang mana yang kepakai dan yang ketinggalan.',
    ok: 'Isi review',
    cancel: 'Nanti',
    onOk: () => go(`review/${due.id}`),
  });
}
setInterval(checkReviewPrompt, 30 * 1000);
document.addEventListener('visibilitychange', () => {
  if (!document.hidden) {
    render();
    checkReviewPrompt();
  }
});

// ======================================================================
// Aksi
// ======================================================================
const actions = {
  noop() {},
  closeModal,
  back,
  tab: (d) => go(d.to, { replace: true }),
  dlgOk() {
    const fn = dlg?.onOk;
    dlg = null;
    $modal.innerHTML = '';
    fn?.();
  },
  dlgCancel() {
    const fn = dlg?.onCancel;
    dlg = null;
    $modal.innerHTML = '';
    fn?.();
  },

  consent() {
    store.setConsent();
    store.ensureTemplates();
    navigator.storage?.persist?.().catch(() => {});
    go('home', { replace: true });
  },

  // --- Beranda ---
  start: (d) => go(`checklist/${store.startSession(Number(d.id))}`),
  openChecklist: (d) => go(`checklist/${d.id}`),
  openReview: (d) => go(`review/${d.id}`),
  skipUsage: (d) => store.skipUsage(Number(d.id)),
  editActivity: (d) => go(`edit/${d.id}`),
  newActivity: () => go('edit/new'),
  quick: quickDialog,
  quickStart() {
    const label = document.getElementById('quickLabel')?.value ?? '';
    closeModal();
    go(`checklist/${store.startQuickSession(label)}`);
  },
  async install() {
    if (!installPrompt) return;
    installPrompt.prompt();
    await installPrompt.userChoice.catch(() => null);
    installPrompt = null;
    render();
  },
  dismissInstall() {
    store.setMeta('installDismissed', true);
  },
  dismissRoutine(d) {
    const today = new Date().toDateString();
    const cur = store.meta().routineDismissed;
    const ids = cur?.date === today ? cur.ids : [];
    store.setMeta('routineDismissed', { date: today, ids: [...ids, Number(d.id)] });
  },

  // --- Checklist ---
  toggle(d) {
    const ctx = currentCtx();
    const id = Number(d.id);
    const si = store.sessionItems(ctx.sessionId).find((x) => x.itemId === id);
    store.setCarried(ctx.sessionId, id, !si.carried);
  },
  acceptApriori() {
    const ctx = currentCtx();
    const sug = buildChecklist(ctx).apriori;
    if (!sug) return;
    store.respondSuggestion(sug.logId, SuggestionResponse.ACCEPTED);
    ctx.dismissedApriori.add(sug.itemId);
    store.addItemToSession(ctx.sessionId, sug.itemId, ItemSource.APRIORI, true);
    if (ctx.activityId != null && !ctx.isQuick && !store.itemsOf(ctx.activityId).some((i) => i.id === sug.itemId)) {
      store.addItemToActivity(ctx.activityId, sug.itemId);
    }
  },
  acceptWeekday() {
    const ctx = currentCtx();
    const sug = buildChecklist(ctx).weekday;
    if (!sug) return;
    store.respondSuggestion(sug.logId, SuggestionResponse.ACCEPTED);
    ctx.dismissedWeekday.add(sug.itemId);
    // Khas hari tertentu: hanya masuk checklist hari ini, tidak ditambahkan permanen ke aktivitas.
    store.addItemToSession(ctx.sessionId, sug.itemId, ItemSource.WEEKDAY, true);
  },
  dismissWeekday() {
    const ctx = currentCtx();
    const sug = buildChecklist(ctx).weekday;
    if (!sug) return;
    ctx.dismissedWeekday.add(sug.itemId);
    store.respondSuggestion(sug.logId, SuggestionResponse.IGNORED);
  },
  dismissApriori() {
    const ctx = currentCtx();
    const sug = buildChecklist(ctx).apriori;
    if (!sug) return;
    ctx.dismissedApriori.add(sug.itemId);
    store.respondSuggestion(sug.logId, SuggestionResponse.IGNORED);
  },
  acceptRemove() {
    const ctx = currentCtx();
    const sug = buildChecklist(ctx).remove;
    if (!sug || ctx.activityId == null) return;
    ctx.dismissedRemove.add(sug.itemId);
    store.respondSuggestion(sug.logId, SuggestionResponse.ACCEPTED);
    store.removeItemFromActivity(ctx.activityId, sug.itemId);
    store.removeItemFromSession(ctx.sessionId, sug.itemId);
  },
  dismissRemove() {
    const ctx = currentCtx();
    const sug = buildChecklist(ctx).remove;
    if (!sug) return;
    ctx.dismissedRemove.add(sug.itemId);
    store.respondSuggestion(sug.logId, SuggestionResponse.IGNORED);
  },
  acceptQuick(d) {
    const ctx = currentCtx();
    const id = Number(d.id);
    const logId = ctx.quickLogs.get(id);
    if (logId) store.respondSuggestion(logId, SuggestionResponse.ACCEPTED);
    store.addItemToSession(ctx.sessionId, id, ItemSource.QUICK_SUGGEST, true);
  },
  addItem: () => addItemDialog(currentCtx()),
  toggleDlgSave(d, el) {
    dlg.save = !dlg.save;
    el.querySelector('.box').outerHTML = box(dlg.save);
  },
  addItemOk() {
    const name = document.getElementById('addName')?.value.trim();
    if (!name) return;
    const { ctx, save } = dlg;
    closeModal();
    const itemId = store.itemIdFor(name);
    store.addItemToSession(ctx.sessionId, itemId, ItemSource.MANUAL, true);
    if (save && ctx.activityId != null && !ctx.isQuick) store.addItemToActivity(ctx.activityId, itemId);
  },
  pickMatch(d) {
    const input = document.getElementById('addName');
    input.value = d.name;
    inputs.addItemInput(d.name);
  },
  depart() {
    const ctx = currentCtx();
    const st = buildChecklist(ctx);
    if (st.checkedCount < st.total) {
      confirmDialog({
        title: 'Masih ada yang belum dicentang',
        text: `${st.total - st.checkedCount} barang belum dicentang. Tetap berangkat?`,
        ok: 'Berangkat',
        cancel: 'Cek lagi',
        onOk: doDepart,
      });
    } else doDepart();
  },
  cancelChecklist() {
    const ctx = currentCtx();
    confirmDialog({
      title: 'Batalkan checklist?',
      text: 'Sesi yang dibatalkan tidak dihitung ke riwayat.',
      ok: 'Batalkan',
      cancel: 'Lanjut isi',
      onOk: () => {
        store.cancelSession(ctx.sessionId);
        back();
      },
    });
  },
  pickEmoji(d) {
    if (dlg?.kind === 'saveQuick') dlg.emoji = d.e;
    else if (edit) edit.emoji = d.e;
    document.querySelectorAll(dlg ? '#modal .emoji-opt' : '#app .emoji-opt').forEach((b) => b.classList.toggle('on', b.dataset.e === d.e));
  },
  sqSkip() {
    closeModal();
    back();
  },
  sqSave() {
    const name = document.getElementById('sqName')?.value.trim();
    if (!name) return;
    const { ctx, emoji } = dlg;
    closeModal();
    store.saveQuickAsActivity(ctx.sessionId, name, emoji);
    back();
  },

  // --- Review ---
  setUsed(d) {
    const id = Number(d.id);
    d.v === '1' ? review.unused.delete(id) : review.unused.add(id);
    render();
  },
  toggleForgotten(d) {
    const id = Number(d.id);
    review.forgotten.has(id) ? review.forgotten.delete(id) : review.forgotten.add(id);
    render();
  },
  addForgotten() {
    if (addForgottenName(review.newText)) review.newText = '';
    render();
  },
  addForgottenName(d) {
    if (addForgottenName(d.name)) review.newText = '';
    render();
  },
  removeForgottenNew(d) {
    review.forgottenNew.splice(Number(d.i), 1);
    render();
  },
  toggleAddToActivity() {
    review.addToActivity = !review.addToActivity;
    render();
  },
  rate(d) {
    const v = Number(d.v);
    review.rating = review.rating === v ? null : v;
    render();
  },
  reviewSave() {
    const rv = review;
    store.submitReview(rv.sid, rv);
    review = null;
    back();
    toast('Tersimpan. Brivio makin kenal kebiasaanmu.');
  },
  reviewSkip() {
    store.skipUsage(review.sid);
    review = null;
    back();
  },

  // --- Riwayat & Analisis ---
  historyFilter(d) {
    historyFilter = d.id === '' ? null : Number(d.id);
    render();
  },
  analysisFilter(d) {
    analysisFilter = d.id === '' ? null : Number(d.id);
    render();
  },

  // --- Barang ---
  newItem: () => itemDialog(null),
  editItem: (d) => itemDialog(Number(d.id)),
  toggleItemAct(d, el) {
    const id = Number(d.id);
    dlg.selected.has(id) ? dlg.selected.delete(id) : dlg.selected.add(id);
    el.querySelector('.box').outerHTML = box(dlg.selected.has(id));
  },
  itemSave() {
    const name = document.getElementById('itemName')?.value ?? '';
    if (!name.trim()) return;
    const r = dlg.itemId == null ? store.addCatalogItem(name, [...dlg.selected]) : store.updateCatalogItem(dlg.itemId, name, [...dlg.selected]);
    if (r.type === 'ok') {
      closeModal();
      return;
    }
    const err = document.getElementById('itemErr');
    err.hidden = false;
    err.textContent = r.type === 'blank' ? 'Nama tidak boleh kosong' : `Sudah ada barang bernama "${r.name}"`;
    document.getElementById('itemName').classList.add('error');
  },
  itemDelete() {
    const { itemId, name } = dlg;
    confirmDialog({
      title: `Hapus ${name}?`,
      text: 'Barang dilepas dari semua aktivitas dan tidak disarankan lagi. Riwayatnya tetap tersimpan untuk penelitian.',
      ok: 'Hapus',
      cancel: 'Batal',
      onOk: () => store.archiveItem(itemId),
    });
  },

  // --- Ubah aktivitas ---
  addEditItem() {
    const input = document.getElementById('newItem');
    if (addEditItem(input.value)) {
      input.value = '';
      edit.newItem = '';
    }
    refreshRegion('editMatches', editMatches());
    refreshRegion('editItems', editItems());
    input.focus();
  },
  addEditItemName(d) {
    if (addEditItem(d.name)) {
      edit.newItem = '';
      document.getElementById('newItem').value = '';
    }
    refreshRegion('editMatches', editMatches());
    refreshRegion('editItems', editItems());
  },
  removeEditItem(d) {
    edit.items.splice(Number(d.i), 1);
    refreshRegion('editItems', editItems());
    refreshRegion('editMatches', editMatches());
  },
  saveActivity() {
    if (!edit.name.trim()) return;
    store.saveActivity(edit.id, edit.name, edit.emoji, edit.items);
    edit = null;
    back();
  },
  deleteActivity() {
    const id = edit.id;
    confirmDialog({
      title: 'Hapus aktivitas?',
      text: 'Aktivitas disembunyikan dari Beranda. Riwayatnya tetap tersimpan untuk penelitian.',
      ok: 'Hapus',
      cancel: 'Batal',
      onOk: () => {
        store.archiveActivity(id);
        edit = null;
        back();
      },
    });
  },
};

const inputs = {
  addItemInput(v) {
    document.getElementById('addOk').disabled = !v.trim();
    const ctx = dlg.ctx;
    const existing = new Set(buildChecklist(ctx).rows.map((r) => r.name.toLowerCase()));
    const q = v.trim().toLowerCase();
    const matches = q ? store.catalogNames().filter((n) => n.toLowerCase().includes(q) && !existing.has(n.toLowerCase())).slice(0, 5) : [];
    refreshRegion('addMatches', matches.map((m) => `<button class="match" data-act="pickMatch" data-name="${esc(m)}">${esc(m)}</button>`).join(''));
  },
  sqInput(v) {
    document.getElementById('sqOk').disabled = !v.trim();
  },
  forgotInput(v) {
    review.newText = v;
    refreshRegion('forgotMatches', forgotMatches(reviewData(review.sid), review));
  },
  reviewNote(v) {
    review.note = v;
  },
  itemSearch(v) {
    itemQuery = v;
    refreshRegion('itemList', itemList());
  },
  itemNameInput(v, el) {
    document.getElementById('itemOk').disabled = !v.trim();
    document.getElementById('itemErr').hidden = true;
    el.classList.remove('error');
  },
  actName(v) {
    edit.name = v;
    document.getElementById('saveAct').disabled = !v.trim();
  },
  newItem(v) {
    edit.newItem = v;
    refreshRegion('editMatches', editMatches());
  },
};

document.addEventListener('click', (e) => {
  const el = e.target.closest('[data-act]');
  if (!el || el.disabled) return;
  const fn = actions[el.dataset.act];
  if (!fn) return;
  e.preventDefault();
  fn(el.dataset, el, e);
});
document.addEventListener('input', (e) => {
  const fn = inputs[e.target.dataset?.in];
  if (fn) fn(e.target.value, e.target);
});
document.addEventListener('keydown', (e) => {
  if (e.key === 'Enter' && e.target.dataset?.enter && !e.isComposing) {
    e.preventDefault();
    actions[e.target.dataset.enter]?.(e.target.dataset, e.target, e);
  }
});

const SCREENS = {
  onboarding: onboardingScreen,
  home: homeScreen,
  items: itemsScreen,
  history: historyScreen,
  analysis: analysisScreen,
  checklist: checklistScreen,
  review: reviewScreen,
  edit: editScreen,
};

// Mulai
if (store.meta().consentAt) store.ensureTemplates();
render();
setTimeout(checkReviewPrompt, 800);
