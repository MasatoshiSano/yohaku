package com.yohaku.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** テーマ設定(FR-7-1)。 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,          // Material Youはオプトイン
    val quietStartMinutes: Int = 22 * 60,       // 静かな時間帯 開始(FR-3-5)。既定22:00
    val quietEndMinutes: Int = 7 * 60,          // 静かな時間帯 終了。既定7:00(翌日に跨ぐ)
    val weeklySummaryEnabled: Boolean = false,  // 週次サマリー通知はオプトイン(FR-4-3)
    val lastSummaryWeekStartEpochDay: Long = 0, // 週次サマリー送信済み週(月曜のepochDay)
    val lastConfirmedEpochDay: Long = 0,        // 確定済みの最新日(0=未初期化)
    val proCached: Boolean = false,
    val proVerifiedAtEpochDay: Long = 0,
    /** ありたい姿を一度選んだ／スキップしたか(権限後の導線用)。 */
    val intentionSettled: Boolean = false,
    /** 北極星の一言。空なら未設定(スキップ含む)。 */
    val intentionText: String = "",
    /** いまの願いを決めた日(epochDay)。0=未設定。物語の章の始まり。 */
    val intentionSetAtEpochDay: Long = 0,
    /** 通知のランタイム要求を一度でも出したか。二度は聞かないための記録。 */
    val notificationsAsked: Boolean = false,
)

internal val Context.dataStore by preferencesDataStore(name = "settings")

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun current(): AppSettings
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setQuietHours(startMinutes: Int, endMinutes: Int)
    suspend fun setWeeklySummaryEnabled(enabled: Boolean)
    suspend fun setLastSummaryWeekStart(epochDay: Long)
    suspend fun setLastConfirmedEpochDay(epochDay: Long)
    suspend fun setProCached(isPro: Boolean, verifiedAtEpochDay: Long)
    /** 願いを保存する。文言が変わったときだけ [AppSettings.intentionSetAtEpochDay] を更新する。 */
    suspend fun setIntention(text: String, epochDay: Long)
    suspend fun skipIntention()
    suspend fun setNotificationsAsked()
}

fun settingsRepository(context: Context): SettingsRepository = object : SettingsRepository {
    private val themeModeKey = intPreferencesKey("theme_mode")
    private val dynamicColorKey = booleanPreferencesKey("dynamic_color")
    private val quietStartKey = intPreferencesKey("quiet_start")
    private val quietEndKey = intPreferencesKey("quiet_end")
    private val weeklySummaryKey = booleanPreferencesKey("weekly_summary")
    private val lastSummaryWeekKey = longPreferencesKey("last_summary_week")
    private val lastConfirmedKey = longPreferencesKey("last_confirmed_day")
    private val proCachedKey = booleanPreferencesKey("pro_cached")
    private val proVerifiedKey = longPreferencesKey("pro_verified_epoch_day")
    private val intentionSettledKey = booleanPreferencesKey("intention_settled")
    private val intentionTextKey = stringPreferencesKey("intention_text")
    private val intentionSetAtKey = longPreferencesKey("intention_set_at_day")
    private val notificationsAskedKey = booleanPreferencesKey("notifications_asked")

    override val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            // 範囲外の値が入っていても落とさない(以前はIndexOutOfBoundsで起動不能になり得た)
            themeMode = ThemeMode.entries[
                (prefs[themeModeKey] ?: 0).coerceIn(0, ThemeMode.entries.lastIndex)
            ],
            dynamicColor = prefs[dynamicColorKey] ?: false,
            quietStartMinutes = prefs[quietStartKey] ?: (22 * 60),
            quietEndMinutes = prefs[quietEndKey] ?: (7 * 60),
            weeklySummaryEnabled = prefs[weeklySummaryKey] ?: false,
            lastSummaryWeekStartEpochDay = prefs[lastSummaryWeekKey] ?: 0,
            lastConfirmedEpochDay = prefs[lastConfirmedKey] ?: 0,
            proCached = prefs[proCachedKey] ?: false,
            proVerifiedAtEpochDay = prefs[proVerifiedKey] ?: 0,
            intentionSettled = prefs[intentionSettledKey] ?: false,
            intentionText = prefs[intentionTextKey].orEmpty(),
            intentionSetAtEpochDay = prefs[intentionSetAtKey] ?: 0,
            notificationsAsked = prefs[notificationsAskedKey] ?: false,
        )
    }

    override suspend fun current(): AppSettings = settings.first()

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[themeModeKey] = mode.ordinal }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[dynamicColorKey] = enabled }
    }

    override suspend fun setQuietHours(startMinutes: Int, endMinutes: Int) {
        require(startMinutes in 0 until 24 * 60 && endMinutes in 0 until 24 * 60)
        context.dataStore.edit {
            it[quietStartKey] = startMinutes
            it[quietEndKey] = endMinutes
        }
    }

    override suspend fun setWeeklySummaryEnabled(enabled: Boolean) {
        context.dataStore.edit { it[weeklySummaryKey] = enabled }
    }

    override suspend fun setLastSummaryWeekStart(epochDay: Long) {
        context.dataStore.edit { it[lastSummaryWeekKey] = epochDay }
    }

    override suspend fun setLastConfirmedEpochDay(epochDay: Long) {
        context.dataStore.edit { it[lastConfirmedKey] = epochDay }
    }

    override suspend fun setProCached(isPro: Boolean, verifiedAtEpochDay: Long) {
        context.dataStore.edit {
            it[proCachedKey] = isPro
            it[proVerifiedKey] = verifiedAtEpochDay
        }
    }

    override suspend fun setIntention(text: String, epochDay: Long) {
        val trimmed = text.trim()
        context.dataStore.edit { prefs ->
            val previous = prefs[intentionTextKey].orEmpty()
            prefs[intentionTextKey] = trimmed
            prefs[intentionSettledKey] = true
            // 願いが変わったら新しい章が始まる。同じ文言の保存し直しでは章を切らない
            // (誤字直しのたびに4週間の物語が消えるのを避ける)
            if (previous != trimmed || (prefs[intentionSetAtKey] ?: 0L) == 0L) {
                prefs[intentionSetAtKey] = epochDay
            }
        }
    }

    override suspend fun skipIntention() {
        context.dataStore.edit {
            it[intentionSettledKey] = true
            // 文言は触らない(再編集で以前の選択が残る場合もある)
        }
    }

    override suspend fun setNotificationsAsked() {
        context.dataStore.edit { it[notificationsAskedKey] = true }
    }
}
