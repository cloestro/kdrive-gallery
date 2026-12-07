package com.cloestro.kdrivegallery.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

@Composable
fun isCompactScreen(): Boolean {
    val config = LocalConfiguration.current
    return config.screenWidthDp < 390 || config.screenHeightDp < 520
}
