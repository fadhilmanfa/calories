package com.muhammadfadhil0.calories.ui.pages.tampilan

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tampilan.isIndonesian
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

// GitHub Pages, served from docs/privacy in this repo.
private const val PRIVACY_POLICY_URL = "https://fadhilmanfa.github.io/calories/privacy/"

/** The published privacy policy, shown inside the app instead of a browser. */
@SuppressLint("SetJavaScriptEnabled") // the page's language switch is a small script
@Composable
fun KebijakanPrivasi(onBack: () -> Unit, modifier: Modifier = Modifier, topPadding: Dp = 0.dp, bottomPadding: Dp = 0.dp) {
    val context = LocalContext.current
    val background = MaterialTheme.colorScheme.surfaceContainerLowest
    // The page picks its language and colours from the URL, so it matches the app, not the system.
    val url = remember(background) {
        val lang = if (isIndonesian(context)) "id" else "en"
        val theme = if (background.luminance() < 0.5f) "dark" else "light"
        "$PRIVACY_POLICY_URL?lang=$lang&theme=$theme"
    }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    SettingsSubPage(stringResource(R.string.about_privacy), onBack, modifier, topPadding, bottomPadding, scrollable = false) {
        Box(Modifier.fillMaxSize()) {
            if (!LocalInspectionMode.current) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(background.toArgb()) // no white flash before the page draws
                            settings.javaScriptEnabled = true
                            webViewClient = PolicyClient(
                                onStart = { loading = true; failed = false },
                                onFinish = { loading = false },
                                onError = { failed = true; loading = false }
                            )
                            loadUrl(url)
                            webView = this
                        }
                    },
                    onRelease = { it.destroy() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            if (failed) {
                LoadFailed(
                    onRetry = { webView?.loadUrl(url) },
                    // Covers the WebView's own error page.
                    modifier = Modifier.fillMaxSize().background(background).padding(24.dp)
                )
            }
        }
    }
}

/** Keeps the policy in the page; any other link (e.g. GitHub) opens outside the app. */
private class PolicyClient(
    private val onStart: () -> Unit,
    private val onFinish: () -> Unit,
    private val onError: () -> Unit
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val target = request.url
        if (target.toString().startsWith(PRIVACY_POLICY_URL)) return false
        runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, target)) }
        return true
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) = onStart()

    override fun onPageFinished(view: WebView, url: String?) = onFinish()

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) onError()
    }
}

@Composable
private fun LoadFailed(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.privacy_load_failed),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry, shape = CircleShape) { Text(stringResource(R.string.common_try_again)) }
    }
}

@Preview(showBackground = true)
@Composable
private fun LoadFailedPreview() {
    CaloriesTheme(dynamicColor = false) { LoadFailed(onRetry = {}, modifier = Modifier.padding(24.dp)) }
}
