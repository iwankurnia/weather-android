package com.iwankurnia.weather.ui.main

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.ui.background.BarIcons
import com.iwankurnia.weather.ui.background.prefersDarkIcons
import com.iwankurnia.weather.ui.background.skyBarIcons
import java.time.LocalTime

/**
 * The system-bar icons for a page in [state]: weather follows its sky, the loading screen its
 * still partly-cloudy sky ([loadingIsDay]), and the plain state screens their Material surface
 * ([plainDarkIcons]), whatever the system theme.
 */
internal fun barIconsFor(state: MainUiState, plainDarkIcons: Boolean, loadingIsDay: Boolean): BarIcons = when (state) {
    is MainUiState.Ready -> skyBarIcons(state.snapshot.now.condition, state.snapshot.now.isDay)
    MainUiState.Loading -> skyBarIcons(Condition.PARTLY_CLOUDY, loadingIsDay)
    MainUiState.Welcome, MainUiState.LocationDenied, MainUiState.LocationUnavailable, is MainUiState.Error ->
        BarIcons(plainDarkIcons, plainDarkIcons)
}

/** Whether the loading screen draws its day or its night sky: by the phone's own clock. */
internal fun loadingIsDay(now: LocalTime = LocalTime.now()): Boolean = now.hour in 6..17

/** Dark icons when the Material surface (plain screens, Places) is light. */
@Composable
internal fun surfaceWantsDarkIcons(): Boolean = prefersDarkIcons(MaterialTheme.colorScheme.surface)

/**
 * Sets the status and navigation bar icons to [icons], keeping the bars transparent (edge to
 * edge). Compose only one of these at a time: the screen on show.
 */
@Composable
internal fun SystemBarIcons(icons: BarIcons) {
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, icons) {
        activity?.enableEdgeToEdge(
            statusBarStyle = barStyle(icons.darkStatusIcons),
            navigationBarStyle = barStyle(icons.darkNavigationIcons),
        )
    }
}

private fun barStyle(darkIcons: Boolean): SystemBarStyle = if (darkIcons) {
    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
} else {
    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
}
