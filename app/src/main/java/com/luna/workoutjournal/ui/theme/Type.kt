package com.luna.workoutjournal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.luna.workoutjournal.R

/** Archivo is one variable font; [width] is a percentage, 100 being normal. */
@OptIn(ExperimentalTextApi::class)
fun archivo(weight: Int, width: Float): FontFamily = FontFamily(
    Font(
        resId = R.font.archivo,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(
            FontVariation.weight(weight),
            FontVariation.width(width)
        )
    )
)

private fun archivoStyle(weight: Int, size: Int, lineHeight: Int, width: Float = 100f) = TextStyle(
    fontFamily = archivo(weight, width),
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontFeatureSettings = "tnum"
)

val Typography = Typography(
    // Page title
    headlineLarge = archivoStyle(weight = 850, size = 34, lineHeight = 44, width = 115f)
        .copy(letterSpacing = (-0.03).em),
    // Body
    bodyLarge = archivoStyle(weight = 400, size = 16, lineHeight = 22),
    // Secondary
    bodyMedium = archivoStyle(weight = 400, size = 14, lineHeight = 20),
    // Tab label
    labelLarge = archivoStyle(weight = 700, size = 15, lineHeight = 20)
)
