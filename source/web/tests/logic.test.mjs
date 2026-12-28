/**
 * Tes logika Brivio web. Kasus 1–9 sama persis dengan unit test Android
 * (RecommenderTest.kt dan InsightsTest.kt), supaya versi web terbukti menghitung sama.
 * Kasus 10 menjalankan alur penyimpanan lengkap (mulai sesi → centang → berangkat → review).
 * Jalankan: node tests/logic.test.mjs
 */
import assert from 'node:assert/strict';

// localStorage tiruan untuk Node.
const mem = new Map();
globalThis.localStorage = {
  getItem: (k) => (mem.has(k) ? mem.get(k) : null),
  setItem: (k, v) => mem.set(k, String(v)),
  removeItem: (k) => mem.delete(k),
};

const reco = await import('../js/reco.js');
const { Apriori, FrequencyScorer, FreqGroup } = reco;
const store = await import('../js/store.js');
const { analyze, summaries, insight, dashboard } = await import('../js/insights.js');

let passed = 0;
function test(name, fn) {
  fn();
  passed++;
  console.log(`✓ ${name}`);
}
const near = (a, b, eps = 1e-9) => assert.ok(Math.abs(a - b) <= eps, `${a} ≠ ${b}`);

const laptop = 1, charger = 2, botol = 3, payung = 4;
const S = (...xs) => new Set(xs);
function contohLaporan() {
  const tx = [];
  for (let i = 0; i < 7; i++) tx.push(S(laptop, charger));
  for (let i = 0; i < 2; i++) tx.push(S(laptop));
  tx.push(S(botol));
  return tx;
}

test('1. Apriori contoh laporan: laptop → charger', () => {
  const rule = Apriori.rules(contohLaporan()).filter((r) => r.antecedent.length === 1 && r.antecedent[0] === laptop && r.consequent === charger);
  assert.equal(rule.length, 1);
  near(rule[0].support, 0.70);
  near(rule[0].confidence, 7 / 9);
  near(rule[0].lift, (7 / 9) / 0.70);
  near(rule[0].lift, 1.11, 0.005);
});

test('2. Aturan dengan lift tidak lebih dari 1 dibuang', () => {
  const tx = contohLaporan().map((t) => new Set([...t, payung]));
  assert.ok(Apriori.rules(tx).every((r) => r.consequent !== payung));
});

test('3. Saran hanya untuk barang yang belum dicentang', () => {
  const rules = Apriori.rules(contohLaporan());
  assert.deepEqual(Apriori.suggestionsFor(S(laptop), rules).map((r) => r.consequent), [charger]);
  assert.equal(Apriori.suggestionsFor(S(laptop, charger), rules).length, 0);
  assert.equal(Apriori.suggestionsFor(S(laptop), rules, S(charger)).length, 0);
});

test('4. Skor frekuensi dan kelompok', () => {
  const history = Array.from({ length: 10 }, (_, i) => ({
    carried: new Set([...(i < 9 ? [laptop] : []), botol]),
    used: new Set([...(i < 9 ? [laptop] : []), ...(i < 3 ? [botol] : [])]),
  }));
  const s = FrequencyScorer.score(history, [laptop, botol, payung]);
  near(s.get(laptop).f, 0.9);
  assert.equal(s.get(laptop).group, FreqGroup.SERING);
  near(s.get(botol).f, 0.3);
  assert.equal(s.get(botol).group, FreqGroup.KADANG);
  near(s.get(botol).w, 0.7);
  assert.equal(s.get(botol).suggestRemove, true);
  assert.equal(s.get(laptop).suggestRemove, false);
  assert.equal(s.get(payung).group, FreqGroup.JARANG);
  assert.deepEqual(FrequencyScorer.order([payung, botol, laptop], s), [laptop, botol, payung]);
});

test('5. Saran hapus butuh minimal 3 kali dibawa', () => {
  const h = [{ carried: S(payung), used: S() }, { carried: S(payung), used: S() }];
  assert.equal(FrequencyScorer.score(h, [payung]).get(payung).suggestRemove, false);
});

test('6. Ambang sesi (cold start)', () => {
  assert.equal(FrequencyScorer.isActive(1), false);
  assert.equal(FrequencyScorer.isActive(2), true);
  assert.equal(Apriori.isActive(2), false);
  assert.equal(Apriori.isActive(3), true);
});

// ---- InsightsTest.kt ----
function snapshot() {
  const sessions = [1, 2, 3, 4, 5].map((id) => ({
    id, activityId: 10, label: 'Kuliah', isQuick: false, status: 'DONE', startedAt: id * 1000, departedAt: id * 1000,
    usageConfirmed: true, rating: id === 5 ? 4 : null, note: null,
  }));
  const sessionItems = sessions.flatMap((s) => [
    { sessionId: s.id, itemId: laptop, position: 0, carried: true, used: true, source: 'LIST', forgotten: false },
    { sessionId: s.id, itemId: charger, position: 1, carried: true, used: true, source: 'LIST', forgotten: false },
    { sessionId: s.id, itemId: botol, position: 2, carried: s.id !== 5, used: false, source: 'LIST', forgotten: false },
    ...(s.id >= 4 ? [{ sessionId: s.id, itemId: payung, position: 3, carried: false, used: null, source: 'FORGOTTEN', forgotten: true }] : []),
  ]);
  return {
    activities: [{ id: 10, name: 'Kuliah', emoji: '🎓', createdAt: 0, archived: false }],
    items: [[laptop, 'Laptop'], [charger, 'Charger'], [botol, 'Botol'], [payung, 'Payung']].map(([id, name]) => ({ id, name, archived: false })),
    activityItems: [[laptop, 0], [charger, 1], [botol, 2]].map(([itemId, position]) => ({ activityId: 10, itemId, position })),
    sessions,
    sessionItems,
    suggestions: [],
  };
}

test('7. Kesiapan tidak menghitung baris "ketinggalan"', () => {
  const s5 = summaries(snapshot()).get(5);
  assert.equal(s5.planned, 3);
  assert.equal(s5.carried, 2);
  assert.equal(s5.forgotten, 1);
  near(s5.readiness, 2 / 3);
});

test('8. Analisis cocok dengan frekuensi dan Apriori', () => {
  const a = analyze(snapshot(), 10);
  assert.equal(a.sessionCount, 5);
  assert.equal(a.aprioriActive, true);
  const by = Object.fromEntries(a.items.map((p) => [p.name, p]));
  assert.equal(by.Laptop.group, FreqGroup.SERING);
  assert.equal(by.Botol.group, FreqGroup.JARANG);
  assert.equal(by.Botol.suggestRemove, true);
  assert.equal(by.Payung.forgotten, 2);
  near(a.avgRating, 4);
  near(a.usageRate, 10 / 14);
  assert.equal(a.rules.length, 0);
});

test('9. Insight mengutamakan barang yang sering ketinggalan', () => {
  assert.ok(insight(snapshot()).startsWith('Payung'));
  const d = dashboard({ activities: [], items: [], activityItems: [], sessions: [], sessionItems: [], suggestions: [] });
  assert.equal(d.sessionsTotal, 0);
  assert.equal(d.avgReadiness, null);
  assert.equal(d.insight, null);
});

test('10. Alur penyimpanan: 3 sesi Kuliah → urutan & saran Apriori di sesi ke-4', () => {
  store.setConsent();
  store.ensureTemplates();
  const kuliah = store.activeActivities().find((a) => a.name === 'Kuliah');
  const items = store.itemsOf(kuliah.id);
  const id = (name) => items.find((i) => i.name === name).id;
  const [L, C, H, E] = [id('Laptop'), id('Charger laptop'), id('HP'), id('Earphone')];
  // Sesi 1–3: Laptop, Charger, HP dibawa & dipakai; Earphone dibawa tapi tidak terpakai.
  for (let k = 0; k < 3; k++) {
    const sid = store.startSession(kuliah.id);
    [L, C, H, E].forEach((x) => store.setCarried(sid, x, true));
    store.depart(sid);
    store.submitReview(sid, { unused: new Set([E]), forgotten: new Set(), forgottenNew: [], addForgottenToActivity: false, rating: 5, note: '' });
    store.getSession(sid).startedAt -= (3 - k) * 1000; // urutan waktu jelas
  }
  const sid4 = store.startSession(kuliah.id);
  const hist = store.historyForActivity(kuliah.id, sid4);
  assert.equal(hist.length, 3);
  const universe = new Set(store.sessionItems(sid4).map((s) => s.itemId));
  const scores = FrequencyScorer.score(hist, universe);
  near(scores.get(L).f, 1);
  near(scores.get(E).f, 0);
  near(scores.get(E).w, 1);
  assert.equal(scores.get(E).suggestRemove, true);
  const order = FrequencyScorer.order(store.sessionItems(sid4).map((s) => s.itemId), scores);
  assert.deepEqual(order.slice(0, 3), [L, C, H]);
  // Semua transaksi berisi L, C, H → lift = 1, jadi tidak ada aturan (sesuai teori).
  assert.equal(Apriori.rules(hist.map((h) => h.used)).length, 0);
  // Skip review: barang dibawa dianggap dipakai.
  store.setCarried(sid4, L, true);
  store.depart(sid4);
  store.skipUsage(sid4);
  const h5 = store.historyForActivity(kuliah.id, -1);
  assert.equal(h5.length, 4);
  assert.ok(h5[0].used.has(L));
});

test('11. v0.4 Pola hari: Flashdisk khas Jumat, Laptop tidak', () => {
  const { WeekdayPattern } = reco;
  const flash = 9;
  // 10 sesi terakhir: Laptop selalu, Flashdisk hanya di 3 Jumat → F keseluruhan 0,3.
  const overall = [];
  for (let i = 0; i < 10; i++) overall.push({ carried: S(laptop, flash), used: i < 3 ? S(laptop, flash) : S(laptop) });
  const scores = FrequencyScorer.score(overall, [laptop, flash]);
  const jumat = [0, 1, 2].map(() => ({ carried: S(laptop, flash), used: S(laptop, flash) }));
  const found = WeekdayPattern.find(jumat, scores);
  assert.deepEqual(found.map((p) => p.itemId), [flash]); // Laptop F keseluruhan 1 → bukan khas hari
  near(found[0].fDay, 1);
  assert.equal(found[0].usedDays, 3);
  // Baru 1 sesi Jumat → belum aktif.
  assert.equal(WeekdayPattern.find(jumat.slice(0, 1), scores).length, 0);
  // Dipakai 1 dari 2 Jumat (0,5 < 0,7) → tidak disarankan.
  assert.equal(WeekdayPattern.find([jumat[0], { carried: S(laptop), used: S(laptop) }], scores).length, 0);
});

test('12. v0.4 historyForActivityDay hanya mengambil sesi di hari yang sama', () => {
  const kuliah = store.activeActivities().find((a) => a.name === 'Kuliah');
  const L = store.itemsOf(kuliah.id).find((i) => i.name === 'Laptop').id;
  const day = (t) => new Date(t).getDay();
  const base = store.getDb().sessions.find((s) => s.activityId === kuliah.id).startedAt;
  const sid = store.startSession(kuliah.id);
  store.setCarried(sid, L, true);
  store.depart(sid);
  store.skipUsage(sid);
  store.getSession(sid).startedAt = base + 86400000; // besoknya
  const same = store.historyForActivityDay(kuliah.id, day(base), -1);
  const next = store.historyForActivityDay(kuliah.id, day(base + 86400000), -1);
  assert.equal(same.length, 4); // 4 sesi dari tes 10, semuanya di hari yang sama
  assert.equal(next.length, 1);
});

test('13. v0.4 Jam berangkat rutin & jendela pengingat pagi', () => {
  const { RoutineTime } = reco;
  // 07.05, 07.15, 07.30 → median 07.15 (435 menit)
  assert.equal(RoutineTime.usual([425, 435, 450]), 435);
  assert.equal(RoutineTime.usual([425, 445]), 435); // genap → rata-rata dua tengah
  assert.equal(RoutineTime.usual([435]), null); // baru 1 kali
  assert.equal(RoutineTime.usual([420, 600]), null); // selisih 3 jam → bukan rutin
  assert.equal(RoutineTime.isDue(435, 315), true); // 05.15 = tepat 2 jam sebelum
  assert.equal(RoutineTime.isDue(435, 314), false);
  assert.equal(RoutineTime.isDue(435, 465), true); // 07.45 = 30 menit sesudah
  assert.equal(RoutineTime.isDue(435, 466), false);
});

test('14. v0.4 departureMinutesForActivityDay & startedToday', () => {
  const kuliah = store.activeActivities().find((a) => a.name === 'Kuliah');
  const L = store.itemsOf(kuliah.id).find((i) => i.name === 'Laptop').id;
  const at = (daysAgo, h, m) => { const d = new Date(); d.setDate(d.getDate() - daysAgo); d.setHours(h, m, 0, 0); return d.getTime(); };
  for (const [ago, h, m] of [[6, 7, 5], [13, 7, 20]]) { // hari yang sama dengan besok
    const sid = store.startSession(kuliah.id);
    store.setCarried(sid, L, true);
    store.depart(sid);
    store.skipUsage(sid);
    const s = store.getSession(sid);
    s.startedAt = at(ago, h, m - 10);
    s.departedAt = at(ago, h, m);
  }
  const mins = store.departureMinutesForActivityDay(kuliah.id, (new Date().getDay() + 1) % 7);
  assert.equal(mins.length, 2);
  assert.ok(mins.includes(425) && mins.includes(440));
  // Sesi dari tes sebelumnya dimulai hari ini → sudah dimulai.
  assert.equal(store.startedToday(kuliah.id), true);
  assert.equal(store.startedToday(kuliah.id, Date.now() + 2 * 86400000), false); // tes 12 menaruh 1 sesi di besok
});

console.log(`\n${passed} tes lulus.`);
