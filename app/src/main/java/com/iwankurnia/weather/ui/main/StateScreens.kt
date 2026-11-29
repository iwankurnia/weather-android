package com.iwankurnia.weather.ui.main

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LocationDisabled
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.iwankurnia.weather.R
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.ui.background.WeatherBackground
import com.iwankurnia.weather.ui.background.cardColours
import com.iwankurnia.weather.ui.theme.WeatherShapes
import com.iwankurnia.weather.ui.theme.WeatherText
import com.iwankurnia.weather.ui.theme.WeatherTheme
import java.time.Instant
import java.time.ZoneId

/** First launch: why the app needs location. "Continue" asks for the permission. */
@Composable
fun WelcomeScreen(onContinue: () -> Unit, modifier: Modifier = Modifier) {
    PlainScreen(
        modifier = modifier,
        badge = {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF5AA9E6), Color(0xFF2F6DB3)))),
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(R.drawable.wx_partly_day), contentDescription = null, Modifier.size(64.dp))
            }
        },
        title = "Weather where you are",
        text = "Weather needs your location to show the forecast for where you are. " +
            "It’s used only to get the weather, nothing else.",
    ) {
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth(), contentPadding = ButtonPadding) {
            Text("Continue", style = WeatherText.button)
        }
    }
}

/** Location permission was refused: offer the app's settings page or another try. */
@Composable
fun LocationDeniedScreen(onOpenSettings: () -> Unit, onTryAgain: () -> Unit, modifier: Modifier = Modifier) {
    PlainScreen(
        modifier = modifier,
        badge = { EmptyBadge(Icons.Rounded.LocationOff) },
        title = "Weather can’t see your location",
        text = "Location access isn’t allowed for Weather. Allow it in Settings to see the weather where you are.",
    ) {
        Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth(), contentPadding = ButtonPadding) {
            Text("Open settings", style = WeatherText.button)
        }
        FilledTonalButton(onClick = onTryAgain, modifier = Modifier.fillMaxWidth(), contentPadding = ButtonPadding) {
            Text("Try again", style = WeatherText.button)
        }
    }
}

/** Location is allowed but the phone can't give a fix, usually because location is turned off. */
@Composable
fun LocationUnavailableScreen(
    onOpenLocationSettings: () -> Unit,
    onTryAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlainScreen(
        modifier = modifier,
        badge = { EmptyBadge(Icons.Rounded.LocationDisabled) },
        title = "Can’t find your location",
        text = "Turn on location on your phone, then try again.",
    ) {
        Button(onClick = onOpenLocationSettings, modifier = Modifier.fillMaxWidth(), contentPadding = ButtonPadding) {
            Text("Turn on location", style = WeatherText.button)
        }
        FilledTonalButton(onClick = onTryAgain, modifier = Modifier.fillMaxWidth(), contentPadding = ButtonPadding) {
            Text("Try again", style = WeatherText.button)
        }
    }
}

/** The first fetch failed and nothing is saved yet. */
@Composable
fun ServiceErrorScreen(onTryAgain: () -> Unit, modifier: Modifier = Modifier) {
    PlainScreen(
        modifier = modifier,
        badge = { EmptyBadge(Icons.Rounded.SyncProblem) },
        title = "Couldn’t get the weather",
        text = "The weather service didn’t answer. This is usually brief.",
    ) {
        Button(onClick = onTryAgain, modifier = Modifier.fillMaxWidth(), contentPadding = ButtonPadding) {
            Text("Try again", style = WeatherText.button)
        }
    }
}

/**
 * First load: a still partly-cloudy sky, a spinning cookie and placeholder cards. [label] is
 * the top bar's chip; a saved place's page shows its name there.
 */
@Composable
fun LoadingScreen(
    modifier: Modifier = Modifier,
    isDay: Boolean = loadingIsDay(),
    label: String = "Finding you…",
    icon: ImageVector = Icons.Rounded.LocationSearching,
    onOpenPlaces: (() -> Unit)? = null,
) {
    val colours = cardColours(Condition.PARTLY_CLOUDY, isDay)
    // The placeholders breathe gently between two strengths of the real cards' colour.
    val animate = animationsEnabled()
    val shimmer = rememberInfiniteTransition(label = "skeleton")
    val skeletonAlpha = shimmer.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    Box(modifier.fillMaxSize()) {
        WeatherBackground(Condition.PARTLY_CLOUDY, isDay, Modifier.fillMaxSize())
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = MaxContentWidth + 24.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp),
        ) {
            TopBar(
                label = label,
                icon = icon,
                isDay = isDay,
                contentColour = colours.onSky,
                onRefresh = null,
                onOpenPlaces = onOpenPlaces,
            )
            Spacer(Modifier.height(110.dp))
            CookieLoader(
                colour = Color.White,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(72.dp),
            )
            Text(
                text = "Getting the weather…",
                style = WeatherText.stateBody,
                color = colours.onSky,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 18.dp),
            )
            Spacer(Modifier.height(70.dp))
            val alpha = { if (animate) skeletonAlpha.value else 0.55f }
            Skeleton(110, colours.surface, alpha)
            Skeleton(56, colours.surface, alpha)
            Skeleton(56, colours.surface, alpha)
        }
    }
}

/** A placeholder card in the real cards' [colour], at [alpha] (read only while drawing). */
@Composable
private fun Skeleton(heightDp: Int, colour: Color, alpha: () -> Float) {
    Box(
        Modifier
            .padding(bottom = 8.dp)
            .fillMaxWidth()
            .height(heightDp.dp)
            .graphicsLayer { this.alpha = alpha() }
            .clip(RoundedCornerShape(28.dp))
            .background(colour),
    )
}

/**
 * A spinning, gently breathing cookie: stands in for Material 3 `LoadingIndicator`, which the
 * resolved material3 (1.4.0) does not expose. Still when the system removes animations.
 */
@Composable
internal fun CookieLoader(colour: Color, modifier: Modifier = Modifier) {
    val animate = animationsEnabled()
    val transition = rememberInfiniteTransition(label = "loader")
    val turn = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "turn",
    )
    val breath = transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "breath",
    )
    Box(
        modifier
            .semantics { contentDescription = "Loading" }
            .graphicsLayer {
                if (animate) {
                    rotationZ = turn.value
                    scaleX = breath.value
                    scaleY = breath.value
                }
            }
            .background(colour, WeatherShapes.Cookie9Sided),
    )
}

/** False when "Remove animations" is on (animator duration scale 0). */
@Composable
private fun animationsEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}

/** "No connection. Showing weather from 10:12." above the hero when the weather is old. */
@Composable
internal fun OfflineBanner(since: Instant, modifier: Modifier = Modifier, zone: ZoneId = ZoneId.systemDefault()) {
    val ink = Color(0xFF3B2F00)
    Row(
        modifier = modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFFFFF4D6))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("No connection") }
                append("\nShowing weather from ${formatClock(since, zone)}.")
            },
            style = WeatherText.banner,
            color = ink,
        )
    }
}

/**
 * "Location access is off. Showing your last known location." above the hero of the
 * current-location page when it shows weather without location access. "Allow" asks again (or
 * opens the app's settings when the permission was refused for good).
 */
@Composable
internal fun LocationOffBanner(onAllow: () -> Unit, modifier: Modifier = Modifier) {
    val ink = Color(0xFF3B2F00)
    Row(
        modifier = modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFFFFF4D6))
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.LocationOff, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Location access is off") }
                append("\nShowing your last known location.")
            },
            style = WeatherText.banner,
            color = ink,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
        )
        TextButton(onClick = onAllow, colors = ButtonDefaults.textButtonColors(contentColor = ink)) {
            Text("Allow", style = WeatherText.button)
        }
    }
}

private val ButtonPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp)

/**
 * Shared layout of the plain screens: badge, title and text centred in the space above the
 * buttons, which sit at the bottom. Title and text break into balanced lines, so no word is
 * left alone on the last line. Narrow on wide screens; scrolls when it doesn't fit (landscape).
 */
@Composable
private fun PlainScreen(
    badge: @Composable () -> Unit,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(scheme.surface)
            .systemBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            // Equal gaps above and below the text block: centred between the top and the buttons.
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.height(0.dp))
            Column(
                modifier = Modifier
                    .widthIn(max = PlainContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                badge()
                Text(
                    text = title,
                    style = WeatherText.stateTitle.copy(lineBreak = LineBreak.Heading),
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
                )
                Text(
                    text = text,
                    style = WeatherText.stateBody.copy(lineBreak = LineBreak.Heading),
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Column(
                modifier = Modifier
                    .widthIn(max = PlainContentWidth)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = buttons,
            )
        }
    }
}

/** Widest the plain screens' text and buttons grow. */
private val PlainContentWidth = 480.dp

/** An icon in a primary-container cookie, for the empty states. */
@Composable
private fun EmptyBadge(icon: ImageVector) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(96.dp)
            .background(scheme.primaryContainer, WeatherShapes.Cookie9Sided),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(44.dp))
    }
}

@Preview(widthDp = 380, heightDp = 780)
@Composable
private fun WelcomePreview() = WeatherTheme(darkTheme = false) { WelcomeScreen(onContinue = {}) }

@Preview(widthDp = 380, heightDp = 780)
@Composable
private fun LocationDeniedPreview() = WeatherTheme(darkTheme = false) {
    LocationDeniedScreen(onOpenSettings = {}, onTryAgain = {})
}

@Preview(widthDp = 380, heightDp = 780)
@Composable
private fun LocationUnavailablePreview() = WeatherTheme(darkTheme = false) {
    LocationUnavailableScreen(onOpenLocationSettings = {}, onTryAgain = {})
}

@Preview(widthDp = 380, heightDp = 780)
@Composable
private fun ServiceErrorPreview() = WeatherTheme(darkTheme = false) { ServiceErrorScreen(onTryAgain = {}) }

@Preview(widthDp = 380, heightDp = 780)
@Composable
private fun LoadingPreview() = WeatherTheme { LoadingScreen(isDay = true) }

@Preview(widthDp = 380)
@Composable
private fun OfflineBannerPreview() = WeatherTheme {
    OfflineBanner(Instant.parse("2026-11-01T03:12:00Z"), zone = ZoneId.of("Asia/Jakarta"))
}
