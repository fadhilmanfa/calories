package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

enum class AppDestination(
    @get:StringRes val label: Int,
    @get:DrawableRes val icon: Int,
    @get:DrawableRes val selectedIcon: Int
) {
    HOME(R.string.nav_home, R.drawable.ic_home, R.drawable.ic_home_filled),
    PROFILE(R.string.nav_profile, R.drawable.ic_person_outline, R.drawable.ic_person_filled)
}

private val AddButtonSize = 72.dp

// FloatingActionButtonMenu keeps this much space under its button (material3 FabMenuButtonPaddingBottom).
private val FabMenuButtonPaddingBottom = 16.dp

/**
 * [addMenuExpanded] is owned by the caller so it can draw a scrim behind the menu and close it on Back.
 */
@Composable
fun CaloriesBottomBar(
    selectedDestination: AppDestination,
    onDestinationSelected: (AppDestination) -> Unit,
    addMenuExpanded: Boolean,
    onAddMenuExpandedChange: (Boolean) -> Unit,
    onScanClick: () -> Unit,
    onManualClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Tabs with something waiting for the user (e.g. a weigh-in); they get a red dot.
    badges: Set<AppDestination> = emptySet()
) {
    val protrusion = AddButtonSize / 2 // half the Add button sits above the bar
    val select: (AppDestination) -> Unit = { onAddMenuExpandedChange(false); onDestinationSelected(it) }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier.padding(top = protrusion).fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            shadowElevation = 8.dp
        ) {
            // No ripple anywhere on the bar (design decision); the M3 pill indicator still shows the selection.
            CompositionLocalProvider(LocalRippleConfiguration provides null) {
                // NavigationBar pads for the system navigation bar itself and gives each item an equal weight.
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp
                ) {
                    DestinationItem(AppDestination.HOME, selectedDestination, select, AppDestination.HOME in badges)

                    // Middle slot: empty icon space under the floating Add button, plus its label.
                    NavigationBarItem(
                        selected = false,
                        onClick = { onAddMenuExpandedChange(!addMenuExpanded) },
                        icon = { Spacer(Modifier.size(24.dp)) },
                        label = { Text(stringResource(R.string.nav_add), fontWeight = FontWeight.SemiBold) },
                        colors = NavigationBarItemDefaults.colors(unselectedTextColor = MaterialTheme.colorScheme.primary)
                    )

                    DestinationItem(AppDestination.PROFILE, selectedDestination, select, AppDestination.PROFILE in badges)
                }
            }
        }

        AddMenu(
            expanded = addMenuExpanded,
            onExpandedChange = onAddMenuExpandedChange,
            onScan = { onAddMenuExpandedChange(false); onScanClick() },
            onManual = { onAddMenuExpandedChange(false); onManualClick() },
            modifier = Modifier.align(Alignment.TopCenter).anchorButtonIn(AddButtonSize, FabMenuButtonPaddingBottom)
        )
    }
}

/**
 * Takes only the button's square in the bar, so the bar keeps its height; the menu's items are placed
 * above it, outside these bounds (they still draw and take touches there).
 */
private fun Modifier.anchorButtonIn(size: Dp, menuPaddingBottom: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
    val sizePx = size.roundToPx()
    layout(sizePx, sizePx) {
        // Bottom of the menu's button (above its bottom padding) lines up with the bottom of this square.
        placeable.place((sizePx - placeable.width) / 2, sizePx + menuPaddingBottom.roundToPx() - placeable.height)
    }
}

/** Material 3 FAB menu: the round Add button, and Scan / Enter manually stacked above it when open. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onScan: () -> Unit,
    onManual: () -> Unit,
    modifier: Modifier = Modifier
) {
    val addMeal = stringResource(R.string.nav_add_meal)
    val expandedText = stringResource(R.string.nav_expanded)
    val collapsedText = stringResource(R.string.nav_collapsed)
    val tour = LocalTour.current
    FloatingActionButtonMenu(
        expanded = expanded,
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = onExpandedChange,
                modifier = Modifier
                    .semantics {
                        contentDescription = addMeal
                        stateDescription = if (expanded) expandedText else collapsedText
                    }
                    .tourTarget(tour, TourStep.Add),
                containerColor = ToggleFloatingActionButtonDefaults.containerColor(
                    initialColor = MaterialTheme.colorScheme.primary,
                    finalColor = MaterialTheme.colorScheme.primary
                ),
                // Stays a 72dp circle when open (navbar design), instead of shrinking like the default.
                containerSize = { AddButtonSize },
                containerCornerRadius = { AddButtonSize / 2 }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier
                        .animateIcon(
                            checkedProgress = { checkedProgress },
                            color = ToggleFloatingActionButtonDefaults.iconColor(
                                initialColor = MaterialTheme.colorScheme.onPrimary,
                                finalColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            size = { 34.dp }
                        )
                        // The plus turns into a close mark as the menu opens; read in the layer so it doesn't recompose.
                        .graphicsLayer { rotationZ = 45f * checkedProgress }
                )
            }
        }
    ) {
        FloatingActionButtonMenuItem(
            onClick = onScan,
            modifier = Modifier.tourTarget(tour, TourStep.ScanItem),
            text = { Text(stringResource(R.string.nav_scan_meal)) },
            icon = { Icon(painterResource(R.drawable.ic_photo_camera), contentDescription = null) }
        )
        FloatingActionButtonMenuItem(
            onClick = onManual,
            text = { Text(stringResource(R.string.nav_enter_manually)) },
            icon = { Icon(painterResource(R.drawable.ic_edit), contentDescription = null) }
        )
    }
}

@Composable
private fun RowScope.DestinationItem(
    destination: AppDestination,
    selected: AppDestination,
    onSelect: (AppDestination) -> Unit,
    badge: Boolean = false
) {
    val isSelected = destination == selected
    val needsAttention = stringResource(R.string.nav_needs_attention)
    NavigationBarItem(
        selected = isSelected,
        onClick = { onSelect(destination) },
        icon = {
            // Small dot (no number): one thing needs attention, the page says what.
            BadgedBox(badge = { if (badge) Badge(Modifier.semantics { contentDescription = needsAttention }) }) {
                Icon(
                    painter = painterResource(if (isSelected) destination.selectedIcon else destination.icon),
                    contentDescription = null, // the label below already names it
                    // Fixed size: the drawables don't share one intrinsic size (outline home is larger).
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        label = { Text(stringResource(destination.label), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) }
    )
}

@Preview(showBackground = true)
@Composable
private fun CaloriesBottomBarPreview() {
    CaloriesTheme(dynamicColor = false) {
        CaloriesBottomBar(
            selectedDestination = AppDestination.HOME,
            onDestinationSelected = {},
            addMenuExpanded = false,
            onAddMenuExpandedChange = {},
            onScanClick = {},
            onManualClick = {},
            badges = setOf(AppDestination.HOME)
        )
    }
}

@Preview(showBackground = true, heightDp = 320)
@Composable
private fun CaloriesBottomBarExpandedPreview() {
    CaloriesTheme(dynamicColor = false) {
        Box(modifier = Modifier.size(width = 400.dp, height = 320.dp), contentAlignment = Alignment.BottomCenter) {
            CaloriesBottomBar(
                selectedDestination = AppDestination.HOME,
                onDestinationSelected = {},
                addMenuExpanded = true,
                onAddMenuExpandedChange = {},
                onScanClick = {},
                onManualClick = {}
            )
        }
    }
}
