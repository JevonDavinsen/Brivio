/**
 * Mesin rekomendasi Brivio versi web. Port langsung dari reco/Recommender.kt (aplikasi Android)
 * supaya hasilnya sama persis: skor frekuensi F dan W, pengelompokan, serta aturan Apriori.
 * Ambang batas sesuai paper (Bab 5.2, 5.3, 6.6).
 */

export const Thresholds = {
  /** Hanya 10 sesi terakhir per aktivitas yang dihitung. */
  WINDOW: 10,
  /** Jendela riwayat lintas aktivitas untuk Quick Checklist. */
  QUICK_WINDOW: 30,
  /** Pengurutan berdasarkan frekuensi aktif setelah 2 sesi riwayat (mulai sesi ke-3). */
  FREQ_MIN_SESSIONS: 2,
  /** Saran Apriori aktif setelah 3 sesi riwayat (mulai sesi ke-4). */
  APRIORI_MIN_SESSIONS: 3,
  HIGH: 0.70,
  LOW: 0.30,
  REMOVE_W: 0.60,
  REMOVE_MIN_CARRIED: 3,
  MIN_SUPPORT: 0.30,
  MIN_CONFIDENCE: 0.60,
  MIN_LIFT: 1.0,
  /** Batas jumlah saran barang pada Quick Checklist. */
  QUICK_MAX_SUGGESTIONS: 8,
  /** v0.4 — pola per hari: hanya 5 sesi terakhir di hari yang sama yang dihitung. */
  DAY_WINDOW: 5,
  /** Minimal 2 sesi di hari yang sama sebelum pola hari dipakai. */
  DAY_MIN_SESSIONS: 2,
  /** F di hari itu harus tinggi… */
  DAY_HIGH: 0.70,
  /** …sedangkan F keseluruhan rendah, supaya barangnya memang khas hari itu. */
  DAY_OVERALL_MAX: 0.50,
  /** v0.4 — jam berangkat dianggap rutin bila selisih paling awal–paling akhir ≤ 90 menit. */
  ROUTINE_MAX_SPREAD: 90,
  /** Pengingat pagi muncul dari 2 jam sebelum sampai 30 menit sesudah jam biasa. */
  ROUTINE_BEFORE: 120,
  ROUTINE_AFTER: 30,
};

export const HARI = ['Minggu', 'Senin', 'Selasa', 'Rabu', 'Kamis', 'Jumat', 'Sabtu'];

const EPS = 1e-9;

/** Urutan kelompok sama dengan enum FreqGroup di Android. */
export const FreqGroup = { SERING: 'SERING', KADANG: 'KADANG', JARANG: 'JARANG' };
export const GROUP_ORDER = { SERING: 0, KADANG: 1, JARANG: 2 };

export function groupOf(f) {
  if (f >= Thresholds.HIGH - EPS) return FreqGroup.SERING;
  if (f >= Thresholds.LOW - EPS) return FreqGroup.KADANG;
  return FreqGroup.JARANG;
}

/**
 * Satu sesi selesai = satu transaksi.
 * @typedef {{carried: Set<number>, used: Set<number>}} SessionRecord
 */

export const FrequencyScorer = {
  isActive(sessionCount) {
    return sessionCount >= Thresholds.FREQ_MIN_SESSIONS;
  },

  /**
   * F(i,a) = C_pakai / N, W(i,a) = (C_bawa − C_pakai) / C_bawa.
   * @param {SessionRecord[]} history  urut dari sesi terbaru
   * @param {Iterable<number>} itemIds
   * @returns {Map<number, object>}
   */
  score(history, itemIds) {
    const n = history.length;
    const out = new Map();
    for (const id of new Set(itemIds)) {
      let carried = 0;
      let usedAndCarried = 0;
      for (const h of history) {
        if (h.carried.has(id)) {
          carried++;
          if (h.used.has(id)) usedAndCarried++;
        }
      }
      const f = n === 0 ? 0 : usedAndCarried / n;
      const w = carried === 0 ? 0 : (carried - usedAndCarried) / carried;
      out.set(id, {
        itemId: id,
        f,
        w,
        usedCount: usedAndCarried,
        carriedCount: carried,
        sessions: n,
        group: groupOf(f),
        suggestRemove: carried >= Thresholds.REMOVE_MIN_CARRIED && w >= Thresholds.REMOVE_W - EPS,
      });
    }
    return out;
  },

  /** Urut: Sering → Kadang → Jarang, lalu F menurun. Urutan asli dipertahankan bila seri. */
  order(itemIds, scores) {
    const g = (id) => GROUP_ORDER[scores.get(id)?.group ?? FreqGroup.JARANG];
    const f = (id) => scores.get(id)?.f ?? 0;
    return [...itemIds].sort((a, b) => (g(a) - g(b)) || (f(b) - f(a)));
  },
};

/**
 * v0.4 — Pola per hari ("Tiap Jumat kamu bawa Flashdisk").
 * F_hari(i) = C_pakai di sesi hari itu / N_hari. Barang dianggap khas hari itu bila
 * N_hari ≥ DAY_MIN_SESSIONS, F_hari ≥ DAY_HIGH, dan F keseluruhan (10 sesi terakhir) < DAY_OVERALL_MAX.
 */
export const WeekdayPattern = {
  isActive(daySessionCount) {
    return daySessionCount >= Thresholds.DAY_MIN_SESSIONS;
  },

  /**
   * @param {SessionRecord[]} dayHistory  sesi aktivitas ini di hari yang sama (terbaru dulu)
   * @param {Map<number, object>} overallScores  hasil FrequencyScorer.score untuk 10 sesi terakhir
   * @returns {{itemId:number, fDay:number, usedDays:number, days:number, fOverall:number}[]} urut F_hari menurun
   */
  find(dayHistory, overallScores) {
    const n = dayHistory.length;
    if (!this.isActive(n)) return [];
    const counts = new Map();
    for (const h of dayHistory) for (const id of h.used) counts.set(id, (counts.get(id) || 0) + 1);
    const out = [];
    for (const [itemId, c] of counts) {
      const fDay = c / n;
      const fOverall = overallScores.get(itemId)?.f ?? 0;
      if (fDay >= Thresholds.DAY_HIGH - EPS && fOverall < Thresholds.DAY_OVERALL_MAX - EPS) {
        out.push({ itemId, fDay, usedDays: c, days: n, fOverall });
      }
    }
    return out.sort((a, b) => (b.fDay - a.fDay) || (a.fOverall - b.fOverall));
  },
};

/**
 * v0.4 — Jam berangkat rutin per aktivitas per hari ("Mau Kuliah? Biasanya kamu berangkat 07.15").
 * Dasarnya jam tekan Berangkat (menit sejak 00.00) di sesi hari yang sama.
 */
export const RoutineTime = {
  /** @param {number[]} minutes  menit-dalam-hari tiap keberangkatan; @returns {number|null} median */
  usual(minutes) {
    if (minutes.length < Thresholds.DAY_MIN_SESSIONS) return null;
    const m = [...minutes].sort((a, b) => a - b);
    if (m[m.length - 1] - m[0] > Thresholds.ROUTINE_MAX_SPREAD) return null;
    const mid = Math.floor(m.length / 2);
    return m.length % 2 ? m[mid] : Math.round((m[mid - 1] + m[mid]) / 2);
  },

  isDue(usualMinute, nowMinute) {
    return nowMinute >= usualMinute - Thresholds.ROUTINE_BEFORE && nowMinute <= usualMinute + Thresholds.ROUTINE_AFTER;
  },
};

const keyOf = (items) => [...items].sort((a, b) => a - b).join(',');

export const Apriori = {
  isActive(sessionCount) {
    return sessionCount >= Thresholds.APRIORI_MIN_SESSIONS;
  },

  /**
   * Semua frequent itemset beserta jumlah transaksi yang memuatnya.
   * @param {Set<number>[]} transactions
   * @returns {Map<string, {items: number[], count: number}>} kunci = id terurut
   */
  frequentItemsets(transactions, minSupport) {
    const n = transactions.length;
    const result = new Map();
    if (n === 0) return result;
    const minCount = Math.max(1, Math.ceil(minSupport * n - EPS));

    // Level 1, urutan kemunculan pertama (sama dengan groupingBy di Kotlin).
    const counts = new Map();
    for (const t of transactions) for (const x of t) counts.set(x, (counts.get(x) || 0) + 1);
    let current = new Map();
    for (const [x, c] of counts) if (c >= minCount) current.set(keyOf([x]), { items: [x], count: c });

    let k = 1;
    while (current.size > 0) {
      for (const [key, v] of current) result.set(key, v);
      k++;
      const prev = [...current.values()].map((v) => v.items);
      const candidates = new Map();
      for (let i = 0; i < prev.length; i++) {
        for (let j = i + 1; j < prev.length; j++) {
          const union = [...prev[i]];
          for (const x of prev[j]) if (!union.includes(x)) union.push(x);
          if (union.length !== k) continue;
          // Prinsip Apriori: semua subset (k−1) dari kandidat harus frequent.
          const allFrequent = union.every((x) => current.has(keyOf(union.filter((y) => y !== x))));
          const key = keyOf(union);
          if (allFrequent && !candidates.has(key)) candidates.set(key, union);
        }
      }
      const next = new Map();
      for (const [key, items] of candidates) {
        let c = 0;
        for (const t of transactions) if (items.every((x) => t.has(x))) c++;
        if (c >= minCount) next.set(key, { items, count: c });
      }
      current = next;
    }
    return result;
  },

  /** Aturan X → y dengan confidence ≥ min dan lift > min, urut confidence lalu lift menurun. */
  rules(
    transactions,
    minSupport = Thresholds.MIN_SUPPORT,
    minConfidence = Thresholds.MIN_CONFIDENCE,
    minLift = Thresholds.MIN_LIFT,
  ) {
    const n = transactions.length;
    if (n === 0) return [];
    const frequent = this.frequentItemsets(transactions, minSupport);
    const rules = [];
    for (const { items, count } of frequent.values()) {
      if (items.length < 2) continue;
      for (const y of items) {
        const x = items.filter((v) => v !== y);
        const fx = frequent.get(keyOf(x));
        const fy = frequent.get(keyOf([y]));
        if (!fx || !fy) continue;
        const support = count / n;
        const confidence = count / fx.count;
        const lift = confidence / (fy.count / n);
        if (confidence >= minConfidence - EPS && lift > minLift + EPS) {
          rules.push({ antecedent: x, consequent: y, support, confidence, lift });
        }
      }
    }
    return rules.sort((a, b) => (b.confidence - a.confidence) || (b.lift - a.lift));
  },

  /**
   * Saran "Bawa … juga?": aturan yang antecedent-nya sudah dicentang dan consequent-nya belum.
   * Satu saran terbaik per barang.
   */
  suggestionsFor(checked, rules, exclude = new Set()) {
    const best = new Map();
    for (const r of rules) {
      if (!r.antecedent.every((a) => checked.has(a))) continue;
      if (checked.has(r.consequent) || exclude.has(r.consequent)) continue;
      const cur = best.get(r.consequent);
      if (!cur || r.confidence > cur.confidence || (r.confidence === cur.confidence && r.lift > cur.lift)) {
        best.set(r.consequent, r);
      }
    }
    return [...best.values()].sort((a, b) => (b.confidence - a.confidence) || (b.lift - a.lift));
  },
};
