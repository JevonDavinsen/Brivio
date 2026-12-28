package com.brivio.app.ui.usage

import com.brivio.app.ui.components.RingStat
import com.brivio.app.ui.theme.Brivio
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.brivio.app.ui.components.RoundCheck
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.brivio.app.data.BrivioRepository
import com.brivio.app.ui.brivioViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UsageItem(val itemId: Long, val name: String)

data class UsageUiState(
    val title: String = "",
    val hasActivity: Boolean = false,
    /** Barang yang dicentang (dibawa). */
    val items: List<UsageItem> = emptyList(),
    /** Barang di checklist yang tidak dicentang. */
    val notCarried: List<UsageItem> = emptyList(),
    val catalog: List<String> = emptyList(),
    val unused: Set<Long> = emptySet(),
    val forgotten: Set<Long> = emptySet(),
    val forgottenNew: List<String> = emptyList(),
    val addToActivity: Boolean = true,
    val rating: Int? = null,
    val note: String = "",
)

class UsageViewModel(private val repo: BrivioRepository, private val sessionId: Long) : ViewModel() {
    private val _state = MutableStateFlow(UsageUiState())
    val state: StateFlow<UsageUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val session = repo.getSession(sessionId) ?: return@launch
            val all = repo.allItems()
            val names = all.associate { it.id to it.name }
            val rows = repo.sessionItems(sessionId)
            _state.update {
                it.copy(
                    title = session.label,
                    hasActivity = session.activityId != null,
                    items = rows.filter { r -> r.carried }.map { si -> UsageItem(si.itemId, names[si.itemId] ?: "?") },
                    notCarried = rows.filter { r -> !r.carried }.map { si -> UsageItem(si.itemId, names[si.itemId] ?: "?") },
                    catalog = all.filter { i -> !i.archived }.map { i -> i.name },
                )
            }
        }
    }

    fun toggleUnused(itemId: Long) = _state.update {
        it.copy(unused = if (itemId in it.unused) it.unused - itemId else it.unused + itemId)
    }

    fun toggleForgotten(itemId: Long) = _state.update {
        it.copy(forgotten = if (itemId in it.forgotten) it.forgotten - itemId else it.forgotten + itemId)
    }

    /** Tambah barang ketinggalan yang tidak ada di checklist. */
    fun addForgotten(raw: String): Boolean {
        val name = raw.trim()
        val s = _state.value
        if (name.isEmpty() || s.forgottenNew.any { it.equals(name, ignoreCase = true) }) return false
        // Kalau ternyata barangnya ada di checklist, tandai yang itu saja.
        (s.notCarried + s.items).firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { existing ->
            if (s.notCarried.any { it.itemId == existing.itemId } && existing.itemId !in s.forgotten) toggleForgotten(existing.itemId)
            return true
        }
        _state.update { it.copy(forgottenNew = it.forgottenNew + name) }
        return true
    }

    fun removeForgottenNew(name: String) = _state.update { it.copy(forgottenNew = it.forgottenNew - name) }
    fun setAddToActivity(v: Boolean) = _state.update { it.copy(addToActivity = v) }
    fun setRating(v: Int) = _state.update { it.copy(rating = if (it.rating == v) null else v) }
    fun setNote(v: String) = _state.update { it.copy(note = v) }

    fun save(onDone: () -> Unit) {
        val s = _state.value
        viewModelScope.launch {
            repo.submitReview(
                sessionId = sessionId,
                unusedItemIds = s.unused,
                forgottenItemIds = s.forgotten,
                forgottenNewNames = s.forgottenNew,
                addForgottenToActivity = s.addToActivity,
                rating = s.rating,
                note = s.note,
            )
            onDone()
        }
    }

    fun skip(onDone: () -> Unit) {
        viewModelScope.launch {
            repo.skipUsage(sessionId)
            onDone()
        }
    }
}

/**
 * Post-Activity Review: konfirmasi barang yang tidak terpakai, barang yang ketinggalan,
 * nilai kesiapan, dan catatan. Semuanya opsional; tombol Lewati tetap tersedia.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UsageScreen(sessionId: Long, onBack: () -> Unit) {
    val vm = brivioViewModel(key = "usage-$sessionId") { UsageViewModel(it, sessionId) }
    val state by vm.state.collectAsStateWithLifecycle()
    var newForgotten by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review: ${state.title}") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                        OutlinedButton(onClick = { vm.skip(onBack) }, shape = CircleShape, modifier = Modifier.weight(1f).height(52.dp)) { Text("Lewati") }
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = { vm.save(onBack) }, shape = CircleShape, modifier = Modifier.weight(1f).height(52.dp)) { Text("Simpan") }
                    }
                }
            }
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "summary") {
                val planned = state.items.size + state.notCarried.size
                Card {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        RingStat(
                            progress = if (planned == 0) 0f else state.items.size.toFloat() / planned,
                            center = "${state.items.size}/$planned",
                            label = "",
                            color = Brivio.colors.success,
                            size = 64.dp,
                            stroke = 7.dp,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Barang dibawa", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Isi seperlunya, semuanya opsional",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 1. Barang tidak terpakai
            item(key = "unused-title") {
                SectionTitle("🎒 Mana yang nggak kepakai?")
                Text(
                    "Kosongkan kalau semua terpakai",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.items.isEmpty()) {
                item(key = "unused-empty") {
                    Text("Tidak ada barang dibawa", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(state.items, key = { "u-${it.itemId}" }) { item ->
                val unused = item.itemId in state.unused
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (unused) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .toggleable(value = unused, role = Role.Checkbox, onValueChange = { vm.toggleUnused(item.itemId) }),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoundCheck(checked = unused, color = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(item.name, style = MaterialTheme.typography.bodyLarge)
                            if (unused) {
                                Text("Tidak terpakai", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                        }
                    }
                }
            }

            // 2. Barang ketinggalan
            item(key = "forgot") {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionTitle("😬 Ada yang ketinggalan?")
                if (state.notCarried.isNotEmpty()) {
                    Text(
                        "Dari checklist yang nggak dibawa:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.notCarried.forEach { nc ->
                            FilterChip(
                                selected = nc.itemId in state.forgotten,
                                onClick = { vm.toggleForgotten(nc.itemId) },
                                label = { Text(nc.name) },
                            )
                        }
                    }
                }
                Text(
                    "Atau barang lain:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newForgotten,
                        onValueChange = { newForgotten = it },
                        placeholder = { Text("mis. Payung") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { if (vm.addForgotten(newForgotten)) newForgotten = "" }) {
                        Icon(Icons.Default.Add, contentDescription = "Tambah barang ketinggalan")
                    }
                }
                val taken = (state.forgottenNew + state.items.map { it.name }).map { it.lowercase() }.toSet()
                if (newForgotten.isNotBlank()) {
                    state.catalog
                        .filter { it.contains(newForgotten.trim(), ignoreCase = true) && it.lowercase() !in taken }
                        .take(4)
                        .forEach { m -> TextButton(onClick = { if (vm.addForgotten(m)) newForgotten = "" }) { Text("+ $m") } }
                }
                if (state.forgottenNew.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.forgottenNew.forEach { n ->
                            InputChip(selected = true, onClick = { vm.removeForgottenNew(n) }, label = { Text("$n  ✕") })
                        }
                    }
                }
                if (state.hasActivity && (state.forgotten.isNotEmpty() || state.forgottenNew.isNotEmpty())) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { vm.setAddToActivity(!state.addToActivity) },
                    ) {
                        Checkbox(checked = state.addToActivity, onCheckedChange = vm::setAddToActivity)
                        Text("Masukkan ke daftar ${state.title}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // 3. Penilaian
            item(key = "rating") {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionTitle("⭐ Seberapa siap tadi?")
                Row {
                    (1..5).forEach { v ->
                        val on = (state.rating ?: 0) >= v
                        IconButton(onClick = { vm.setRating(v) }) {
                            Icon(
                                if (on) Icons.Filled.Star else Icons.Outlined.Star,
                                contentDescription = "Nilai $v",
                                tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
                Text(
                    when (state.rating) {
                        1 -> "Banyak yang kurang"
                        2 -> "Kurang siap"
                        3 -> "Cukup"
                        4 -> "Siap"
                        5 -> "Sangat siap"
                        else -> "Ketuk bintang untuk menilai"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = state.note,
                    onValueChange = vm::setNote,
                    label = { Text("Catatan (opsional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 2.dp))
}
