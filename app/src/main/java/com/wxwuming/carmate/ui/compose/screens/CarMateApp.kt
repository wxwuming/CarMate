/** CarMate 主应用自适应导航壳：竖屏底部轻盈导航栏，横屏/宽屏左侧 NavigationRail。 */
package com.wxwuming.carmate.ui.compose.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Garage
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Garage
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wxwuming.carmate.R
import com.wxwuming.carmate.ui.compose.state.CarMateActions
import com.wxwuming.carmate.ui.compose.state.CarMateDestination
import com.wxwuming.carmate.ui.compose.state.CarMateUiState
import com.wxwuming.carmate.ui.compose.theme.CarMateColors

private data class NavEntry(
    val destination: CarMateDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val TopNavEntries =
    listOf(
        NavEntry(CarMateDestination.DRIVE, R.string.nav_drive, Icons.Rounded.DirectionsCar, Icons.Outlined.DirectionsCar),
        NavEntry(CarMateDestination.GARAGE, R.string.nav_garage, Icons.Rounded.Garage, Icons.Outlined.Garage),
        NavEntry(CarMateDestination.LAB, R.string.nav_lab, Icons.Rounded.MonitorHeart, Icons.Outlined.MonitorHeart),
        NavEntry(CarMateDestination.SETTINGS, R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune),
    )

@Composable
fun CarMateApp(
    state: CarMateUiState,
    actions: CarMateActions,
) {
    val palette = CarMateColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarSeq) {
        val message = state.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.bg),
    ) {
        val useRail = maxWidth >= 680.dp
        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    modifier =
                        Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                    containerColor = palette.card,
                    contentColor = palette.text,
                ) {
                    Spacer(Modifier.weight(0.25f))
                    TopNavEntries.forEach { entry ->
                        val selected = state.destination == entry.destination
                        NavigationRailItem(
                            selected = selected,
                            onClick = { actions.onSelectDestination(entry.destination) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) entry.selectedIcon else entry.unselectedIcon,
                                    contentDescription = stringResource(entry.labelRes),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(entry.labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors =
                                NavigationRailItemDefaults.colors(
                                    selectedIconColor = palette.accentText,
                                    selectedTextColor = palette.accentText,
                                    indicatorColor = palette.accentTint,
                                    unselectedIconColor = palette.textSecondary,
                                    unselectedTextColor = palette.textSecondary,
                                ),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
                VerticalDivider(thickness = 1.dp, color = palette.border)
                Scaffold(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    containerColor = palette.bg,
                    contentWindowInsets = WindowInsets.statusBars,
                    snackbarHost = { CarMateSnackbarHost(snackbarHostState) },
                ) { innerPadding ->
                    CarMateContentPane(
                        state = state,
                        actions = actions,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = palette.bg,
                contentWindowInsets = WindowInsets.statusBars,
                snackbarHost = { CarMateSnackbarHost(snackbarHostState) },
                bottomBar = {
                    Box(modifier = Modifier.background(palette.card)) {
                        HorizontalDivider(thickness = 1.dp, color = palette.border)
                        NavigationBar(
                            containerColor = palette.card,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            TopNavEntries.forEach { entry ->
                                val selected = state.destination == entry.destination
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { actions.onSelectDestination(entry.destination) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) entry.selectedIcon else entry.unselectedIcon,
                                            contentDescription = stringResource(entry.labelRes),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(entry.labelRes),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    },
                                    colors =
                                        NavigationBarItemDefaults.colors(
                                            selectedIconColor = palette.accentText,
                                            selectedTextColor = palette.accentText,
                                            indicatorColor = palette.accentTint,
                                            unselectedIconColor = palette.textSecondary,
                                            unselectedTextColor = palette.textSecondary,
                                        ),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                CarMateContentPane(
                    state = state,
                    actions = actions,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}

@Composable
private fun CarMateContentPane(
    state: CarMateUiState,
    actions: CarMateActions,
    modifier: Modifier = Modifier,
) {
    Crossfade(
        targetState = state.destination,
        animationSpec = tween(180),
        label = "destinationCrossfade",
        modifier = modifier.fillMaxSize(),
    ) { dest ->
        when (dest) {
            CarMateDestination.DRIVE -> DriveScreen(state = state, actions = actions)
            CarMateDestination.GARAGE -> GarageScreen(state = state, actions = actions)
            CarMateDestination.LAB -> LabScreen(state = state, actions = actions)
            CarMateDestination.SETTINGS -> SettingsScreen(state = state, actions = actions)
        }
    }
}

@Composable
private fun CarMateSnackbarHost(hostState: SnackbarHostState) {
    val palette = CarMateColors.current
    SnackbarHost(hostState = hostState) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(16.dp),
            containerColor = palette.text,
            contentColor = palette.card,
        )
    }
}
