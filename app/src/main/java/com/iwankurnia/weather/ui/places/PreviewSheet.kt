package com.iwankurnia.weather.ui.places

import androidx.compose.foundation.isSystemInDarkTheme
import com.iwankurnia.weather.ui.background.skyGradient
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.ui.background.WeatherBackground
import com.iwankurnia.weather.ui.background.cardColours
import com.iwankurnia.weather.ui.main.CookieLoader
import com.iwankurnia.weather.ui.main.DailyList
import com.iwankurnia.weather.ui.main.ForecastCard
import com.iwankurnia.weather.ui.main.Hero
import com.iwankurnia.weather.ui.main.MainUiState
import com.iwankurnia.weather.ui.main.OfflineBanner
import com.iwankurnia.weather.ui.main.PreviewUi
import com.iwankurnia.weather.ui.background.skyBarIcons
import com.iwankurnia.weather.ui.theme.WeatherText
import java.time.LocalDate

/**
 * A tall sheet showing a search result as its page would look, on its own weather background,
 * with Cancel and Add. Dismissing the sheet is the same as Cancel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreviewSheet(preview: PreviewUi, onCancel: () -> Unit, onAdd: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val snapshot = (preview.state as? MainUiState.Ready)?.snapshot
    val condition = snapshot?.now?.condition ?: Condition.PARTLY_CLOUDY
    val isDay = snapshot?.now?.isDay ?: true
    val colours = cardColours(condition, isDay)
    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        // The sky's bottom colour, so nothing of the Places screen shows below the sky box or
        // behind the navigation bar.
        containerColor = skyGradient(condition, isDay).bottom,
        // Its own window: status icons for the Places screen dimmed behind it (light or dark
        // with the system theme), navigation icons for the bottom of the previewed sky.
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = !isSystemInDarkTheme(),
            isAppearanceLightNavigationBars = skyBarIcons(condition, isDay).darkNavigationIcons,
        ),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
        ) {
            WeatherBackground(condition, isDay, Modifier.fillMaxSize())
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 18.dp),
            ) {
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .align(Alignment.CenterHorizontally)
                        .size(width = 32.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.55f)),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SheetButton("Cancel", background = Color.White.copy(alpha = 0.2f), ink = colours.onSky, onClick = onCancel)
                    Text(
                        text = preview.result.name,
                        color = colours.onSky,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    SheetButton("Add", background = Color.White, ink = Color(0xFF2F4A6D), onClick = onAdd, withIcon = true)
                }
                if (preview.result.region.isNotBlank()) {
                    Text(
                        text = preview.result.region,
                        color = colours.onSky.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                when (val state = preview.state) {
                    is MainUiState.Ready -> {
                        val shown = state.snapshot
                        if (state.staleSince != null) OfflineBanner(state.staleSince)
                        Hero(shown.now, shown.todayHighC, shown.todayLowC, colours)
                        ForecastCard(shown.summary, shown.now, shown.steps, colours)
                        Spacer(Modifier.height(8.dp))
                        DailyList(shown.days, LocalDate.now(shown.place.zone), colours)
                    }
                    is MainUiState.Error -> Text(
                        text = "Couldn’t get the weather for this place. You can still add it.",
                        style = WeatherText.stateBody,
                        color = colours.onSky,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 80.dp),
                    )
                    else -> Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 90.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CookieLoader(colour = Color.White, modifier = Modifier.size(64.dp))
                        Text(
                            text = "Getting the weather…",
                            style = WeatherText.stateBody,
                            color = colours.onSky,
                            modifier = Modifier.padding(top = 18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetButton(text: String, background: Color, ink: Color, onClick: () -> Unit, withIcon: Boolean = false) {
    Row(
        Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = if (withIcon) 12.dp else 14.dp, end = if (withIcon) 16.dp else 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (withIcon) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
