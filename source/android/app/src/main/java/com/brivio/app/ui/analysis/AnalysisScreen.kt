package com.brivio.app.ui.analysis

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.brivio.app.ui.components.BarRow
import com.brivio.app.ui.components.ColumnChart
import com.brivio.app.ui.components.Legend
import com.brivio.app.ui.components.Pill
import com.brivio.app.ui.components.RingStat
import com.brivio.app.ui.theme.Brivio
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.brivio.app.analysis.Analysis
import com.brivio.app.analysis.Insights
import com.brivio.app.analysis.ItemPattern
import com.brivio.app.data.ActivityEntity
import com.brivio.app.data.BrivioRepository
import com.brivio.app.reco.FreqGroup
import com.brivio.app.reco.Thresholds
import com.brivio.app.ui.brivioViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Locale

data class AnalysisUiState(
    val loading: Boolean = true,
    val activities: List<ActivityEntity> = emptyList(),
    /** null = semua aktivitas. */
    val selected: Long? = null,
    val analysis: Analysis? = null,
)

class AnalysisViewModel(repo: BrivioRepository) : ViewModel() {
    private val selected = MutableStateFlow<Long?>(null)

    val state: StateFlow<AnalysisUiState> = combine(repo.observeSnapshot(), selected) { snap, sel ->
        val activities = snap.activities.filter { !it.archived }.sortedWith(compareBy({ it.createdAt }, { it.id }))
        val valid = sel?.takeIf { id -> activities.any { it.id == id } }
        AnalysisUiState(loading = false, activities = activities, selected = valid, analysis = Insights.analyze(snap, valid))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalysisUiState())

    fun select(activityId: Long?) {
        selected.value = activityId
    }
}

/** Personalized Data Analysis: pola pemakaian barang, aturan Apriori, kesiapan, dan respons saran. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(contentPadding: PaddingValues) {
    val vm = brivioViewModel { AnalysisViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.padding(contentPadding),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner).statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "filter") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = state.selected == null, onClick = { vm.select(null) }, label = { Text("Semua") })
                    state.activities.forEach { a ->
                        FilterChip(selected = state.selected == a.id, onClick = { vm.select(a.id) }, label = { Text("${a.emoji} ${a.name}") })
                    }
                }
            }
            val a = state.analysis ?: return@LazyColumn
            val scope = if (state.selected == null) "Semua aktivitas · ${Thresholds.QUICK_WINDOW} sesi terakhir"
            else "${Thresholds.WINDOW} sesi terakhir"

            if (a.sessionCount == 0) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("📊", fontSize = 48.sp)
                        Text("Belum ada data", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                        Text(
                            "Selesaikan satu checklist dulu, ya",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                return@LazyColumn
            }

            item(key = "summary") { SummaryCard(a, scope) }
            if (a.readinessTrend.size >= 2) item(key = "trend") { TrendCard(a.readinessTrend) }
            item(key = "items") { ItemsCard(a.items) }
            if (a.mostForgotten.isNotEmpty()) item(key = "forgot") { ForgottenCard(a.mostForgotten) }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    emoji: String,
    hint: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, fontSize = 18.sp)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            }
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun SummaryCard(a: Analysis, scope: String) {
    SectionCard("Ringkasan", "📊", scope) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            RingStat(a.avgReadiness?.toFloat(), a.avgReadiness?.let { pct(it) } ?: "–", "Kesiapan", Brivio.colors.success)
            RingStat(a.usageRate?.toFloat(), a.usageRate?.let { pct(it) } ?: "–", "Terpakai", MaterialTheme.colorScheme.secondary)
            RingStat(
                a.avgRating?.let { (it / 5).toFloat() },
                a.avgRating?.let { "%.1f".format(Locale("id", "ID"), it) } ?: "–",
                "Nilai ★",
                Brivio.colors.warning,
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("${a.sessionCount} sesi", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
            Pill("${a.confirmedCount} direview", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
            if (a.forgottenTotal > 0) {
                Pill("${a.forgottenTotal} ketinggalan", Brivio.colors.danger, Brivio.colors.danger.copy(alpha = 0.12f))
            }
        }
    }
}

@Composable
private fun TrendCard(values: List<Double>) {
    SectionCard("Tren kesiapan", "📈", "Per sesi, lama → baru") {
        ColumnChart(values, MaterialTheme.colorScheme.primary, Brivio.colors.success)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Terakhir ${pct(values.last())}", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
            Pill("Rata-rata ${pct(values.average())}", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}

@Composable
private fun groupColor(g: FreqGroup): Color = when (g) {
    FreqGroup.SERING -> MaterialTheme.colorScheme.primary
    FreqGroup.KADANG -> MaterialTheme.colorScheme.secondary
    FreqGroup.JARANG -> MaterialTheme.colorScheme.outline
}

@Composable
private fun ItemsCard(items: List<ItemPattern>) {
    SectionCard("Seberapa sering dipakai", "🎒") {
        Legend(
            listOf(
                "Sering" to groupColor(FreqGroup.SERING),
                "Kadang" to groupColor(FreqGroup.KADANG),
                "Jarang" to groupColor(FreqGroup.JARANG),
            ),
            Modifier.padding(bottom = 6.dp),
        )
        if (items.isEmpty()) EmptyHint("Belum ada data barang")
        items.forEach { p ->
            BarRow(
                label = if (p.suggestRemove) "🗑️ ${p.name}" else p.name,
                fraction = p.f.toFloat(),
                value = pct(p.f),
                color = groupColor(p.group),
            )
        }
        if (items.any { it.suggestRemove }) {
            Text(
                "🗑️ sering dibawa tapi jarang dipakai",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun ForgottenCard(list: List<Pair<String, Int>>) {
    val max = list.maxOf { it.second }.coerceAtLeast(1)
    SectionCard("Sering ketinggalan", "😬") {
        list.forEach { (name, count) ->
            BarRow(name, count.toFloat() / max, "$count×", Brivio.colors.danger)
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun pct(v: Double) = "${Math.round(v * 100)}%"
