package com.yohaku.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 再起動後にWorkerを再登録する。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            UsageSyncWorker.schedule(context.applicationContext)
        }
    }
}
