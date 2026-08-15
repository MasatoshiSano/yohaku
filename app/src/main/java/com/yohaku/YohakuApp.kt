package com.yohaku

import android.app.Application
import androidx.work.Configuration
import com.yohaku.data.migrateLegacyState
import com.yohaku.work.UsageSyncWorker
import com.yohaku.work.ensureChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class YohakuApp : Application(), Configuration.Provider {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // WorkManagerのオンデマンド初期化(startupプロバイダに依存しない)
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        ensureChannels(this)
        UsageSyncWorker.schedule(this)
        appScope.launch {
            // 旧ビルドからの上書きインストールで取り残される状態を先に拾う
            runCatching {
                migrateLegacyState(this@YohakuApp, AppGraph.reflections, AppGraph.todayEpochDay())
            }
            AppGraph.billing.refresh()
        }
    }
}
