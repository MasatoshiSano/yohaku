package com.yohaku.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yohaku.AppGraph
import kotlinx.coroutines.launch

/**
 * 使用状況アクセス権限の状態。[granted] が null の間は判定中。
 *
 * 判定はUsageStatsManagerへのbinder IPCを伴うため、コンポジション中に直接呼ばず
 * コルーチンで実行する(以前はNavHost/Onboardingがリコンポーズのたびにメインスレッドで
 * 実行していた)。設定画面から戻ったとき(ON_RESUME)に自動で再判定する。
 */
class UsagePermissionState internal constructor() {
    var granted by mutableStateOf<Boolean?>(null)
        internal set
}

@Composable
fun rememberUsagePermissionState(): UsagePermissionState {
    val state = remember { UsagePermissionState() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val check = { scope.launch { state.granted = AppGraph.usage.hasPermission() } }
        check()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) check()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return state
}
