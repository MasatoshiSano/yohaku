package com.yohaku.ui.intention

import com.yohaku.R

/** 願いににじむ時間帯・曜日。ユーザーには見せず、手段提案の材料にする。 */
enum class IntentionWhen {
    EVENING,
    MORNING,
    MIDDAY,
    WEEKDAY,
    WEEKEND,
    ALWAYS,
}

data class MeansOffer(
    val promptRes: Int,
    val detailRes: Int,
    val limitMinutes: Int,
)

data class IntentionOption(
    val textRes: Int,
    val whenTag: IntentionWhen,
    val means: MeansOffer?,
    /** 複数選時、どれを1件の提案にするかの優先度(小さいほど優先)。 */
    val priority: Int,
)

/**
 * 表=ロマンチックな願い / 裏=時間帯と手段。
 * いまの計測は合計上限のみなので、手段は「1日の合計」のやさしい提案に落とす。
 */
val INTENTION_OPTIONS = listOf(
    IntentionOption(
        textRes = R.string.intention_option_evening,
        whenTag = IntentionWhen.EVENING,
        means = MeansOffer(
            promptRes = R.string.means_prompt_evening,
            detailRes = R.string.means_detail_total,
            limitMinutes = 90,
        ),
        priority = 0,
    ),
    IntentionOption(
        textRes = R.string.intention_option_morning,
        whenTag = IntentionWhen.MORNING,
        means = MeansOffer(
            promptRes = R.string.means_prompt_morning,
            detailRes = R.string.means_detail_total,
            limitMinutes = 120,
        ),
        priority = 1,
    ),
    IntentionOption(
        textRes = R.string.intention_option_midday,
        whenTag = IntentionWhen.MIDDAY,
        means = MeansOffer(
            promptRes = R.string.means_prompt_midday,
            detailRes = R.string.means_detail_total,
            limitMinutes = 90,
        ),
        priority = 2,
    ),
    IntentionOption(
        textRes = R.string.intention_option_weekday,
        whenTag = IntentionWhen.WEEKDAY,
        means = MeansOffer(
            promptRes = R.string.means_prompt_weekday,
            detailRes = R.string.means_detail_total,
            limitMinutes = 120,
        ),
        priority = 3,
    ),
    IntentionOption(
        textRes = R.string.intention_option_weekend,
        whenTag = IntentionWhen.WEEKEND,
        means = MeansOffer(
            promptRes = R.string.means_prompt_weekend,
            detailRes = R.string.means_detail_total,
            limitMinutes = 150,
        ),
        priority = 4,
    ),
    IntentionOption(
        textRes = R.string.intention_option_warmth,
        whenTag = IntentionWhen.ALWAYS,
        means = null, // 気づきだけ。手段は提案しない
        priority = 5,
    ),
)

/** 選んだ願いから、提案する手段を1つだけ選ぶ。 */
fun pickMeansOffer(selectedIndexes: Set<Int>): MeansOffer? =
    selectedIndexes
        .mapNotNull { INTENTION_OPTIONS.getOrNull(it) }
        .filter { it.means != null }
        .minByOrNull { it.priority }
        ?.means
