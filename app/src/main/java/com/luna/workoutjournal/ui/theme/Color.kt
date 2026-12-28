package com.luna.workoutjournal.ui.theme

import androidx.compose.ui.graphics.Color
import com.luna.workoutjournal.domain.HeatLevel

val Background = Color(0xFF000000)
val Raised = Color(0xFF111111)
val Control = Color(0xFF242424)
val Outline = Color(0xFF3D3D3D)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFA3A3A3)
val TabInactive = Color(0xFFB5B5B5)

/** A text field's edge, and a mistake's message on the account pages. */
val FieldOutline = Color(0xFF6B6B6B)
val Mistake = Color(0xFFFFB3BD)

/** For actions that take something away. */
val Destructive = Color(0xFFFF453A)

/** Volume on the heatmap only. Kept out of the color scheme so no control picks up orange. */
object HeatColors {
    val level1 = Color(0xFF4A1B0D)
    val level2 = Color(0xFF8C3012)
    val level3 = Color(0xFFD94A14)
    val level4 = Color(0xFFFF8A4C)
    val newBest = Color(0xFFFFE9DC)
}

fun heatColor(level: HeatLevel): Color = when (level) {
    HeatLevel.ONE -> HeatColors.level1
    HeatLevel.TWO -> HeatColors.level2
    HeatLevel.THREE -> HeatColors.level3
    HeatLevel.FOUR -> HeatColors.level4
    HeatLevel.NEW_BEST -> HeatColors.newBest
}
