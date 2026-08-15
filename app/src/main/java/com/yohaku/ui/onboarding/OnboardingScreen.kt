package com.yohaku.ui.onboarding

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.yohaku.R
import com.yohaku.ui.rememberUsagePermissionState
import com.yohaku.ui.theme.Spacing

/**
 * 使用状況アクセスのオンボーディング(FR-1-2)。
 * 価値説明 → 設定誘導 → ON_RESUMEで自動検知。
 *
 * 通知のおねがいはここでは扱わない。画面の寿命に紐づけると、設定画面へ行っている間に
 * プロセスが死んだとき二度と要求されなくなるため、NavHost側の永続フラグで管理する
 * ([NotificationPermissionScreen])。
 */
@Composable
fun OnboardingScreen(onGranted: () -> Unit) {
    val context = LocalContext.current
    val permission = rememberUsagePermissionState()
    var openFailed by remember { mutableStateOf(false) }

    LaunchedEffect(permission.granted) {
        if (permission.granted == true) onGranted()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.inner))
        Text(
            text = stringResource(R.string.onboarding_privacy),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.inner))
        Text(
            text = stringResource(R.string.onboarding_permission_why),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (openFailed) {
            Spacer(Modifier.height(Spacing.inner))
            Text(
                text = stringResource(R.string.onboarding_open_settings_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(Spacing.screen))
        Button(
            onClick = { openFailed = !openUsageAccessSettings(context) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.onboarding_open_settings))
        }
    }
}

/**
 * 使用状況アクセスの設定画面を開く。開けたら true。
 *
 * 一部OEM(Xiaomi/Huawei等)ではACTION_USAGE_ACCESS_SETTINGSが解決できず
 * ActivityNotFoundExceptionでクラッシュしていたため、端末設定へ縮退する。
 */
private fun openUsageAccessSettings(context: Context): Boolean {
    val candidates = listOf(
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (intent in candidates) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return true
    }
    return false
}
