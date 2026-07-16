package com.yohaku

import android.content.Context
import com.yohaku.data.BillingRepository
import com.yohaku.data.SettingsRepository
import com.yohaku.data.fakeBillingRepository
import com.yohaku.data.playBillingRepository
import com.yohaku.data.settingsRepository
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
