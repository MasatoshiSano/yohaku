package com.yohaku.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

/** ウィジェット更新の共通入口。Phase 4でYohakuWidget実装後に有効化。 */
object WidgetUpdater {
    suspend fun updateAll(context: Context) {
        runCatching { YohakuWidget().updateAll(context) }
    }
}
