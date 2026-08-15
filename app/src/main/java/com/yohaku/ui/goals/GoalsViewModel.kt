package com.yohaku.ui.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yohaku.AppGraph
import com.yohaku.data.GoalRepository
import com.yohaku.data.UsageRepository
import com.yohaku.data.db.GoalDao
import com.yohaku.data.db.GoalEntity
import com.yohaku.domain.Goal
import com.yohaku.domain.GoalProgress
import com.yohaku.domain.goalProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 目標一覧の1行(進捗つき)。編集のため元エンティティも保持。 */
data class GoalRowUi(
    val entity: GoalEntity,
    val progress: GoalProgress,
    val appLabel: String?,   // PER_APPのみ
    val colorIndex: Int,
)

/** 目標編集ダイアログのアプリ候補。 */
data class AppChoice(val packageName: String, val label: String)

data class GoalsUiState(
    val loading: Boolean = true,
    val rows: List<GoalRowUi> = emptyList(),
    val apps: List<AppChoice> = emptyList(),
)

/**
 * 目標画面のViewModel。目標一覧+当日進捗を束ねる。
 * 個数制限は無い(ADR-0001: 行数に課金しない)。
 */
class GoalsViewModel @JvmOverloads constructor(
    private val usage: UsageRepository = AppGraph.usage,
    private val goalRepo: GoalRepository = AppGraph.goals,
    private val goalDao: GoalDao = AppGraph.db.goalDao(),
    private val today: () -> Long = AppGraph::todayEpochDay,
) : ViewModel() {

    private val _ui = MutableStateFlow(GoalsUiState())
    val ui: StateFlow<GoalsUiState> = _ui.asStateFlow()

    private val ticker = flow {
        while (true) {
            emit(Unit)
            kotlinx.coroutines.delay(TICK_MS)
        }
    }

    init {
        viewModelScope.launch {
            combine(
                goalDao.observeAll(),
                usage.observeAppMeta(),
                ticker,
            ) { goals, metas, _ ->
                goals to metas
            }.collect { (goals, metas) ->
                val day = today()
                val usageMap = if (usage.hasPermission()) usage.liveTodayMinutes(day) else emptyMap()
                val labelMap = metas.associate { it.packageName to it.label }
                val domain = goals.map { Goal(it.id, it.type, it.packageName, it.limitMinutes, it.enabled) }
                val progressById = goalProgress(domain, usageMap).associateBy { it.goal.id }
                val rows = goals.map { e ->
                    val p = progressById[e.id]
                        ?: GoalProgress(Goal(e.id, e.type, e.packageName, e.limitMinutes, e.enabled), 0, 0f)
                    GoalRowUi(
                        entity = e,
                        progress = p,
                        appLabel = e.packageName?.let { labelMap[it] ?: it },
                        colorIndex = e.packageName?.let { abs(it.hashCode()) % PALETTE } ?: 0,
                    )
                }
                val apps = metas.filterNot { it.excludedByUser }
                    .map { AppChoice(it.packageName, it.label) }
                    .sortedBy { it.label.lowercase() }
                _ui.update {
                    it.copy(loading = false, rows = rows, apps = apps)
                }
            }
        }
    }

    /** 新規/編集の保存。createdAtは新規=0(Repositoryがnow()付与)、編集=元の値を渡す。 */
    fun save(id: Long, type: Int, packageName: String?, limitMinutes: Int, createdAt: Long) {
        viewModelScope.launch {
            val entity = GoalEntity(
                id = id,
                type = type,
                packageName = packageName,
                limitMinutes = limitMinutes,
                enabled = true,
                createdAt = createdAt,
            )
            goalRepo.upsert(entity)
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { goalRepo.delete(id) }
    }

    private companion object {
        const val TICK_MS = 30_000L
        const val PALETTE = 8
    }
}
