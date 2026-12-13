package com.muhammadfadhil0.calories.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

/** First sheet of the tour; only its two buttons close it (see [RequiredBottomSheet]). */
@Composable
fun TourIntroSheet(onStart: () -> Unit, onLater: () -> Unit) {
    RequiredBottomSheet { closeThen ->
        TourIntroContent(onStart = { closeThen(onStart) }, onLater = { closeThen(onLater) })
    }
}

@Composable
private fun TourIntroContent(onStart: () -> Unit, onLater: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.tour_intro_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.tour_intro_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Feature(R.drawable.ic_photo_camera, R.string.tour_feature_scan_title, R.string.tour_feature_scan_body)
        Feature(R.drawable.ic_edit, R.string.tour_feature_manual_title, R.string.tour_feature_manual_body)
        Feature(R.drawable.ic_restaurant, R.string.tour_feature_daily_title, R.string.tour_feature_daily_body)
        Feature(R.drawable.ic_bar_chart, R.string.tour_feature_progress_title, R.string.tour_feature_progress_body)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
            Text(stringResource(R.string.tour_show_me))
        }
        TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.tour_later))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Feature(@DrawableRes icon: Int, @StringRes title: Int, @StringRes body: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(10.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TourIntroContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        Surface { TourIntroContent(onStart = {}, onLater = {}) }
    }
}
