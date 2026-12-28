/**
 * Ringkasan untuk Beranda, Barang, Riwayat, dan Analisis. Port dari analysis/Insights.kt.
 */
import { Apriori, FrequencyScorer, GROUP_ORDER, Thresholds } from './reco.js';
import { ItemSource, SessionStatus, SuggestionResponse, SuggestionType } from './store.js';

const WEEK_MS = 7 * 24 * 60 * 60 * 1000;
const isFinished = (s) => s.status === SessionStatus.AWAITING_USAGE || s.status === SessionStatus.DONE;
const avg = (xs) => (xs.length ? xs.reduce((a, b) => a + b, 0) / xs.length : null);

function groupBySession(data) {
  const m = new Map();
  for (const si of data.sessionItems) {
    if (!m.has(si.sessionId)) m.set(si.sessionId, []);
    m.get(si.sessionId).push(si);
  }
  for (const list of m.values()) list.sort((a, b) => a.position - b.position);
  return m;
}

export function summaries(data) {
  const bySession = groupBySession(data);
  const out = new Map();
  for (const s of data.sessions) {
    const items = bySession.get(s.id) ?? [];
    const planned = items.filter((x) => x.source !== ItemSource.FORGOTTEN).length;
    const carried = items.filter((x) => x.carried).length;
    const used = s.usageConfirmed ? items.filter((x) => x.carried && x.used === true).length : null;
    out.set(s.id, {
      session: s,
      planned,
      carried,
      used,
      forgotten: items.filter((x) => x.forgotten).length,
      readiness: planned === 0 ? null : carried / planned,
      finished: isFinished(s),
    });
  }
  return out;
}

function finished(data, activityId) {
  return data.sessions
    .filter(isFinished)
    .filter((s) => activityId == null || s.activityId === activityId)
    .sort((a, b) => (b.startedAt - a.startedAt) || (b.id - a.id));
}

function records(data, sessions) {
  const bySession = groupBySession(data);
  return sessions.map((s) => {
    const items = bySession.get(s.id) ?? [];
    const carried = new Set(items.filter((x) => x.carried).map((x) => x.itemId));
    const used = s.usageConfirmed ? new Set(items.filter((x) => x.carried && x.used === true).map((x) => x.itemId)) : new Set(carried);
    return { carried, used };
  });
}

export function itemStats(data) {
  const finishedIds = new Set(finished(data, null).map((s) => s.id));
  const confirmed = new Set(data.sessions.filter((s) => s.usageConfirmed).map((s) => s.id));
  const active = new Set(data.activities.filter((a) => !a.archived).map((a) => a.id));
  return data.items
    .filter((i) => !i.archived)
    .map((item) => {
      const r = data.sessionItems.filter((x) => x.itemId === item.id && finishedIds.has(x.sessionId));
      return {
        itemId: item.id,
        name: item.name,
        activityIds: data.activityItems.filter((l) => l.itemId === item.id).map((l) => l.activityId).filter((a) => active.has(a)),
        carried: r.filter((x) => x.carried).length,
        used: r.filter((x) => x.carried && (!confirmed.has(x.sessionId) || x.used === true)).length,
        forgotten: r.filter((x) => x.forgotten).length,
      };
    })
    .sort((a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase()));
}

/** Satu kalimat temuan paling berguna untuk Beranda. */
export function insight(data) {
  const stats = itemStats(data);
  const forgot = stats.filter((s) => s.forgotten >= 2).sort((a, b) => b.forgotten - a.forgotten)[0];
  if (forgot) return `${forgot.name} sudah ${forgot.forgotten} kali ketinggalan. Pastikan ada di daftar aktivitasmu.`;
  const rarely = stats
    .filter((s) => s.carried >= Thresholds.REMOVE_MIN_CARRIED)
    .map((s) => [s, (s.carried - s.used) / s.carried])
    .filter(([, w]) => w >= Thresholds.REMOVE_W - 1e-9)
    .sort((a, b) => b[1] - a[1])[0];
  if (rarely) return `${rarely[0].name} dibawa ${rarely[0].carried} kali tapi cuma dipakai ${rarely[0].used} kali.`;
  const top = stats.filter((s) => s.used >= 3).sort((a, b) => b.used - a.used)[0];
  if (top) return `${top.name} jadi barang yang paling sering kamu pakai (${top.used} kali).`;
  return null;
}

export function dashboard(data, t = Date.now()) {
  const sums = summaries(data);
  const done = finished(data, null);
  const recent = done.slice(0, Thresholds.WINDOW).map((s) => sums.get(s.id));
  const readiness = recent.map((x) => x.readiness).filter((x) => x != null);
  const confirmed = recent.filter((x) => x.used != null && x.carried > 0);
  const inProgress = data.sessions
    .filter((s) => s.status === SessionStatus.CHECKING)
    .sort((a, b) => b.startedAt - a.startedAt)
    .map((s) => sums.get(s.id))
    .filter((p) => p.planned > 0 || p.session.isQuick);
  return {
    sessionsThisWeek: done.filter((s) => (s.departedAt ?? s.startedAt) >= t - WEEK_MS).length,
    sessionsTotal: done.length,
    avgReadiness: avg(readiness),
    usageRate: confirmed.length ? confirmed.reduce((a, x) => a + x.used, 0) / confirmed.reduce((a, x) => a + x.carried, 0) : null,
    insight: insight(data),
    inProgress,
  };
}

/** Analisis personal untuk satu aktivitas, atau semua aktivitas jika activityId null. */
export function analyze(data, activityId) {
  const sums = summaries(data);
  const window = activityId == null ? Thresholds.QUICK_WINDOW : Thresholds.WINDOW;
  const sessions = finished(data, activityId).slice(0, window);
  const history = records(data, sessions);
  const names = new Map(data.items.map((i) => [i.id, i.name]));
  const archived = new Set(data.items.filter((i) => i.archived).map((i) => i.id));
  const n = sessions.length;
  const summ = sessions.map((s) => sums.get(s.id));
  const confirmed = summ.filter((x) => x.used != null && x.carried > 0);

  const sessionIds = new Set(sessions.map((s) => s.id));
  const forgottenCounts = new Map();
  for (const si of data.sessionItems) {
    if (sessionIds.has(si.sessionId) && si.forgotten) forgottenCounts.set(si.itemId, (forgottenCounts.get(si.itemId) || 0) + 1);
  }

  const universe = new Set();
  history.forEach((h) => h.carried.forEach((x) => universe.add(x)));
  forgottenCounts.forEach((_, k) => universe.add(k));
  if (activityId != null) data.activityItems.filter((l) => l.activityId === activityId).forEach((l) => universe.add(l.itemId));
  archived.forEach((x) => universe.delete(x));

  const scores = FrequencyScorer.score(history, universe);
  const items = [...scores.values()]
    .map((sc) => ({
      itemId: sc.itemId,
      name: names.get(sc.itemId) ?? '?',
      f: sc.f,
      w: sc.w,
      group: sc.group,
      carried: sc.carriedCount,
      used: sc.usedCount,
      forgotten: forgottenCounts.get(sc.itemId) ?? 0,
      suggestRemove: sc.suggestRemove,
    }))
    .sort((a, b) => (GROUP_ORDER[a.group] - GROUP_ORDER[b.group]) || (b.f - a.f) || a.name.toLowerCase().localeCompare(b.name.toLowerCase()));

  const aprioriActive = Apriori.isActive(n);
  const rules = aprioriActive ? Apriori.rules(history.map((h) => h.used)) : [];

  const answered = data.suggestions.filter((l) => sessionIds.has(l.sessionId) && l.response !== SuggestionResponse.SHOWN);
  const suggestions = [SuggestionType.APRIORI, SuggestionType.REMOVE, SuggestionType.QUICK].map((t) => {
    const logs = answered.filter((l) => l.type === t);
    return {
      type: t,
      accepted: logs.filter((l) => l.response === SuggestionResponse.ACCEPTED).length,
      ignored: logs.filter((l) => l.response === SuggestionResponse.IGNORED).length,
    };
  });

  return {
    sessionCount: n,
    confirmedCount: sessions.filter((s) => s.usageConfirmed).length,
    avgReadiness: avg(summ.map((x) => x.readiness).filter((x) => x != null)),
    avgRating: avg(sessions.map((s) => s.rating).filter((x) => x != null)),
    usageRate: confirmed.length ? confirmed.reduce((a, x) => a + x.used, 0) / confirmed.reduce((a, x) => a + x.carried, 0) : null,
    forgottenTotal: [...forgottenCounts.values()].reduce((a, b) => a + b, 0),
    readinessTrend: summ.slice(0, Thresholds.WINDOW).map((x) => x.readiness).filter((x) => x != null).reverse(),
    items,
    rules: rules
      .filter((r) => !archived.has(r.consequent) && !r.antecedent.some((a) => archived.has(a)))
      .map((r) => ({
        antecedent: r.antecedent.map((a) => names.get(a)).filter(Boolean).sort(),
        consequent: names.get(r.consequent) ?? '?',
        support: r.support,
        confidence: r.confidence,
        lift: r.lift,
      })),
    freqActive: FrequencyScorer.isActive(n),
    aprioriActive,
    suggestions,
    mostForgotten: [...forgottenCounts.entries()]
      .filter(([k]) => !archived.has(k))
      .sort((a, b) => b[1] - a[1])
      .slice(0, 5)
      .map(([k, v]) => [names.get(k) ?? '?', v]),
  };
}
