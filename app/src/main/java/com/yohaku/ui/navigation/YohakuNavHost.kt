package com.yohaku.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yohaku.AppGraph
import com.yohaku.data.AppSettings
import com.yohaku.ui.goals.GoalsScreen
import com.yohaku.ui.history.HistoryScreen
import com.yohaku.ui.intention.IntentionScreen
import com.yohaku.ui.onboarding.NotificationPermissionScreen
import com.yohaku.ui.onboarding.OnboardingScreen
import com.yohaku.ui.onboarding.needsNotificationPermission
import com.yohaku.ui.paywall.PaywallScreen
import com.yohaku.ui.rememberUsagePermissionState
import com.yohaku.ui.settings.SettingsScreen
import com.yohaku.ui.story.StoryScreen
import com.yohaku.ui.today.TodayScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val INTENTION = "intention"
    const val TODAY = "today"
    const val GOALS = "goals"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val STORY = "story"
    const val PAYWALL = "paywall"
}

@Composable
fun YohakuNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val settings by AppGraph.settings.settings.collectAsState(initial = AppSettings())

    // 権限判定はIPCを伴うのでコンポジション中に同期実行しない。判定できるまで描画を待つ。
    val permission = rememberUsagePermissionState()
    val context = LocalContext.current
    val needsNotify = remember { needsNotificationPermission(context) }
    var startDestination by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(permission.granted) {
        val granted = permission.granted
        // startDestinationは一度決めたら固定(後から変えるとNavHostが作り直される)
        if (startDestination == null && granted != null) {
            startDestination = if (granted) Routes.TODAY else Routes.ONBOARDING
        }
    }
    val start = startDestination ?: return

    NavHost(navController = navController, startDestination = start, modifier = modifier) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onGranted = {
                    val next = if (settings.intentionSettled) Routes.TODAY else Routes.INTENTION
                    navController.navigate(next) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.INTENTION) {
            val fromSettings = settings.intentionSettled
            IntentionScreen(
                initialText = settings.intentionText,
                // 初回だけスキップ可。設定からの再編集では戻るで抜ける
                allowSkip = !fromSettings,
                onBack = if (fromSettings) {
                    { navController.popBackStack() }
                } else {
                    null
                },
                onDone = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Routes.TODAY) {
                            popUpTo(Routes.INTENTION) { inclusive = true }
                        }
                    }
                },
            )
        }
        composable(Routes.TODAY) {
            // 通知のおねがいは永続フラグで一度だけ。オンボーディングを通らずここへ来た
            // 経路(権限付与中にプロセスが死んだ等)でも取りこぼさない
            if (needsNotify && !settings.notificationsAsked) {
                NotificationPermissionScreen(onDone = { /* settings更新で再compose */ })
            } else if (!settings.intentionSettled) {
                IntentionScreen(
                    initialText = settings.intentionText,
                    allowSkip = true,
                    onDone = { /* settings更新で再composeされきょうへ */ },
                )
            } else {
                TodayScreen(
                    onOpenGoals = { navController.navigate(Routes.GOALS) { launchSingleTop = true } },
                    onOpenHistory = { navController.navigate(Routes.HISTORY) { launchSingleTop = true } },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                )
            }
        }
        composable(Routes.GOALS) {
            GoalsScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.HISTORY) {
            HistoryScreen(
                onBack = { navController.popBackStack() },
                onOpenStory = { navController.navigate(Routes.STORY) { launchSingleTop = true } },
            )
        }
        composable(Routes.STORY) {
            StoryScreen(
                onBack = { navController.popBackStack() },
                onOpenPaywall = { navController.navigate(Routes.PAYWALL) { launchSingleTop = true } },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenPaywall = { navController.navigate(Routes.PAYWALL) },
                onEditIntention = { navController.navigate(Routes.INTENTION) },
            )
        }
        composable(Routes.PAYWALL) {
            PaywallScreen(onClose = { navController.popBackStack() })
        }
    }
}
