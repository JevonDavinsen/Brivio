package com.brivio.app.ui.edit

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.brivio.app.data.BrivioRepository
import com.brivio.app.data.EMOJI_CHOICES
import com.brivio.app.ui.brivioViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditUiState(
    val loaded: Boolean = false,
    val isNew: Boolean = true,
    val name: String = "",
    val emoji: String = EMOJI_CHOICES.first(),
    val items: List<String> = emptyList(),
)

class EditActivityViewModel(private val repo: BrivioRepository, private val activityId: Long?) : ViewModel() {
    private val _state = MutableStateFlow(EditUiState(isNew = activityId == null, loaded = activityId == null))
    val state: StateFlow<EditUiState> = _state.asStateFlow()

    val catalog: StateFlow<List<String>> = repo.observeItems()
        .map { list -> list.filter { !it.archived }.map { it.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (activityId != null) {
            viewModelScope.launch {
                val a = repo.getActivity(activityId) ?: return@launch
                val items = repo.itemsOf(activityId).map { it.name }
                _state.value = EditUiState(loaded = true, isNew = false, name = a.name, emoji = a.emoji, items = items)
            }
        }
    }

    fun setName(v: String) = _state.update { it.copy(name = v) }
    fun setEmoji(v: String) = _state.update { it.copy(emoji = v) }

    fun addItem(raw: String): Boolean {
        val name = raw.trim()
        if (name.isEmpty() || _state.value.items.any { it.equals(name, ignoreCase = true) }) return false
        _state.update { it.copy(items = it.items + name) }
        return true
    }

    fun removeItem(index: Int) = _state.update { it.copy(items = it.items.filterIndexed { i, _ -> i != index }) }

    fun save(onDone: () -> Unit) {
        val s = _state.value
        if (s.name.isBlank()) return
        viewModelScope.launch {
            repo.saveActivity(activityId, s.name, s.emoji, s.items)
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = activityId ?: return
        viewModelScope.launch {
            repo.archiveActivity(id)
            onDone()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditActivityScreen(activityId: Long?, onBack: () -> Unit) {
    val vm = brivioViewModel(key = "edit-${activityId ?: "new"}") { EditActivityViewModel(it, activityId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    var newItem by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "Aktivitas baru" else "Ubah aktivitas") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
                },
                actions = {
                    if (!state.isNew) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Hapus aktivitas") }
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Button(
                        onClick = { vm.save(onBack) },
                        enabled = state.loaded && state.name.isNotBlank(),
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp).height(52.dp),
                    ) { Text("Simpan", style = MaterialTheme.typography.titleMedium) }
                }
            }
        },
    ) { inner ->
        if (!state.loaded) return@Scaffold
        val existing = state.items.map { it.lowercase() }.toSet()
        val matches = if (newItem.isBlank()) emptyList()
        else catalog.filter { it.contains(newItem.trim(), ignoreCase = true) && it.lowercase() !in existing }.take(5)

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = vm::setName,
                    label = { Text("Nama aktivitas") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                EmojiPicker(state.emoji, vm::setEmoji, Modifier.padding(vertical = 12.dp))
                Text("Barang yang dibawa", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    OutlinedTextField(
                        value = newItem,
                        onValueChange = { newItem = it },
                        placeholder = { Text("mis. Payung") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { if (vm.addItem(newItem)) newItem = "" }) {
                        Icon(Icons.Default.Add, contentDescription = "Tambah barang")
                    }
                }
                matches.forEach { m ->
                    TextButton(onClick = { if (vm.addItem(m)) newItem = "" }) { Text("+ $m") }
                }
                Spacer(Modifier.size(8.dp))
            }
            if (state.items.isEmpty()) {
                item {
                    Text("Belum ada barang.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            itemsIndexed(state.items, key = { _, name -> name.lowercase() }) { index, name ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                        IconButton(onClick = { vm.removeItem(index) }) { Icon(Icons.Default.Close, contentDescription = "Hapus $name") }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus aktivitas?") },
            text = { Text("Aktivitas disembunyikan dari Beranda. Riwayatnya tetap tersimpan untuk penelitian.") },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    vm.delete(onBack)
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmojiPicker(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        EMOJI_CHOICES.forEach { e ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (e == selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onSelect(e) },
            ) { Text(e, fontSize = 20.sp) }
        }
    }
}
