package com.yohaku.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// ブランドカラートークン(design.md §8)
// 「静かなアプリ」シリーズ共通のオフホワイト基調 + ダスティブルーのアクセント(つづく=セージと色で識別)

// Light
val SurfaceLight = Color(0xFFFAF9F6)
val SurfaceContainerLight = Color(0xFFF0EFEC)
val PrimaryLight = Color(0xFF7D96AD)     // ダスティブルー
val OnPrimaryLight = Color(0xFF1D262E)   // 青上の文字は白でなく濃紺(WCAG AA)
val OnSurfaceLight = Color(0xFF2B2E32)
val OnSurfaceVariantLight = Color(0xFF6E7378)
val OutlineVariantLight = Color(0xFFE1E1DE)

// Dark(青みのあるダーク)
val SurfaceDark = Color(0xFF1A1E22)
val SurfaceContainerDark = Color(0xFF23282D)
val PrimaryDark = Color(0xFF9FB5C9)
val OnPrimaryDark = Color(0xFF1D262E)
val OnSurfaceDark = Color(0xFFE3E5E8)
val OnSurfaceVariantDark = Color(0xFF9AA0A6)
val OutlineVariantDark = Color(0xFF333A40)

val LightColors = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = Color(0xFFDCE5EE),
    onPrimaryContainer = Color(0xFF25313B),
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = Color(0xFFE9E8E4),
    surfaceVariant = SurfaceContainerLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outlineVariant = OutlineVariantLight,
    secondary = OnSurfaceVariantLight,
    onSecondary = SurfaceLight,
    // SegmentedButton等の選択状態。M3デフォルト(紫)を防ぎブランドのブルー系に
    secondaryContainer = Color(0xFFDCE5EE),
    onSecondaryContainer = Color(0xFF25313B),
)

val DarkColors = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = Color(0xFF334049),
    onPrimaryContainer = Color(0xFFD5E1EC),
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = Color(0xFF2B3137),
    surfaceVariant = SurfaceContainerDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outlineVariant = OutlineVariantDark,
    secondary = OnSurfaceVariantDark,
    onSecondary = SurfaceDark,
    secondaryContainer = Color(0xFF334049),
    onSecondaryContainer = Color(0xFFD5E1EC),
)

/**
 * アプリ識別色パレット(8色・低彩度)。目標のアプリ別内訳やチャートの系列色に使う。
 * 順序が意味を持つ場合があるため追加は末尾のみ。
 */
val AppColorsLight = listOf(
    Color(0xFF7D96AD), // ダスティブルー
    Color(0xFF7C9A83), // セージ
    Color(0xFFC08765), // テラコッタ
    Color(0xFFC2A356), // マスタード
    Color(0xFFA58A99), // モーヴ
    Color(0xFF6FA3A0), // ミュートティール
    Color(0xFFA39C8D), // ウォームグレー
    Color(0xFF96738C), // プラム
)

val AppColorsDark = listOf(
    Color(0xFF9FB5C9),
    Color(0xFF9DBBA4),
    Color(0xFFD4A385),
    Color(0xFFD4BC7C),
    Color(0xFFBFA7B4),
    Color(0xFF92BDBA),
    Color(0xFFBCB5A6),
    Color(0xFFB294A8),
)

fun appColor(index: Int, dark: Boolean): Color {
    val palette = if (dark) AppColorsDark else AppColorsLight
    return palette[index.mod(palette.size)]
}
