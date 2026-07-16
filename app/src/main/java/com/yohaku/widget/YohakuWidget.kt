package com.yohaku.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.text.Text

/**
 * ホーム画面ウィジェット。Phase 4で本実装(今日の合計+目標リング)。
 * 現状は最小のプレースホルダ(WidgetUpdater/Workerからの参照を満たす)。
 */
class YohakuWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Text("よはく") }
    }
}
