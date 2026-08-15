package com.yohaku.ui

import android.content.Context
import com.yohaku.R
import com.yohaku.domain.Comparison
import com.yohaku.domain.Trend

/** 分を「N時間M分」/「M分」に整形。 */
fun formatDuration(context: Context, minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> context.getString(R.string.dur_h_m, h, m)
        h > 0 -> context.getString(R.string.dur_h, h)
        else -> context.getString(R.string.dur_m, m)
    }
}

/** 比較を「昨日より23分すくない」等のやさしい文に。 */
fun formatComparison(context: Context, label: String, c: Comparison): String {
    val dur = formatDuration(context, c.diffMinutes)
    return when (c.trend) {
        Trend.LESS -> context.getString(R.string.cmp_less, label, dur)
        Trend.MORE -> context.getString(R.string.cmp_more, label, dur)
        Trend.SAME -> context.getString(R.string.cmp_same, label)
    }
}
