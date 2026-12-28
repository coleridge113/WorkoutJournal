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

/** A screen's large total, [size] sp high. */
fun totalStyle(size: Int, letterSpacing: Float): TextStyle =
    archivoStyle(weight = 850, size = size, lineHeight = size, width = 115f)
        .copy(letterSpacing = letterSpacing.em)

val Typography = Typography(
    // A playlist's own page title
    displaySmall = archivoStyle(weight = 850, size = 44, lineHeight = 48, width = 115f)
        .copy(letterSpacing = (-0.035).em),
    // Page title
    headlineLarge = archivoStyle(weight = 850, size = 34, lineHeight = 44, width = 115f)
        .copy(letterSpacing = (-0.03).em),
    // Row and dialog title
    headlineSmall = archivoStyle(weight = 800, size = 24, lineHeight = 28, width = 112f)
        .copy(letterSpacing = (-0.02).em),
    // An exercise's name in a list
    titleMedium = archivoStyle(weight = 700, size = 17, lineHeight = 23),
    // Body
    bodyLarge = archivoStyle(weight = 400, size = 16, lineHeight = 22),
    // Secondary
    bodyMedium = archivoStyle(weight = 400, size = 14, lineHeight = 20),
    // Tab and button label
    labelLarge = archivoStyle(weight = 700, size = 15, lineHeight = 20),
    // Card caption
    labelSmall = archivoStyle(weight = 400, size = 13, lineHeight = 18)
)
