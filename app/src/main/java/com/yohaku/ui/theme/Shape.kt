package com.yohaku.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** 大きめの角丸で柔らかく(design.md §7.3)。カード=24dp。 */
val YohakuShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** 余白トークン。罫線でなく余白と面で区切る。 */
object Spacing {
    val screen = 24.dp   // 画面外周
    val card = 12.dp     // カード間
    val inner = 16.dp    // カード内
    val touchTarget = 48.dp
}
