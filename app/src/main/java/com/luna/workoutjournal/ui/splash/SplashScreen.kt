package com.luna.workoutjournal.ui.splash

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.theme.WorkoutJournalTheme
import com.luna.workoutjournal.ui.theme.archivo

// Only for the splash; HeatColors are for volume.
internal val PlateUnlit = Color(0xFF1C1C1C)
internal val InnerPlateLit = Color(0xFFFF8A4C)
internal val OuterPlateLit = Color(0xFFD94A14)

@Composable
fun SplashScreen(
    // Lambdas, so an animating color is read at draw time and nothing recomposes.
    innerPlates: () -> Color,
    outerPlates: () -> Color,
    modifier: Modifier = Modifier
) {
    val appName = stringResource(R.string.app_name)
    // Sized in dp so the system text size has no effect: the name is part of the logo.
    val textSize = with(LocalDensity.current) { 42.dp.toSp() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clearAndSetSemantics { contentDescription = appName },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            Box(Modifier.size(width = 270.dp, height = 164.dp)) {
                LogoLayer(R.drawable.logo_pages)
                LogoLayer(R.drawable.logo_plates_inner, innerPlates)
                LogoLayer(R.drawable.logo_plates_outer, outerPlates)
            }
            Text(
                text = appName.replace(' ', '\n'),
                color = Color.White,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = archivo(850, 115f),
                    fontWeight = FontWeight(850),
                    fontSize = textSize,
                    lineHeight = textSize,
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.None
                    ),
                    letterSpacing = (-0.035).em
                )
            )
        }
    }
}

@Composable
private fun LogoLayer(drawable: Int, tint: (() -> Color)? = null) {
    Image(
        painter = painterResource(drawable),
        contentDescription = null,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { colorFilter = tint?.let { ColorFilter.tint(it()) } }
    )
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SplashScreenPreview() {
    WorkoutJournalTheme {
        SplashScreen(innerPlates = { InnerPlateLit }, outerPlates = { OuterPlateLit })
    }
}
