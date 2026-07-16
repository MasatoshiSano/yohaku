package com.yohaku.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * 計測から自動除外する既定パッケージ集合(FR-1-4 / critic M-6)。
 * 自アプリ・systemui・デフォルトランチャー・ランチャーから起動不能なシステム系。
 * 手動除外(excludedByUser)はこの上に乗る。
 */
fun defaultExcludedPackages(context: Context): Set<String> {
    val pm = context.packageManager
    val result = mutableSetOf(context.packageName, "com.android.systemui")

    // デフォルトランチャー
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        ?.let(result::add)

    return result
}

/**
 * そのパッケージがランチャーから起動可能か(=ユーザーが「使う」対象か)。
 * 起動不能なシステムサービスを内訳から除くのに使う。
 */
fun isLaunchable(context: Context, packageName: String): Boolean =
    context.packageManager.getLaunchIntentForPackage(packageName) != null
