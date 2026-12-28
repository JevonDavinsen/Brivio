package com.brivio.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilledIconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import com.brivio.app.ui.components.EmojiBadge
import androidx.compose.foundation.shape.RoundedCornerShape
import com.brivio.app.ui.components.SectionTitle
import com.brivio.app.ui.theme.Brivio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brivio.app.analysis.DashboardStats
import com.brivio.app.analysis.SessionSummary
import com.brivio.app.reco.Thresholds
import androidx.compose.material3.LinearProgressIndicator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.brivio.app.ui.brivioViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    onOpenChecklist: (Long) -> Unit,
    onEditActivity: (Long?) -> Unit,
    onConfirmUsage: (Long) -> Unit,
) {
    val vm = brivioViewModel { HomeViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    var showQuickDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // Pengingat konfirmasi pemakaian muncul di paling atas; pastikan terlihat.
    val awaitingIds = state.awaitingUsage.map { it.id }
    LaunchedEffect(awaitingIds) {
        if (awaitingIds.isNotEmpty()) listState.animateScrollToItem(0)
    }

    Scaffold(
        modifier = Modifier.padding(contentPadding),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEditActivity(null) },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Aktivitas") },
            )
        },
    ) { inner ->
        // Tunggu data siap: kalau daftar sudah tampil lalu kartu Dashboard disisipkan di atasnya,
        // LazyColumn mempertahankan posisi item lama sehingga Dashboard tersembunyi di atas.
        if (state.loading) return@Scaffold
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(inner).statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") { HomeHeader() }
            state.dashboard?.let { d ->
                item(key = "stats") { DashboardHeader(d) }
                if (d.insight != null) item(key = "insight") { InsightCard(d.insight) }
                items(d.inProgress, key = { "progress-${it.session.id}" }) { p ->
                    InProgressCard(p, onContinue = { onOpenChecklist(p.session.id) })
                }
            }
            items(state.awaitingUsage, key = { "usage-${it.id}" }) { s ->
                UsageReminderCard(
                    label = s.label,
                    onConfirm = { onConfirmUsage(s.id) },
                    onSkip = { vm.skipUsage(s.id) },
                )
            }
            item(key = "quick") {
                QuickChecklistCard(onClick = { showQuickDialog = true })
            }
            item(key = "title") { SectionTitle("Aktivitas kamu") }
            if (!state.loading && state.activities.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "Belum ada aktivitas. Tekan tombol + Aktivitas untuk membuat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.activities, key = { "act-${it.activity.id}" }) { card ->
                ActivityCardView(
                    card = card,
                    onStart = { vm.startChecklist(card.activity.id, onOpenChecklist) },
                    onEdit = { onEditActivity(card.activity.id) },
                )
            }
        }
    }

    if (showQuickDialog) {
        QuickChecklistDialog(
            onDismiss = { showQuickDialog = false },
            onStart = { label ->
                showQuickDialog = false
                vm.startQuick(label, onOpenChecklist)
            },
        )
    }
}

private val idLocale = Locale("id", "ID")
private val dayNameFormat = SimpleDateFormat("EEE", idLocale)
private val dayNumFormat = SimpleDateFormat("d", idLocale)
private val monthFormat = SimpleDateFormat("MMM", idLocale)

/** Header Beranda: logo + nama aplikasi + sapaan, dan tanggal bergaya ikon kalender. */
@Composable
private fun HomeHeader() {
    val now = Date()
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = when (hour) {
        in 4..10 -> "Selamat pagi ☀️"
        in 11..14 -> "Selamat siang 🌤️"
        in 15..17 -> "Selamat sore 🌇"
        else -> "Selamat malam 🌙"
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Brivio.colors.hero),
            contentAlignment = Alignment.Center,
        ) { Text("🎒", fontSize = 24.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Brivio",
                style = MaterialTheme.typography.headlineSmall.copy(
                    brush = Brivio.colors.hero,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                ),
            )
            Text(
                greeting,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(12.dp))
        // Tanggal ala ikon Kalender
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(Modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondary).padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        dayNameFormat.format(now).uppercase().take(3),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                Text(
                    dayNumFormat.format(now),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    monthFormat.format(now).uppercase().take(3),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun DashboardHeader(d: DashboardStats) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile("Minggu ini", d.sessionsThisWeek.toString(), "sesi · ${d.sessionsTotal} total", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        StatTile("Kesiapan", d.avgReadiness?.let { pct(it) } ?: "–", "10 sesi terakhir", Brivio.colors.success, Modifier.weight(1f))
        StatTile("Terpakai", d.usageRate?.let { pct(it) } ?: "–", "dari yg dibawa", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(label: String, value: String, caption: String, accent: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxHeight()) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.headlineMedium, color = accent, modifier = Modifier.padding(vertical = 2.dp))
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun InsightCard(text: String) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge("💡", 3, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Insight", style = MaterialTheme.typography.labelMedium, color = Brivio.colors.warning)
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun InProgressCard(p: SessionSummary, onContinue: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onContinue)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Checklist belum selesai", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(p.session.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("${p.carried} dari ${p.planned} barang siap", style = MaterialTheme.typography.bodySmall)
                }
                FilledTonalButton(onClick = onContinue) { Text("Lanjutkan") }
            }
            LinearProgressIndicator(
                progress = { p.readiness?.toFloat() ?: 0f },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(6.dp),
                strokeCap = StrokeCap.Round,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
        }
    }
}

private fun pct(v: Double) = "${Math.round(v * 100)}%"

@Composable
private fun UsageReminderCard(label: String, onConfirm: () -> Unit, onSkip: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text("$label sudah selesai? 🏁", style = MaterialTheme.typography.titleMedium)
            Text(
                "Tandai barang yang dibawa tapi tidak terpakai, biar daftarmu makin pas.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onSkip) { Text("Lewati") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onConfirm) { Text("Tandai") }
            }
        }
    }
}

@Composable
private fun QuickChecklistCard(onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(Brivio.colors.hero)
            .clickable(onClick = onClick)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge("⚡", 0, size = 48.dp, background = Color.White.copy(alpha = 0.22f))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Quick Checklist", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "Buat kegiatan dadakan, tanpa ribet",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White)
        }
    }
}

@Composable
private fun ActivityCardView(card: ActivityCard, onStart: () -> Unit, onEdit: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onStart)) {
      Column(Modifier.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(card.activity.emoji, card.activity.id)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(card.activity.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${card.itemCount} barang · ${card.sessionCount}× dipakai",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Ubah ${card.activity.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Ikon saja supaya nama dan keterangan aktivitas tetap lega di layar kecil.
            FilledIconButton(onClick = onStart) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Mulai ${card.activity.name}")
            }
        }
        LearningStrip(card.sessionCount)
      }
    }
}

/**
 * Menjelaskan sejauh mana Brivio sudah "hafal" aktivitas ini:
 * Satu kotak per kali pakai sampai saran barang aktif (APRIORI_MIN_SESSIONS); urutan pintar aktif lebih dulu (FREQ_MIN_SESSIONS).
 */
@Composable
private fun LearningStrip(sessions: Int) {
    val need = Thresholds.APRIORI_MIN_SESSIONS
    val done = sessions >= need
    val color = if (done) Brivio.colors.success else MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!done) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(need) { i ->
                    Box(
                        Modifier.size(width = 10.dp, height = 14.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (i < sessions) color else color.copy(alpha = 0.22f)),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
        }
        Text(
            personalizationLabel(sessions),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

private fun personalizationLabel(sessions: Int): String = when {
    sessions < Thresholds.FREQ_MIN_SESSIONS ->
        "Pakai ${Thresholds.FREQ_MIN_SESSIONS - sessions}× lagi biar Brivio hafal"
    sessions < Thresholds.APRIORI_MIN_SESSIONS ->
        "Urutan hafal ✓ · saran ${Thresholds.APRIORI_MIN_SESSIONS - sessions}× lagi"
    else -> "✨ Brivio sudah hafal kebiasaanmu di sini"
}

@Composable
private fun QuickChecklistDialog(onDismiss: () -> Unit, onStart: (String) -> Unit) {
    var label by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Checklist") },
        text = {
            Column {
                Text("Mau ke mana? (boleh dikosongkan)", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    singleLine = true,
                    placeholder = { Text("mis. Kondangan") },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { Button(onClick = { onStart(label.trim()) }) { Text("Mulai") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
