package com.yohaku.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 日次のアプリ別前面時間。当日は15分ごとに全置換、過去日はconfirmedで確定・不変。 */
@Entity(tableName = "usage_days", primaryKeys = ["packageName", "epochDay"])
data class UsageDayEntity(
    val packageName: String,
    val epochDay: Long,
    val foregroundMs: Long,
    val updatedAt: Long,
    val confirmed: Boolean = false,
)

/** アプリのラベルキャッシュ(アンインストール後の履歴表示)+ 計測除外フラグ。 */
@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val excludedByUser: Boolean = false,
    val lastSeenAt: Long,
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: Int,              // GoalType.TOTAL / PER_APP
    val packageName: String?,   // PER_APPのみ
    val limitMinutes: Int,
    val enabled: Boolean = true,
    val createdAt: Long,
)

/** ナッジの重複送信防止(目標×日×レベルで1回)。 */
@Entity(tableName = "nudge_log", primaryKeys = ["goalId", "epochDay", "level"])
data class NudgeLogEntity(
    val goalId: Long,
    val epochDay: Long,
    val level: Int,             // 80 or 100
    val sentAt: Long,
)
