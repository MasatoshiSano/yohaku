package com.yohaku

import android.content.Context
import com.yohaku.data.BillingRepository
import com.yohaku.data.GoalRepository
import com.yohaku.data.ReflectionRepository
import com.yohaku.data.SettingsRepository
import com.yohaku.data.UsageCollector
import com.yohaku.data.UsageRepository
import com.yohaku.data.db.YohakuDatabase
import com.yohaku.data.fakeBillingRepository
import com.yohaku.data.goalRepository
import com.yohaku.data.playBillingRepository
import com.yohaku.data.reflectionRepository
import com.yohaku.data.settingsRepository
import com.yohaku.data.usageCollector
import com.yohaku.data.usageRepository
import com.yohaku.domain.epochDayOf
import java.time.Instant
import java.time.ZoneId

/**
 * 手動DIコンテナ。Application.onCreate()で初期化。
 * Worker/Widget/通知レシーバもここを参照する(メインプロセス限定)。
 */
object AppGraph {
    lateinit var appContext: Context
        private set

    val settings: SettingsRepository by lazy { settingsRepository(appContext) }

    val db: YohakuDatabase by lazy { YohakuDatabase.build(appContext) }

    val collector: UsageCollector by lazy { usageCollector(appContext) }

    val usage: UsageRepository by lazy { usageRepository(appContext, db, collector) }

    val goals: GoalRepository by lazy { goalRepository(db) }

    val reflections: ReflectionRepository by lazy { reflectionRepository(db) }

    /** 今日のepochDay(0:00固定)。 */
    fun todayEpochDay(): Long = epochDayOf(Instant.now(), ZoneId.systemDefault())

    val billing: BillingRepository by lazy {
        if (BuildConfig.DEBUG) {
            fakeBillingRepository(settings) { todayEpochDay() }
        } else {
            playBillingRepository(appContext, settings) { todayEpochDay() }
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}
