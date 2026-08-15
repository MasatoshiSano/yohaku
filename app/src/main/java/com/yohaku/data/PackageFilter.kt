package com.yohaku.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * 計測から自動除外する既定パッケージ集合(FR-1-4 / critic M-6)。
 * 自アプリ・systemui・デフォルトランチャー。
 * 手動除外(excludedByUser)はこの上に乗る。
 *
 * resolveActivityはbinder IPCなので、呼び出し側でキャッシュすること
 * ([cachedDefaultExcludedPackages])。
 */
fun defaultExcludedPackages(context: Context): Set<String> {
    val pm = context.packageManager
    val result = mutableSetOf(context.packageName, "com.android.systemui")

    // デフォルトランチャー
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    runCatching {
        pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }.getOrNull()?.let(result::add)

    return result
}

/**
 * [defaultExcludedPackages] のプロセス内キャッシュ。
 * 集計のたびにPackageManagerへ問い合わせないための薄いメモ化で、
 * デフォルトランチャーの変更は次回プロセス起動で反映される。
 */
fun cachedDefaultExcludedPackages(context: Context): Set<String> {
    cache?.let { return it }
    return defaultExcludedPackages(context).also { cache = it }
}

@Volatile
private var cache: Set<String>? = null
