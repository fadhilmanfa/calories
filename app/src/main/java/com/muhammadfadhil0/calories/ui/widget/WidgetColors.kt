package com.muhammadfadhil0.calories.ui.widget

import androidx.glance.color.ColorProvider
import com.muhammadfadhil0.calories.ui.theme.DarkColorScheme
import com.muhammadfadhil0.calories.ui.theme.LightColorScheme

// Fixed pairs instead of GlanceTheme, so the poster look stays the same in every launcher:
// a dark card in dark mode, a light purple card in light mode.
internal val CardColor = ColorProvider(day = DarkColorScheme.primary, night = LightColorScheme.onSurface)
internal val NumberColor = ColorProvider(day = DarkColorScheme.onPrimary, night = LightColorScheme.primaryContainer)
internal val LabelColor = ColorProvider(day = DarkColorScheme.primaryContainer, night = DarkColorScheme.onSurfaceVariant)
internal val OverColor = ColorProvider(day = LightColorScheme.error, night = DarkColorScheme.error)

// Filled button on the card, and what sits on it.
internal val FilledColor = NumberColor
internal val OnFilledColor = ColorProvider(day = DarkColorScheme.primary, night = LightColorScheme.onPrimaryContainer)
// Quiet button: a faint wash of the number color over the card.
internal val TonalColor = ColorProvider(
    day = DarkColorScheme.onPrimary.copy(alpha = 0.12f),
    night = LightColorScheme.primaryContainer.copy(alpha = 0.12f)
)
