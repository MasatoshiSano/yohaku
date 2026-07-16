package com.yohaku.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * ローカル日付(0:00固定)。集計・保存の日付は必ずこれを経由する(design.md §10-1)。
 * Yohakuはシステムのスクリーンタイム集計と一致させるため「1日の開始時刻」設定を持たない。
 */
fun epochDayOf(instant: Instant, zone: ZoneId): Long =
    instant.atZone(zone).toLocalDate().toEpochDay()

/** epochDayの0:00のepochMilli(その日の集計窓の開始)。 */
fun startOfDayMillis(epochDay: Long, zone: ZoneId): Long =
    LocalDate.ofEpochDay(epochDay).atStartOfDay(zone).toInstant().toEpochMilli()
