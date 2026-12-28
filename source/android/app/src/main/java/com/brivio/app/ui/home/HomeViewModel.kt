package com.brivio.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brivio.app.analysis.DashboardStats
import com.brivio.app.analysis.Insights
import com.brivio.app.data.ActivityEntity
import com.brivio.app.data.BrivioRepository
import com.brivio.app.data.SessionEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActivityCard(
    val activity: ActivityEntity,
    val itemCount: Int,
    val sessionCount: Int,
)

data class HomeUiState(
    val loading: Boolean = true,
    val activities: List<ActivityCard> = emptyList(),
    val awaitingUsage: List<SessionEntity> = emptyList(),
    val dashboard: DashboardStats? = null,
)

class HomeViewModel(private val repo: BrivioRepository) : ViewModel() {

    init {
        viewModelScope.launch { repo.ensureTemplates() }
    }

    val state: StateFlow<HomeUiState> = combine(
        repo.observeActivities(),
        repo.observeItemCounts(),
        repo.observeSessionCounts(),
        repo.observeAwaitingUsage(),
        repo.observeSnapshot().map { Insights.dashboard(it) },
    ) { activities, itemCounts, sessionCounts, awaiting, dashboard ->
        val items = itemCounts.associate { it.activityId to it.cnt }
        val sessions = sessionCounts.associate { it.activityId to it.cnt }
        HomeUiState(
            loading = false,
            activities = activities.map { ActivityCard(it, items[it.id] ?: 0, sessions[it.id] ?: 0) },
            awaitingUsage = awaiting,
            dashboard = dashboard,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun startChecklist(activityId: Long, onStarted: (Long) -> Unit) {
        viewModelScope.launch { onStarted(repo.startSession(activityId)) }
    }

    fun startQuick(label: String, onStarted: (Long) -> Unit) {
        viewModelScope.launch { onStarted(repo.startQuickSession(label)) }
    }

    fun skipUsage(sessionId: Long) {
        viewModelScope.launch { repo.skipUsage(sessionId) }
    }
}
