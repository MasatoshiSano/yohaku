package com.yohaku.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * モーション仕様(design.md §7.4)。
 * 完了チェック: バネ物理で「気持ちいい」を最優先。過剰な演出はしない。
 */
object Motion {
    /** 完了チェックのスケール(1.0→1.15→1.0)用スプリング。 */
    val check: SpringSpec<Float> = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)

    /** 進捗リングが満ちるアニメーション用スプリング。 */
    val ring: SpringSpec<Float> = spring(stiffness = Spring.StiffnessLow)

    /** リスト並び替えの整列用。 */
    val settle: SpringSpec<Float> = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)

    /** チェックマークのパス描画時間(ms)。 */
    const val CHECK_DRAW_MS = 300

    /** 全完了演出の波紋拡散時間(ms)。 */
    const val RIPPLE_MS = 2500
}

/**
 * モーション低減(design.md §7.4 / NFR-3)。
 * 端末のアニメーション無効設定(ANIMATOR_DURATION_SCALE=0)を尊重し、
 * trueのときspring/波紋を即時切替(クロスフェードのみ)にdegradeする。
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}
