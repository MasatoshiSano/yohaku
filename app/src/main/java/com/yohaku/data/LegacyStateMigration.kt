package com.yohaku.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first

/**
 * 旧ビルドのDataStoreから、現在の置き場所へ引き継ぐ。
 *
 * 端末に前のビルドが入ったまま上書きインストールされる経路のためのもの。
 * Roomのスキーマは MIGRATION_1_2 が見るが、DataStoreには移行の仕組みが無いので
 * ここで明示的に拾う。放置すると:
 *
 * - `intention_set_at_day` が無いまま願いだけが残り、物語が永久に
 *   「まず、ありたい姿を決めてください」になる(願いは設定済みなのに)
 * - 最後の ○/△ が誰にも読まれない孤児になる
 */

/** 旧: 直近の自己申告(1件だけ保持していた)。 */
private val legacyReflectionDayKey = longPreferencesKey("last_reflection_day")
private val legacyReflectionMarkKey = intPreferencesKey("last_reflection_mark")

private val intentionTextKey = stringPreferencesKey("intention_text")
private val intentionSetAtKey = longPreferencesKey("intention_set_at_day")

/**
 * 章の開始日を埋めるべきなら、その日を返す。不要なら null。
 *
 * 願いはあるのに開始日が無い = 旧ビルドから上がってきた状態。
 * 「いつ決めたか」は記録が無いので遡らず、今日を章の始まりにする。
 * 過去に遡ると、○/△ の記録が無い期間について物語を語ることになり嘘になる。
 */
fun intentionStartToBackfill(intentionText: String, currentSetAt: Long, today: Long): Long? =
    if (intentionText.isNotBlank() && currentSetAt <= 0L) today else null

/** 旧ビルドの状態を引き継ぐ。何度呼んでも安全(引き継いだキーは消す)。 */
suspend fun migrateLegacyState(
    context: Context,
    reflections: ReflectionRepository,
    todayEpochDay: Long,
) {
    val prefs = context.dataStore.data.first()

    val backfill = intentionStartToBackfill(
        intentionText = prefs[intentionTextKey].orEmpty(),
        currentSetAt = prefs[intentionSetAtKey] ?: 0L,
        today = todayEpochDay,
    )

    // 旧形式の自己申告をRoomへ移してから、旧キーを落とす
    val legacyDay = prefs[legacyReflectionDayKey]
    val legacyMark = prefs[legacyReflectionMarkKey]
    if (legacyDay != null && legacyDay > 0L && legacyMark != null) {
        val mark = ReflectionMark.entries
            .getOrNull(legacyMark.coerceIn(0, ReflectionMark.entries.lastIndex))
        if (mark != null && mark != ReflectionMark.NONE) {
            reflections.record(legacyDay, mark)
        }
    }

    if (backfill == null && legacyDay == null && legacyMark == null) return

    context.dataStore.edit { store ->
        if (backfill != null) store[intentionSetAtKey] = backfill
        store.remove(legacyReflectionDayKey)
        store.remove(legacyReflectionMarkKey)
    }
}
