package com.muhammadfadhil0.calories.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

/** Icon-circle color of a settings entry; mapped to theme colors so nothing is hardcoded. */
enum class SettingsTone { PRIMARY, SECONDARY, TERTIARY, NEUTRAL }

data class SettingsEntry(
    val iconRes: Int,
    val title: String,
    val subtitle: String,
    val tone: SettingsTone = SettingsTone.PRIMARY,
    val onClick: () -> Unit
)

private val OuterCorner = 28.dp
private val InnerCorner = 4.dp

/** Stack of entries like a Pixel Settings group: big outer corners, small corners between rows. */
@Composable
fun SettingsGroup(entries: List<SettingsEntry>, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        entries.forEachIndexed { index, entry ->
            val shape = RoundedCornerShape(
                topStart = if (index == 0) OuterCorner else InnerCorner,
                topEnd = if (index == 0) OuterCorner else InnerCorner,
                bottomStart = if (index == entries.lastIndex) OuterCorner else InnerCorner,
                bottomEnd = if (index == entries.lastIndex) OuterCorner else InnerCorner
            )
            SettingsItem(entry, shape)
        }
    }
}

@Composable
private fun SettingsItem(entry: SettingsEntry, shape: RoundedCornerShape) {
    val (container, content) = tonePair(entry.tone)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClick = entry.onClick)
            .heightIn(min = 88.dp)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Box(
            modifier = Modifier.size(48.dp).background(container, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(entry.iconRes),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(24.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = entry.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = entry.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun tonePair(tone: SettingsTone): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when (tone) {
        SettingsTone.PRIMARY -> primaryContainer to onPrimaryContainer
        SettingsTone.SECONDARY -> secondaryContainer to onSecondaryContainer
        SettingsTone.TERTIARY -> tertiaryContainer to onTertiaryContainer
        SettingsTone.NEUTRAL -> surfaceVariant to onSurfaceVariant
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsGroupPreview() {
    CaloriesTheme(dynamicColor = false) {
        Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp)) {
            SettingsGroup(
                listOf(
                    SettingsEntry(R.drawable.ic_person_filled, "Account", "Your name") {},
                    SettingsEntry(R.drawable.ic_schedule, "Body & goal", "170 cm · 68 kg", SettingsTone.SECONDARY) {},
                    SettingsEntry(R.drawable.ic_info, "About", "Version 1.0", SettingsTone.NEUTRAL) {}
                )
            )
        }
    }
}
