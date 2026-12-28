package com.brivio.app.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.sp
import com.brivio.app.ui.components.EmojiBadge
import com.brivio.app.ui.components.Pill
import com.brivio.app.ui.theme.Brivio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import com.brivio.app.analysis.Insights
import com.brivio.app.analysis.SessionSummary
import kotlinx.coroutines.flow.MutableStateFlow
import com.brivio.app.data.BrivioRepository
import com.brivio.app.data.SessionEntity
import com.brivio.app.data.SessionStatus
import com.brivio.app.ui.brivioViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryEntry(val summary: SessionSummary, val emoji: String) {
    val session: SessionEntity get() = summary.session
}

/** Filter riwayat: null = semua, QUICK_FILTER = Quick Checklist yang belum disimpan. */
private const val QUICK_FILTER = -2L

data class HistoryUiState(
    val entries: List<HistoryEntry> = emptyList(),
    val filters: List<Pair<Long?, String>> = emptyList(),
    val selected: Long? = null,
)

class HistoryViewModel(val repo: BrivioRepository) : ViewModel() {
    private val selected = MutableStateFlow<Long?>(null)

    val state: StateFlow<HistoryUiState> = combine(repo.observeSnapshot(), selected) { snap, sel ->
        val activities = snap.activities.associateBy { it.id }
        val sums = Insights.summaries(snap)
        val all = sums.values
            .filter { it.finished }
            .sortedByDescending { it.session.startedAt }
            .map { sm ->
                val s = sm.session
                HistoryEntry(sm, s.activityId?.let { activities[it]?.emoji } ?: if (s.isQuick) "⚡" else "📋")
            }
        val filters = buildList<Pair<Long?, String>> {
            add(null to "Semua")
            all.mapNotNull { it.session.activityId }.distinct().forEach { id ->
                activities[id]?.let { a -> add(id to "${a.emoji} ${a.name}") }
            }
            if (all.any { it.session.activityId == null }) add(QUICK_FILTER to "⚡ Quick")
        }
        val valid = sel?.takeIf { id -> filters.any { it.first == id } }
        HistoryUiState(
            entries = all.filter {
                when (valid) {
                    null -> true
                    QUICK_FILTER -> it.session.activityId == null
                    else -> it.session.activityId == valid
                }
            },
            filters = filters,
            selected = valid,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun select(id: Long?) {
        selected.value = id
    }
}

private val dateFormat = SimpleDateFormat("EEE, d MMM yyyy · HH:mm", Locale("id", "ID"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    contentPadding: PaddingValues,
    onOpenSession: (Long) -> Unit,
    onConfirmUsage: (Long) -> Unit,
) {
    val vm = brivioViewModel { HistoryViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val entries = state.entries

    Scaffold(
        modifier = Modifier.padding(contentPadding),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner).statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.filters.size > 1) {
                item(key = "filter") {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.filters.forEach { (id, label) ->
                            FilterChip(selected = state.selected == id, onClick = { vm.select(id) }, label = { Text(label) })
                        }
                    }
                }
            }
            if (entries.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🗓️", fontSize = 48.sp)
                        Text("Belum ada riwayat", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            items(entries, key = { it.session.id }) { e ->
                HistoryCard(
                    entry = e,
                    onClick = {
                        if (e.session.status == SessionStatus.AWAITING_USAGE) onConfirmUsage(e.session.id)
                        else onOpenSession(e.session.id)
                    },
                )
            }
        }
    }

}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HistoryCard(entry: HistoryEntry, onClick: () -> Unit) {
    val s = entry.session
    val sm = entry.summary
    val awaiting = s.status == SessionStatus.AWAITING_USAGE
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(entry.emoji, s.activityId ?: 0L, size = 46.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    when {
                        awaiting -> Pill("Review", MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.tertiaryContainer)
                        !s.usageConfirmed -> Pill("Dilewati", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
                Text(
                    dateFormat.format(Date(s.departedAt ?: s.startedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Fact("✅", "${sm.carried}/${sm.planned} dibawa")
                    sm.used?.let { Fact("🎒", "$it dipakai") }
                    if (sm.forgotten > 0) Fact("😬", "${sm.forgotten} lupa")
                    s.rating?.let { Fact("⭐", "$it/5") }
                    if (s.note != null) Fact("💬", "catatan")
                }
            }
            MiniReadiness(sm.readiness ?: 0.0)
        }
    }
}

@Composable
private fun Fact(emoji: String, value: String) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, fontSize = 11.sp)
        if (value.isNotEmpty()) Text(" $value", style = MaterialTheme.typography.labelSmall)
    }
}

/** Cincin kecil persentase kesiapan sesi. */
@Composable
private fun MiniReadiness(v: Double) {
    val color = if (v >= 0.999) Brivio.colors.success else MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(44.dp)) {
            val w = 4.dp.toPx()
            val st = Stroke(width = w, cap = StrokeCap.Round)
            val tl = Offset(w / 2, w / 2)
            val sz = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, tl, sz, style = st)
            drawArc(color, -90f, 360f * v.toFloat().coerceIn(0f, 1f), false, tl, sz, style = st)
        }
        Text("${Math.round(v * 100)}%", style = MaterialTheme.typography.labelSmall)
    }
}

