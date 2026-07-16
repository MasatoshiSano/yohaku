package com.yohaku.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.yohaku.MainActivity
import com.yohaku.R

const val NUDGE_CHANNEL_ID = "nudge"
const val SUMMARY_CHANNEL_ID = "weekly_summary"

/** 通知チャネルを作成(冪等)。 */
fun ensureChannels(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(
        NotificationChannel(
            NUDGE_CHANNEL_ID,
            context.getString(R.string.channel_nudge),
            NotificationManager.IMPORTANCE_DEFAULT,
        ),
    )
    nm.createNotificationChannel(
        NotificationChannel(
            SUMMARY_CHANNEL_ID,
            context.getString(R.string.channel_summary),
            NotificationManager.IMPORTANCE_LOW,
        ),
    )
}

/** 通知を表示。POST_NOTIFICATIONS未許可なら黙って何もしない(design.md §5)。 */
fun showNotification(context: Context, id: Int, channelId: String, title: String, body: String) {
    val manager = NotificationManagerCompat.from(context)
    if (!manager.areNotificationsEnabled()) return

    val pending = androidx.core.app.TaskStackBuilder.create(context).run {
        addNextIntentWithParentStack(Intent(context, MainActivity::class.java))
        getPendingIntent(
            0,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    val notification = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_stat_yohaku)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setContentIntent(pending)
        .setAutoCancel(true)
        .build()

    runCatching { manager.notify(id, notification) }  // 権限取消の競合に備え防御
}
