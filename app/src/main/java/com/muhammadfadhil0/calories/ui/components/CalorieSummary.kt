package com.muhammadfadhil0.calories.ui.components

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import com.muhammadfadhil0.calories.ui.theme.LeagueGothic

// Size of the big number while it fits; longer numbers shrink to the row's width instead of wrapping.
private val NUMBER_SIZE = 120.sp

@Composable
fun CalorieSummary(
    consumed: Int,
    goal: Int,
    modifier: Modifier = Modifier,
    unit: String = "kcal",
    // Replaces "x remaining", e.g. for a week's daily average.
    caption: String? = null,
    // Rolls the number up from 0 once the surrounding LoadingFade has finished fading in.
    countUp: Boolean = false,
    // Arrows beside the number to step one day back or ahead; null hides that arrow, false greys it out.
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    previousEnabled: Boolean = true,
    nextEnabled: Boolean = true
) {
    val remaining = (goal - consumed).coerceAtLeast(0)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (onPrevious != null) DayArrow(R.drawable.ic_chevron_left, R.string.summary_previous_day, previousEnabled, onPrevious)
            BoxWithConstraints(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val numberStyle = fittedNumberStyle(consumed, unit, maxWidth)
                Row(horizontalArrangement = Arrangement.spacedBy(UNIT_GAP)) {
                    if (countUp) {
                        RollingNumber(
                            value = consumed,
                            start = LocalContentRevealed.current,
                            modifier = Modifier.alignByBaseline(),
                            style = numberStyle,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    } else {
                        Text(
                            text = "$consumed",
                            modifier = Modifier.alignByBaseline(),
                            style = numberStyle,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = unit,
                        modifier = Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            if (onNext != null) DayArrow(R.drawable.ic_chevron_right, R.string.summary_next_day, nextEnabled, onNext)
        }
        Text(
            text = caption ?: stringResource(R.string.summary_remaining, remaining),
            modifier = Modifier.offset(y = (-12).dp), // narrows the gap left by the big number's line height
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private val UNIT_GAP = 8.dp

/**
 * The big number's style, shrunk just enough that [consumed] and [unit] fit in [maxWidth]. Measured
 * with tabular digits of the final value, like [RollingNumber], so the size holds while it rolls.
 */
@Composable
private fun fittedNumberStyle(consumed: Int, unit: String, maxWidth: Dp): TextStyle {
    val base = MaterialTheme.typography.displayLarge.copy(
        fontFamily = LeagueGothic,
        fontSize = NUMBER_SIZE,
        lineHeight = NUMBER_SIZE,
        fontFeatureSettings = "tnum"
    )
    val unitStyle = MaterialTheme.typography.titleLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val digits = consumed.coerceAtLeast(0).toString().length
    val scale = remember(digits, unit, maxWidth, base, unitStyle, density) {
        with(density) {
            val numberWidth = measurer.measure("0".repeat(digits), base).size.width
            val unitWidth = measurer.measure(unit, unitStyle).size.width + UNIT_GAP.toPx()
            ((maxWidth.toPx() - unitWidth) / numberWidth).coerceIn(0.1f, 1f)
        }
    }
    return base.copy(fontSize = NUMBER_SIZE * scale, lineHeight = NUMBER_SIZE * scale)
}

@Composable
private fun DayArrow(@DrawableRes icon: Int, @StringRes label: Int, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(painter = painterResource(icon), contentDescription = stringResource(label))
    }
}

@Preview(showBackground = true)
@Composable
private fun CalorieSummaryPreview() {
    CaloriesTheme(dynamicColor = false) {
        CalorieSummary(consumed = 1250, goal = 2000, modifier = Modifier.padding(24.dp))
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun CalorieSummaryLongPreview() {
    CaloriesTheme(dynamicColor = false) {
        CalorieSummary(consumed = 1234567, goal = 2000, modifier = Modifier.padding(24.dp), onPrevious = {}, onNext = {}, nextEnabled = false)
    }
}
