/**
 * Penyimpanan data Brivio versi web. Semua data hanya disimpan di browser HP pengguna
 * (localStorage), tidak pernah dikirim ke server. Strukturnya sama dengan tabel Room di
 * aplikasi Android (activities, items, activity_items, sessions, session_items, suggestion_logs),
 * dan fungsinya port dari data/BrivioRepository.kt.
 */
import { Thresholds } from './reco.js';

const KEY = 'brivio-data-v1';

export const SessionStatus = {
  CHECKING: 'CHECKING',
  AWAITING_USAGE: 'AWAITING_USAGE',
  DONE: 'DONE',
  CANCELLED: 'CANCELLED',
};

export const ItemSource = {
  LIST: 'LIST',
  MANUAL: 'MANUAL',
  APRIORI: 'APRIORI',
  QUICK_SUGGEST: 'QUICK_SUGGEST',
  FORGOTTEN: 'FORGOTTEN',
  WEEKDAY: 'WEEKDAY',
};

export const SuggestionType = { APRIORI: 'APRIORI', REMOVE: 'REMOVE', QUICK: 'QUICK', WEEKDAY: 'WEEKDAY' };
export const SuggestionResponse = { SHOWN: 'SHOWN', ACCEPTED: 'ACCEPTED', IGNORED: 'IGNORED' };

export const DEFAULT_TEMPLATES = [
  { name: 'Kuliah', emoji: '🎓', items: ['Laptop', 'Charger laptop', 'Buku catatan', 'Alat tulis', 'Kartu mahasiswa', 'Botol minum', 'Dompet', 'HP', 'Earphone'] },
  { name: 'Kerja', emoji: '💼', items: ['Laptop', 'Charger laptop', 'Kartu akses kantor', 'Dompet', 'HP', 'Power bank', 'Botol minum', 'Kunci motor'] },
  { name: 'Olahraga', emoji: '🏃', items: ['Sepatu olahraga', 'Baju ganti', 'Handuk', 'Botol minum', 'HP', 'Earphone', 'Dompet'] },
  { name: 'Belanja', emoji: '🛒', items: ['Dompet', 'HP', 'Tas belanja', 'Daftar belanja', 'Kunci motor'] },
];

export const EMOJI_CHOICES = ['📋', '🎓', '💼', '🏃', '🛒', '🏫', '🏋️', '⚽', '🏊', '✈️', '🍽️', '⛪', '🕌', '🎮', '🎵', '🏥', '📚', '☕'];

function emptyDb() {
  return {
    version: 1,
    seq: { activity: 0, item: 0, session: 0, log: 0 },
    activities: [],
    items: [],
    activityItems: [],
    sessions: [],
    sessionItems: [],
    suggestions: [],
    meta: { consentAt: null, promptedReview: [] },
  };
}

let db = load();
const listeners = new Set();

function load() {
  try {
    const raw = localStorage.getItem(KEY);
    if (raw) return { ...emptyDb(), ...JSON.parse(raw) };
  } catch (e) {
    console.error('Gagal membaca data', e);
  }
  return emptyDb();
}

function save() {
  localStorage.setItem(KEY, JSON.stringify(db));
  listeners.forEach((fn) => fn());
}

export function onChange(fn) {
  listeners.add(fn);
}

/** Satu "transaksi": perubahan dijalankan lalu disimpan sekali. */
function tx(fn) {
  const result = fn();
  save();
  return result;
}

const now = () => Date.now();
const nextId = (kind) => ++db.seq[kind];

// ---------- Baca ----------
export const getDb = () => db;
export const meta = () => db.meta;

export function getActivity(id) {
  return db.activities.find((a) => a.id === id) ?? null;
}
export function getItem(id) {
  return db.items.find((i) => i.id === id) ?? null;
}
export function getSession(id) {
  return db.sessions.find((s) => s.id === id) ?? null;
}

export function activeActivities() {
  return db.activities.filter((a) => !a.archived).sort((a, b) => (a.createdAt - b.createdAt) || (a.id - b.id));
}

/** Barang milik aktivitas, urut posisi. */
export function itemsOf(activityId) {
  return db.activityItems
    .filter((l) => l.activityId === activityId)
    .sort((a, b) => (a.position - b.position) || (a.itemId - b.itemId))
    .map((l) => getItem(l.itemId))
    .filter(Boolean);
}

export function sessionItems(sessionId) {
  return db.sessionItems.filter((si) => si.sessionId === sessionId).sort((a, b) => a.position - b.position);
}

export function catalogNames() {
  return db.items.filter((i) => !i.archived).map((i) => i.name).sort((a, b) => a.localeCompare(b, 'id', { sensitivity: 'base' }));
}

export function findItemByName(name) {
  const n = name.trim().toLowerCase();
  return db.items.find((i) => i.name.toLowerCase() === n) ?? null;
}

const isFinished = (s) => s.status === SessionStatus.AWAITING_USAGE || s.status === SessionStatus.DONE;
const byStartDesc = (a, b) => (b.startedAt - a.startedAt) || (b.id - a.id);

export function awaitingUsage() {
  return db.sessions.filter((s) => s.status === SessionStatus.AWAITING_USAGE).sort((a, b) => (b.departedAt ?? 0) - (a.departedAt ?? 0));
}

export function sessionCountFor(activityId) {
  return db.sessions.filter((s) => s.activityId === activityId && isFinished(s)).length;
}

// ---------- Persetujuan & template ----------
export function setMeta(key, value) {
  tx(() => {
    db.meta[key] = value;
  });
}

export function setConsent() {
  tx(() => {
    db.meta.consentAt = now();
  });
}

export function ensureTemplates() {
  if (db.activities.length > 0) return;
  tx(() => {
    const t0 = now();
    DEFAULT_TEMPLATES.forEach((t, index) => {
      const activityId = nextId('activity');
      db.activities.push({ id: activityId, name: t.name, emoji: t.emoji, createdAt: t0 + index, archived: false });
      t.items.forEach((name, pos) => insertActivityItem(activityId, itemIdFor(name), pos));
    });
  });
}

// ---------- Barang & aktivitas ----------
export function itemIdFor(rawName) {
  const name = rawName.trim();
  const existing = findItemByName(name);
  if (existing) {
    // Barang yang pernah dihapus dipakai lagi: munculkan kembali.
    if (existing.archived) existing.archived = false;
    return existing.id;
  }
  const id = nextId('item');
  db.items.push({ id, name, archived: false });
  return id;
}

function insertActivityItem(activityId, itemId, position) {
  // OnConflictStrategy.IGNORE
  if (db.activityItems.some((l) => l.activityId === activityId && l.itemId === itemId)) return;
  db.activityItems.push({ activityId, itemId, position });
}

function deleteActivityItem(activityId, itemId) {
  db.activityItems = db.activityItems.filter((l) => !(l.activityId === activityId && l.itemId === itemId));
}

function maxActivityPosition(activityId) {
  return db.activityItems.filter((l) => l.activityId === activityId).reduce((m, l) => Math.max(m, l.position), -1);
}

function addItemToActivityRaw(activityId, itemId) {
  insertActivityItem(activityId, itemId, maxActivityPosition(activityId) + 1);
}

export function addItemToActivity(activityId, itemId) {
  tx(() => addItemToActivityRaw(activityId, itemId));
}

/** Tambah barang ke katalog, sekaligus ke aktivitas yang dipilih. */
export function addCatalogItem(rawName, activityIds) {
  const name = rawName.trim();
  if (!name) return { type: 'blank' };
  const existing = findItemByName(name);
  if (existing && !existing.archived) return { type: 'taken', name: existing.name };
  return tx(() => {
    const id = itemIdFor(name);
    activityIds.forEach((a) => addItemToActivityRaw(a, id));
    return { type: 'ok' };
  });
}

/** Ubah nama barang dan aktivitas yang memakainya. */
export function updateCatalogItem(itemId, rawName, activityIds) {
  const name = rawName.trim();
  if (!name) return { type: 'blank' };
  const item = getItem(itemId);
  if (!item) return { type: 'ok' };
  const clash = findItemByName(name);
  if (clash && clash.id !== itemId) return { type: 'taken', name: clash.name };
  return tx(() => {
    item.name = name;
    const current = new Set(db.activityItems.filter((l) => l.itemId === itemId).map((l) => l.activityId));
    const wanted = new Set(activityIds);
    current.forEach((a) => { if (!wanted.has(a)) deleteActivityItem(a, itemId); });
    wanted.forEach((a) => { if (!current.has(a)) addItemToActivityRaw(a, itemId); });
    return { type: 'ok' };
  });
}

/** Hapus barang: dilepas dari semua aktivitas dan disembunyikan; riwayat tetap utuh. */
export function archiveItem(itemId) {
  tx(() => {
    const item = getItem(itemId);
    if (!item) return;
    db.activityItems = db.activityItems.filter((l) => l.itemId !== itemId);
    item.archived = true;
  });
}

export function saveActivity(activityId, name, emoji, itemNames) {
  return tx(() => {
    let id = activityId;
    if (id == null) {
      id = nextId('activity');
      db.activities.push({ id, name: name.trim(), emoji, createdAt: now(), archived: false });
    } else {
      const a = getActivity(id);
      a.name = name.trim();
      a.emoji = emoji;
    }
    const seen = new Set();
    const wanted = itemNames
      .map((n) => n.trim())
      .filter((n) => n && !seen.has(n.toLowerCase()) && seen.add(n.toLowerCase()));
    const wantedIds = wanted.map((n) => itemIdFor(n));
    const wantedSet = new Set(wantedIds);
    itemsOf(id).forEach((it) => { if (!wantedSet.has(it.id)) deleteActivityItem(id, it.id); });
    wantedIds.forEach((itemId, pos) => {
      deleteActivityItem(id, itemId);
      insertActivityItem(id, itemId, pos);
    });
    return id;
  });
}

export function removeItemFromActivity(activityId, itemId) {
  tx(() => deleteActivityItem(activityId, itemId));
}

export function archiveActivity(activityId) {
  tx(() => {
    const a = getActivity(activityId);
    if (a) a.archived = true;
  });
}

// ---------- Sesi ----------
function insertSessionItem(si) {
  if (db.sessionItems.some((x) => x.sessionId === si.sessionId && x.itemId === si.itemId)) return;
  db.sessionItems.push({ carried: false, used: null, source: ItemSource.LIST, fScore: null, groupAtTime: null, forgotten: false, ...si });
}

function maxSessionPosition(sessionId) {
  return db.sessionItems.filter((x) => x.sessionId === sessionId).reduce((m, x) => Math.max(m, x.position), -1);
}

function newSession(fields) {
  const s = {
    id: nextId('session'),
    activityId: null,
    label: '',
    isQuick: false,
    status: SessionStatus.CHECKING,
    startedAt: now(),
    departedAt: null,
    confirmedAt: null,
    usageConfirmed: false,
    historySize: 0,
    rating: null,
    note: null,
    ...fields,
  };
  db.sessions.push(s);
  return s;
}

/** Mulai (atau lanjutkan) checklist untuk aktivitas. Mengembalikan id sesi. */
export function startSession(activityId) {
  const open = db.sessions
    .filter((s) => s.activityId === activityId && s.status === SessionStatus.CHECKING)
    .sort(byStartDesc)[0];
  if (open) return open.id;
  return tx(() => {
    const activity = getActivity(activityId);
    const s = newSession({ activityId, label: activity.name, isQuick: false });
    itemsOf(activityId).forEach((item, pos) => insertSessionItem({ sessionId: s.id, itemId: item.id, position: pos, source: ItemSource.LIST }));
    return s.id;
  });
}

export function startQuickSession(label) {
  return tx(() => newSession({ activityId: null, label: label.trim() || 'Aktivitas mendadak', isQuick: true }).id);
}

export function setCarried(sessionId, itemId, carried) {
  tx(() => {
    const si = db.sessionItems.find((x) => x.sessionId === sessionId && x.itemId === itemId);
    if (si) si.carried = carried;
  });
}

/** Tambah barang ke sesi (manual atau dari saran). */
export function addItemToSession(sessionId, itemId, source, carried) {
  tx(() => {
    const existing = db.sessionItems.find((x) => x.sessionId === sessionId && x.itemId === itemId);
    if (existing) {
      if (carried && !existing.carried) existing.carried = true;
      return;
    }
    insertSessionItem({ sessionId, itemId, position: maxSessionPosition(sessionId) + 1, carried, source });
  });
}

export function removeItemFromSession(sessionId, itemId) {
  tx(() => {
    db.sessionItems = db.sessionItems.filter((x) => !(x.sessionId === sessionId && x.itemId === itemId));
  });
}

export function setHistorySize(sessionId, size) {
  const s = getSession(sessionId);
  if (s && s.historySize !== size) tx(() => { s.historySize = size; });
}

/** Simpan skor saat checklist disusun (untuk evaluasi replay). */
export function saveScoreSnapshot(sessionId, scores) {
  let changed = false;
  sessionItems(sessionId).forEach((si) => {
    const sc = scores.get(si.itemId);
    if (!sc) return;
    if (si.fScore !== sc.f || si.groupAtTime !== sc.group) {
      si.fScore = sc.f;
      si.groupAtTime = sc.group;
      changed = true;
    }
  });
  if (changed) save();
}

function ignorePendingSuggestions(sessionId) {
  db.suggestions.forEach((l) => {
    if (l.sessionId === sessionId && l.response === SuggestionResponse.SHOWN) l.response = SuggestionResponse.IGNORED;
  });
}

export function depart(sessionId) {
  tx(() => {
    const s = getSession(sessionId);
    if (!s) return;
    s.status = SessionStatus.AWAITING_USAGE;
    s.departedAt = now();
    ignorePendingSuggestions(sessionId);
  });
}

export function cancelSession(sessionId) {
  tx(() => {
    const s = getSession(sessionId);
    if (!s) return;
    s.status = SessionStatus.CANCELLED;
    ignorePendingSuggestions(sessionId);
  });
}

/** Post-Activity Review. */
export function submitReview(sessionId, { unused, forgotten, forgottenNew, addForgottenToActivity, rating, note }) {
  tx(() => {
    const s = getSession(sessionId);
    if (!s) return;
    const items = sessionItems(sessionId);
    items.forEach((si) => {
      si.used = si.carried && !unused.has(si.itemId);
      si.forgotten = !si.carried && forgotten.has(si.itemId);
    });
    const inSession = new Set(items.map((x) => x.itemId));
    const seen = new Set();
    const newIds = forgottenNew
      .map((n) => n.trim())
      .filter((n) => n && !seen.has(n.toLowerCase()) && seen.add(n.toLowerCase()))
      .map((n) => itemIdFor(n))
      .filter((id) => !inSession.has(id));
    let pos = maxSessionPosition(sessionId);
    newIds.forEach((id) => insertSessionItem({ sessionId, itemId: id, position: ++pos, source: ItemSource.FORGOTTEN, forgotten: true }));
    if (addForgottenToActivity && s.activityId != null) {
      [...forgotten, ...newIds].forEach((id) => addItemToActivityRaw(s.activityId, id));
    }
    s.status = SessionStatus.DONE;
    s.usageConfirmed = true;
    s.confirmedAt = now();
    s.rating = rating ?? null;
    s.note = note.trim() || null;
  });
}

/** Lewati review: barang yang dicentang dianggap dipakai (Bab 5.2). */
export function skipUsage(sessionId) {
  tx(() => {
    const s = getSession(sessionId);
    if (!s) return;
    s.status = SessionStatus.DONE;
    s.usageConfirmed = false;
  });
}

/** Simpan Quick Checklist sebagai aktivitas baru; sesinya ikut dihitung untuk aktivitas itu. */
export function saveQuickAsActivity(sessionId, name, emoji) {
  return tx(() => {
    const s = getSession(sessionId);
    const carried = sessionItems(sessionId).filter((x) => x.carried);
    const activityId = nextId('activity');
    db.activities.push({ id: activityId, name: name.trim(), emoji, createdAt: now(), archived: false });
    carried.forEach((si, pos) => insertActivityItem(activityId, si.itemId, pos));
    s.activityId = activityId;
    s.label = name.trim();
    return activityId;
  });
}

// ---------- Riwayat untuk rekomendasi ----------
function toRecords(sessions) {
  return sessions.map((s) => {
    const items = sessionItems(s.id);
    const carried = new Set(items.filter((x) => x.carried).map((x) => x.itemId));
    const used = s.usageConfirmed
      ? new Set(items.filter((x) => x.carried && x.used === true).map((x) => x.itemId))
      : new Set(carried);
    return { carried, used };
  });
}

export function historyForActivity(activityId, excludeSessionId) {
  const sessions = db.sessions
    .filter((s) => s.activityId === activityId && isFinished(s) && s.id !== excludeSessionId)
    .sort(byStartDesc)
    .slice(0, Thresholds.WINDOW);
  return toRecords(sessions);
}

/** v0.4 — sesi aktivitas ini yang dimulai di hari (0=Minggu … 6=Sabtu) yang sama. */
export function historyForActivityDay(activityId, day, excludeSessionId) {
  const sessions = db.sessions
    .filter((s) => s.activityId === activityId && isFinished(s) && s.id !== excludeSessionId
      && new Date(s.startedAt).getDay() === day)
    .sort(byStartDesc)
    .slice(0, Thresholds.DAY_WINDOW);
  return toRecords(sessions);
}

/** v0.4 — menit-dalam-hari saat tombol Berangkat ditekan, untuk sesi aktivitas ini di hari yang sama. */
export function departureMinutesForActivityDay(activityId, day) {
  return db.sessions
    .filter((s) => s.activityId === activityId && isFinished(s) && s.departedAt && new Date(s.departedAt).getDay() === day)
    .sort((a, b) => b.departedAt - a.departedAt)
    .slice(0, Thresholds.DAY_WINDOW)
    .map((s) => { const d = new Date(s.departedAt); return d.getHours() * 60 + d.getMinutes(); });
}

/** v0.4 — apakah aktivitas ini sudah dimulai hari ini (sesi apa pun selain yang dibatalkan). */
export function startedToday(activityId, t = now()) {
  const d0 = new Date(t); d0.setHours(0, 0, 0, 0);
  return db.sessions.some((s) => s.activityId === activityId && s.status !== SessionStatus.CANCELLED && s.startedAt >= d0.getTime());
}

export function historyAll(excludeSessionId) {
  const sessions = db.sessions
    .filter((s) => isFinished(s) && s.id !== excludeSessionId)
    .sort(byStartDesc)
    .slice(0, Thresholds.QUICK_WINDOW);
  return toRecords(sessions);
}

// ---------- Log saran ----------
export function logSuggestion(log) {
  return tx(() => {
    const id = nextId('log');
    db.suggestions.push({
      id,
      response: SuggestionResponse.SHOWN,
      antecedent: '',
      confidence: null,
      lift: null,
      createdAt: now(),
      ...log,
    });
    return id;
  });
}

export function respondSuggestion(id, response) {
  tx(() => {
    const l = db.suggestions.find((x) => x.id === id);
    if (l) l.response = response;
  });
}

// ---------- Pengingat review (pengganti notifikasi) ----------
export function markReviewPrompted(sessionId) {
  if (!db.meta.promptedReview.includes(sessionId)) tx(() => db.meta.promptedReview.push(sessionId));
}

/** Hanya untuk pengujian: mengganti seluruh data (mis. data contoh). */
export function replaceAll(data) {
  db = { ...emptyDb(), ...data };
  save();
}
