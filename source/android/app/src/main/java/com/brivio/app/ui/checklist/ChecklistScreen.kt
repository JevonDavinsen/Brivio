package com.brivio.app.ui.checklist

import androidx.compose.ui.text.style.TextOverflow
import com.brivio.app.ui.components.EmojiBadge
import com.brivio.app.ui.components.Pill
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.StrokeCap
import com.brivio.app.ui.components.RoundCheck
import com.brivio.app.ui.theme.Brivio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brivio.app.data.EMOJI_CHOICES
import com.brivio.app.data.SessionStatus
import com.brivio.app.reco.FreqGroup
import com.brivio.app.reco.Thresholds
import com.brivio.app.ui.brivioViewModel
import com.brivio.app.ui.edit.EmojiPicker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChecklistScreen(sessionId: Long, onBack: () -> Unit) {
    val vm = brivioViewModel(key = "checklist-$sessionId") { ChecklistViewModel(it, sessionId) }
    val state by vm.state.collectAsStateWithLifecycle()

    var showAdd by remember { mutableStateOf(false) }
    var confirmDepart by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var askSaveQuick by remember { mutableStateOf(false) }

    val readOnly = state.status != SessionStatus.CHECKING

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${state.emoji} ${state.title}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    if (!readOnly) {
                        TextButton(onClick = { confirmCancel = true }) { Text("Batalkan") }
                    }
                },
            )
        },
        bottomBar = {
            if (!readOnly && !state.loading) {
                ReadinessBar(
                    checked = state.checkedCount,
                    total = state.total,
                    onDepart = {
                        if (state.checkedCount < state.total) confirmDepart = true
                        else vm.depart { if (state.isQuick) askSaveQuick = true else onBack() }
                    },
                )
            }
        },
    ) { inner ->
        if (state.loading) {
            Column(Modifier.fillMaxSize().padding(inner), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "status") { PersonalizationInfo(state) }

            state.remove?.takeIf { !readOnly }?.let { r ->
                item(key = "remove") {
                    SuggestionCard(
                        emoji = "🗑️",
                        title = "${r.itemName} jarang dipakai",
                        body = "Dipakai ${r.usedCount} dari ${r.carriedCount}× dibawa",
                        acceptLabel = "Hapus",
                        dismissLabel = "Tetap simpan",
                        onAccept = vm::acceptRemove,
                        onDismiss = vm::dismissRemove,
                        tertiary = true,
                    )
                }
            }
            state.weekday?.takeIf { !readOnly }?.let { w ->
                item(key = "weekday") {
                    SuggestionCard(
                        emoji = "📅",
                        title = "Tiap ${w.dayName} kamu bawa ${w.itemName}",
                        body = "Dipakai ${w.usedDays} dari ${w.days} ${w.dayName} terakhir · bawa juga?",
                        acceptLabel = "Tambah",
                        dismissLabel = "Abaikan",
                        onAccept = vm::acceptWeekday,
                        onDismiss = vm::dismissWeekday,
                    )
                }
            }
            state.apriori?.takeIf { !readOnly }?.let { a ->
                item(key = "apriori") {
                    SuggestionCard(
                        emoji = "💡",
                        title = "Bawa ${a.itemName} juga?",
                        body = "Biasanya ikut ${a.becauseNames.joinToString(" + ")} · ${(a.confidence * 100).toInt()}%",
                        acceptLabel = "Tambah",
                        dismissLabel = "Abaikan",
                        onAccept = vm::acceptApriori,
                        onDismiss = vm::dismissApriori,
                    )
                }
            }
            if (state.isQuick && !readOnly) {
                item(key = "quick") { QuickSuggestions(state, vm::acceptQuick) }
            }

            var lastGroup: FreqGroup? = null
            state.rows.forEach { row ->
                val group = row.score?.group
                if (state.personalized && group != null && group != lastGroup) {
                    lastGroup = group
                    item(key = "header-$group") { GroupHeader(group) }
                }
                item(key = "row-${row.itemId}") {
                    ChecklistRowView(row = row, enabled = !readOnly, onToggle = { vm.toggle(row.itemId, it) })
                }
            }

            if (!readOnly) {
                item(key = "add") {
                    TextButton(onClick = { showAdd = true }, modifier = Modifier.padding(top = 4.dp)) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah barang")
                    }
                }
            } else {
                item(key = "done") {
                    Pill(
                        "✅ Checklist selesai",
                        color = Brivio.colors.success,
                        container = Brivio.colors.success.copy(alpha = 0.12f),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }

    if (showAdd) {
        AddItemDialog(
            catalog = state.catalog,
            existing = state.rows.map { it.name.lowercase() }.toSet(),
            canSaveToActivity = !state.isQuick && state.activityId != null,
            onDismiss = { showAdd = false },
            onAdd = { name, save ->
                showAdd = false
                vm.addManual(name, save)
            },
        )
    }
    if (confirmDepart) {
        AlertDialog(
            onDismissRequest = { confirmDepart = false },
            title = { Text("Masih ada yang belum dicentang") },
            text = { Text("${state.total - state.checkedCount} barang belum dicentang. Tetap berangkat?") },
            confirmButton = {
                Button(onClick = {
                    confirmDepart = false
                    vm.depart { if (state.isQuick) askSaveQuick = true else onBack() }
                }) { Text("Berangkat") }
            },
            dismissButton = { TextButton(onClick = { confirmDepart = false }) { Text("Cek lagi") } },
        )
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Batalkan checklist?") },
            text = { Text("Sesi yang dibatalkan tidak dihitung ke riwayat.") },
            confirmButton = {
                Button(onClick = {
                    confirmCancel = false
                    vm.cancel(onBack)
                }) { Text("Batalkan") }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Lanjut isi") } },
        )
    }
    if (askSaveQuick) {
        SaveQuickDialog(
            defaultName = state.title.takeIf { it != "Aktivitas mendadak" } ?: "",
            onSkip = {
                askSaveQuick = false
                onBack()
            },
            onSave = { name, emoji ->
                askSaveQuick = false
                vm.saveQuickAsActivity(name, emoji, onBack)
            },
        )
    }
}

@Composable
private fun PersonalizationInfo(state: ChecklistUiState) {
    val text = when {
        state.isQuick && !state.personalized -> "⚡ Tambah barang yang mau dibawa"
        state.isQuick -> "⚡ Saran dari semua aktivitasmu"
        !state.personalized -> "🌱 ${Thresholds.FREQ_MIN_SESSIONS - state.historySize}× pakai lagi, urutan barang ikut kebiasaanmu"
        !state.aprioriActive -> "📋 Urutan ikut kebiasaanmu · saran muncul ${Thresholds.APRIORI_MIN_SESSIONS - state.historySize}× lagi"
        else -> "💡 Urutan & saran dari ${state.historySize}× terakhir kamu pakai"
    }
    Pill(
        text,
        color = MaterialTheme.colorScheme.primary,
        container = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
    )
}

@Composable
private fun GroupHeader(group: FreqGroup) {
    val label = when (group) {
        FreqGroup.SERING -> "Sering dibawa"
        FreqGroup.KADANG -> "Kadang dibawa"
        FreqGroup.JARANG -> "Lainnya"
    }
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun ChecklistRowView(row: ChecklistRow, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (row.carried) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = row.carried, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundCheck(checked = row.carried)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    row.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (row.carried) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (row.carried) TextDecoration.LineThrough else null,
                )
            }
            row.score?.takeIf { it.sessions > 0 }?.let { s ->
                Text(
                    "${s.usedCount}/${s.sessions}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SuggestionCard(
    emoji: String,
    title: String,
    body: String,
    acceptLabel: String,
    dismissLabel: String,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    tertiary: Boolean = false,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (tertiary) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(emoji, 0, size = 40.dp, background = MaterialTheme.colorScheme.surfaceContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    body,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(onClick = onAccept, contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.height(36.dp)) {
                Text(acceptLabel, style = MaterialTheme.typography.labelLarge)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = dismissLabel, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickSuggestions(state: ChecklistUiState, onAccept: (Long) -> Unit) {
    if (state.quickSuggestions.isEmpty()) return
    Column(Modifier.padding(vertical = 4.dp)) {
        Text("Saran barang", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.quickSuggestions.forEach { s ->
                AssistChip(
                    onClick = { onAccept(s.itemId) },
                    label = { Text(s.name) },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                )
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun ReadinessBar(checked: Int, total: Int, onDepart: () -> Unit) {
    val ready = total > 0 && checked == total
    val accent = if (ready) Brivio.colors.success else MaterialTheme.colorScheme.primary
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                val progress = if (total == 0) 0f else checked.toFloat() / total
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (ready) "Siap berangkat! 🎉" else "Kesiapan $checked/$total",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, color = accent)
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).height(8.dp),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                )
                Button(
                    onClick = onDepart,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = total > 0,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                ) {
                    Text("Berangkat", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun AddItemDialog(
    catalog: List<String>,
    existing: Set<String>,
    canSaveToActivity: Boolean,
    onDismiss: () -> Unit,
    onAdd: (String, Boolean) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var save by rememberSaveable { mutableStateOf(true) }
    val matches = remember(name, catalog) {
        if (name.isBlank()) emptyList()
        else catalog.filter { it.contains(name.trim(), ignoreCase = true) && it.lowercase() !in existing }.take(5)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah barang") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Nama barang") },
                )
                matches.forEach { m ->
                    TextButton(onClick = { name = m }) { Text(m) }
                }
                if (canSaveToActivity) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { save = !save }) {
                        Checkbox(checked = save, onCheckedChange = { save = it })
                        Text("Simpan juga ke daftar aktivitas", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onAdd(name, canSaveToActivity && save) }, enabled = name.isNotBlank()) { Text("Tambah") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun SaveQuickDialog(defaultName: String, onSkip: () -> Unit, onSave: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(defaultName) }
    var emoji by rememberSaveable { mutableStateOf(EMOJI_CHOICES.first()) }
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text("Simpan sebagai aktivitas?") },
        text = {
            Column {
                Text("Kalau kegiatan ini bakal terulang, simpan supaya lain kali tinggal tekan.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Nama aktivitas") },
                    modifier = Modifier.padding(top = 8.dp),
                )
                EmojiPicker(selected = emoji, onSelect = { emoji = it }, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { Button(onClick = { onSave(name, emoji) }, enabled = name.isNotBlank()) { Text("Simpan") } },
        dismissButton = {
            OutlinedButton(onClick = onSkip) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Tidak")
            }
        },
    )
}
