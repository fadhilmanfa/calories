package com.muhammadfadhil0.calories

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import com.muhammadfadhil0.calories.ui.components.AppDestination
import com.muhammadfadhil0.calories.ui.components.CaloriesBottomBar
import com.muhammadfadhil0.calories.ui.components.ScanBottomSheet
import com.muhammadfadhil0.calories.ui.pages.Home
import com.muhammadfadhil0.calories.ui.pages.Profile
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CaloriesTheme(dynamicColor = false) {
                CaloriesApp()
            }
        }
    }
}

@Composable
fun CaloriesApp() {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }
    var showScanSheet by rememberSaveable { mutableStateOf(false) }

    if (showScanSheet) ScanBottomSheet(onDismiss = { showScanSheet = false })

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            CaloriesBottomBar(
                selectedDestination = currentDestination,
                onDestinationSelected = { currentDestination = it },
                onScanClick = { showScanSheet = true }
            )
        }
    ) { innerPadding ->
        when (currentDestination) {
            // Home runs behind the bottom bar so the sheet reaches the screen bottom; the Scan button draws above it.
            AppDestination.HOME -> Home(
                name = "Android",
                modifier = Modifier.padding(top = innerPadding.calculateTopPadding()),
                bottomPadding = innerPadding.calculateBottomPadding()
            )

            // Like Home, Profile scrolls behind the bar instead of being cut off above the Scan button's empty corners.
            // Background before padding so white also fills behind the status bar.
            AppDestination.PROFILE -> Profile(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest) // white in the light scheme
                    .padding(top = innerPadding.calculateTopPadding()),
                bottomPadding = innerPadding.calculateBottomPadding()
            )
        }
    }
}

@PreviewScreenSizes
@Composable
private fun CaloriesAppPreview() {
    CaloriesTheme(dynamicColor = false) {
        CaloriesApp()
    }
}
