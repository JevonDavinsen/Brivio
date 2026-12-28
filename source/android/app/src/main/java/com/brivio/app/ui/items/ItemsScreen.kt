package com.brivio.app.ui.items

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.brivio.app.ui.components.Pill
import com.brivio.app.ui.theme.Brivio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import com.brivio.app.analysis.Insights
import com.brivio.app.analysis.ItemStat
import com.brivio.app.data.ActivityEntity
import com.brivio.app.data.BrivioRepository
import com.brivio.app.data.BrivioRepository.ItemResult
import com.brivio.app.ui.brivioViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ItemsUiState(
    val loading: Boolean = true,
    val items: List<ItemStat> = emptyList(),
    val activities: List<ActivityEntity> = emptyList(),
)

class ItemsViewModel(private val repo: BrivioRepository) : ViewModel() {
    val state: StateFlow<ItemsUiState> = repo.observeSnapshot().map { snap ->
        ItemsUiState(
            loading = false,
            items = Insights.itemStats(snap),
            activities = snap.activities.filter { !it.archived }.sortedWith(compareBy({ it.createdAt }, { it.id })),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ItemsUiState())

    fun add(name: String, activityIds: Set<Long>, onResult: (ItemResult) -> Unit) {
        viewModelScope.launch { onResult(repo.addCatalogItem(name, activityIds)) }
    }

    fun update(itemId: Long, name: String, activityIds: Set<Long>, onResult: (ItemResult) -> Unit) {
        viewModelScope.launch { onResult(repo.updateCatalogItem(itemId, name, activityIds)) }
    }

    fun delete(itemId: Long) {
        viewModelScope.launch { repo.archiveItem(itemId) }
    }
}

/** Kelola Barang: katalog semua barang, aktivitas yang memakainya, dan statistik pemakaiannya. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemsScreen(contentPadding: PaddingValues) {
    val vm = brivioViewModel { ItemsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    // null = tidak ada dialog, -1 = barang baru, selain itu id barang yang diubah.
    var editing by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        modifier = Modifier.padding(contentPadding),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = -1L },
                shape = androidx.compose.foundation.shape.CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Barang") },
            )
        },
    ) { inner ->
        val activityName = state.activities.associate { it.id to "${it.emoji} ${it.name}" }
        val shown = state.items.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner).statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Cari barang") },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "${state.items.size} barang",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                )
            }
            if (!state.loading && shown.isEmpty()) {
                item(key = "empty") {
                    Text(
                        if (query.isBlank()) "Belum ada barang." else "Tidak ada barang bernama \"$query\".",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(shown, key = { it.itemId }) { item ->
                ItemCard(item, item.activityIds.mapNotNull { activityName[it] }, onClick = { editing = item.itemId })
            }
        }
    }

    editing?.let { id ->
        val existing = state.items.firstOrNull { it.itemId == id }
        ItemDialog(
            item = existing,
            activities = state.activities,
            onDismiss = { editing = null },
            onSave = { name, acts, onResult ->
                if (existing == null) vm.add(name, acts, onResult) else vm.update(existing.itemId, name, acts, onResult)
            },
            onDelete = existing?.let { e -> { vm.delete(e.itemId); editing = null } },
            onDone = { editing = null },
        )
    }
}

@Composable
private fun ItemCard(item: ItemStat, activities: List<String>, onClick: () -> Unit) {
    val rate = if (item.carried == 0) null else item.used.toFloat() / item.carried
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (activities.isEmpty()) "—" else activities.joinToString(" ") { it.substringBefore(' ') },
                        fontSize = 14.sp,
                    )
                    if (item.forgotten > 0) {
                        Spacer(Modifier.width(8.dp))
                        Pill("😬 ${item.forgotten}", Brivio.colors.danger, Brivio.colors.danger.copy(alpha = 0.12f))
                    }
                }
            }
            // Batang kecil: berapa persen barang ini dipakai setiap kali dibawa.
            if (rate == null) {
                Pill("Belum dibawa", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
            } else Column(Modifier.width(72.dp), horizontalAlignment = Alignment.End) {
                Text(
                    rate?.let { "${Math.round(it * 100)}%" } ?: "–",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Box(
                    Modifier
                        .padding(top = 4.dp)
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((rate ?: 0f).coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Text(
                    "${item.used}/${item.carried} dipakai",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ItemDialog(
    item: ItemStat?,
    activities: List<ActivityEntity>,
    onDismiss: () -> Unit,
    onSave: (String, Set<Long>, (ItemResult) -> Unit) -> Unit,
    onDelete: (() -> Unit)?,
    onDone: () -> Unit,
) {
    var name by remember { mutableStateOf(item?.name ?: "") }
    var selected by remember { mutableStateOf(item?.activityIds?.toSet() ?: emptySet()) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus ${item?.name}?") },
            text = { Text("Barang dilepas dari semua aktivitas dan tidak disarankan lagi. Riwayatnya tetap tersimpan untuk penelitian.") },
            confirmButton = { Button(onClick = onDelete) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item == null) "Barang baru" else "Ubah barang") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Nama barang") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Dibawa untuk aktivitas", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                activities.forEach { a ->
                    val checked = a.id in selected
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { selected = if (checked) selected - a.id else selected + a.id },
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { selected = if (checked) selected - a.id else selected + a.id })
                        Text("${a.emoji} ${a.name}")
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(top = 4.dp)) {
                        Text("Hapus barang", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(name, selected) { r ->
                        when (r) {
                            ItemResult.Ok -> onDone()
                            ItemResult.Blank -> error = "Nama tidak boleh kosong"
                            is ItemResult.NameTaken -> error = "Sudah ada barang bernama \"${r.name}\""
                        }
                    }
                },
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
