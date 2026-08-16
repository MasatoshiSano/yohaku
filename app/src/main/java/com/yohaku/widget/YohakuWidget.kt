package com.yohaku.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.yohaku.AppGraph
import com.yohaku.R
import com.yohaku.ui.formatDuration

/**
 * ホーム画面ウィジェット。きょうの合計と、ありたい姿の一言。
 *
 * 数字で急かすのではなく、願いを添えて置いておくだけにする。
 */
class YohakuWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val minutes = runCatching {
            if (AppGraph.usage.hasPermission()) {
                AppGraph.usage.liveTodayMinutes(AppGraph.todayEpochDay()).values.sum()
            } else {
                null
            }
        }.getOrNull()
        val intention = runCatching { AppGraph.settings.current().intentionText }
            .getOrNull().orEmpty()

        provideContent {
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.widgetBackground)
                        .padding(16.dp),
                    verticalAlignment = Alignment.Vertical.Top,
                    horizontalAlignment = Alignment.Horizontal.Start,
                ) {
                    Text(
                        text = context.getString(R.string.widget_today_label),
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 12.sp,
                        ),
                    )
                    Text(
                        text = minutes?.let { formatDuration(context, it) }
                            ?: context.getString(R.string.widget_no_permission),
                        modifier = GlanceModifier.padding(top = 2.dp),
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    Text(
                        text = intention.ifBlank { context.getString(R.string.widget_no_intention) },
                        maxLines = 2,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 12.sp,
                        ),
                    )
                }
            }
        }
    }
}

/** AppWidgetProvider本体。Manifestの<receiver>から参照される。 */
class YohakuWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = YohakuWidget()
}
