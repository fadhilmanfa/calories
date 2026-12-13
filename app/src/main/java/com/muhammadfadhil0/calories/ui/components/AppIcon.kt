package com.muhammadfadhil0.calories.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

/** Launcher icon is an adaptive-icon XML, so its two layers are drawn here instead of painterResource(mipmap). */
@Composable
fun AppIcon(modifier: Modifier = Modifier, size: Dp = 80.dp) {
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(size)
            .shadow(elevation = 2.dp, shape = shape)
            .clip(shape)
    ) {
        Image(painterResource(R.drawable.ic_launcher_background), contentDescription = null, modifier = Modifier.fillMaxSize())
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

@Preview
@Composable
private fun AppIconPreview() {
    CaloriesTheme(dynamicColor = false) { AppIcon() }
}
