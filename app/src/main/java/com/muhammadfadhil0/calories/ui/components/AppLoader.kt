package com.muhammadfadhil0.calories.ui.components

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

/** The app's one loader (Material 3 Expressive shape-morphing indicator), so every loading state looks the same. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppLoader(modifier: Modifier = Modifier) {
    LoadingIndicator(
        modifier = modifier,
        color = MaterialTheme.colorScheme.primary,
        polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons
    )
}

@Preview(showBackground = true)
@Composable
private fun AppLoaderPreview() {
    CaloriesTheme(dynamicColor = false) { AppLoader() }
}
