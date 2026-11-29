package com.iwankurnia.weather.widget

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.iwankurnia.weather.model.SampleData
import com.iwankurnia.weather.model.WeatherSnapshot
import com.iwankurnia.weather.ui.icons.conditionLabel
import com.iwankurnia.weather.ui.icons.weatherIconRes
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Opens when a widget is added or reconfigured (long-press, then the pencil).
 *
 * Without "Allow all the time" location it first explains why it is needed; "Continue" asks for
 * it (Android 11+ opens the settings page), "Not now" skips. Then the opacity settings with a
 * live preview; "Done" saves, redraws the widget, starts a refresh right away and confirms the
 * configuration.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Backing out of a first configuration cancels adding the widget.
        setResult(RESULT_CANCELED, resultIntent())
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val kind = widgetKindOf(AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider?.className)

        enableEdgeToEdge()
        setContent {
            ConfigTheme {
                WidgetConfigScreen(
                    appWidgetId = appWidgetId,
                    kind = kind,
                    needsBackgroundLocation = !hasPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                    hasForegroundLocation = { hasForegroundLocation() },
                    onDone = ::finishWithOpacity,
                )
            }
        }
    }

    private fun finishWithOpacity(opacityPct: Int) {
        lifecycleScope.launch {
            val context = applicationContext
            WidgetPrefs.setOpacity(context, appWidgetId, opacityPct)
            // updateAll, not update: it also makes running widget sessions re-read the permissions
            // just granted on the previous screen.
            runCatching { WidgetUpdater.updateAll(context) }
            WidgetUpdater.schedule(context)
            WidgetUpdater.refreshNow(context)
            setResult(RESULT_OK, resultIntent())
            finish()
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)

    private fun hasPermission(permission: String) =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun hasForegroundLocation() =
        hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION) || hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
}

private enum class ConfigStep { EXPLAIN, SETTINGS }

/** Which widget is being set up, so the preview shows the right one. */
internal enum class WidgetKind { LARGE, SMALL, STRIP, SCENE }

internal fun widgetKindOf(receiverClassName: String?): WidgetKind = when (receiverClassName) {
    SmallWidgetReceiver::class.java.name -> WidgetKind.SMALL
    StripWidgetReceiver::class.java.name -> WidgetKind.STRIP
    SceneWidgetReceiver::class.java.name -> WidgetKind.SCENE
    else -> WidgetKind.LARGE
}

private val PRESETS = listOf(0, 30, 60, 100)

@Composable
private fun WidgetConfigScreen(
    appWidgetId: Int,
    kind: WidgetKind,
    needsBackgroundLocation: Boolean,
    hasForegroundLocation: () -> Boolean,
    onDone: (Int) -> Unit,
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf(if (needsBackgroundLocation) ConfigStep.EXPLAIN else ConfigStep.SETTINGS) }
    var opacity by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(appWidgetId) {
        if (opacity == null) opacity = WidgetPrefs.opacity(context, appWidgetId)
    }
    // The place the widgets follow (the one last shown in the app), not always the current location.
    val state by produceState<WidgetState?>(null) {
        value = runCatching { loadWidgetState(context) }.getOrNull()
    }

    // Whatever the answer, refresh with the access there now is and carry on to the opacity settings.
    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        WidgetUpdater.refreshNow(context)
        step = ConfigStep.SETTINGS
    }
    // Android only offers "all the time" once normal location access is granted.
    val foregroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        if (results.values.any { it }) {
            backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            step = ConfigStep.SETTINGS
        }
    }

    when (step) {
        ConfigStep.EXPLAIN -> ExplainSheet(
            onContinue = {
                if (hasForegroundLocation()) {
                    backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                } else {
                    foregroundLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION),
                    )
                }
            },
            onNotNow = { step = ConfigStep.SETTINGS },
        )
        ConfigStep.SETTINGS -> opacity?.let { current ->
            SettingsSheet(
                opacity = current,
                onOpacityChange = { opacity = it },
                preview = {
                    val widgetState = state ?: WidgetState(snapshot = null, locationMayBeStale = false)
                    WidgetPreview(widgetState, widgetState.snapshot ?: SampleData.dayPartlyCloudy, kind, current)
                },
                onDone = { onDone(current) },
            )
        }
    }
}

@Composable
private fun ExplainSheet(onContinue: () -> Unit, onNotNow: () -> Unit) {
    BottomSheet {
        Icon(
            Icons.Rounded.ShareLocation,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp).align(Alignment.CenterHorizontally),
        )
        Text(
            "Keep the widget up to date",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 18.dp, bottom = 8.dp).align(Alignment.CenterHorizontally),
        )
        Text(
            buildAnnotatedString {
                append("So the widget shows your current area even when Weather is closed, choose ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Allow all the time") }
                append(" on the next screen.")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Continue") }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onNotNow, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Not now") }
    }
}

@Composable
private fun SettingsSheet(
    opacity: Int,
    onOpacityChange: (Int) -> Unit,
    preview: @Composable () -> Unit,
    onDone: () -> Unit,
) {
    // A scrim over the home screen, as on the first screen: the preview sits on its own panel
    // in the sheet, never over the widget being set up or its neighbours.
    BottomSheet {
        Text("Widget settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        // Plain text: an inline icon after a wrapping Text in a Row gets pushed off the edge.
        Text(
            "You can change this later: long-press the widget, then tap the pencil.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
        PreviewPanel(preview)
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Opacity, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("Background opacity", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("$opacity%", style = MaterialTheme.typography.titleSmall)
        }
        Slider(
            value = opacity.toFloat(),
            onValueChange = { onOpacityChange(it.roundToInt().coerceIn(0, 100)) },
            valueRange = 0f..100f,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
            PRESETS.forEach { preset ->
                PresetPill(preset, selected = preset == opacity, onClick = { onOpacityChange(preset) })
            }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Done") }
    }
}

/**
 * The setup screens' shared frame: a scrim over the home screen and a sheet along the bottom,
 * with a handle. Scrolls when the screen is short (landscape, large text).
 */
@Composable
private fun BottomSheet(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = SCRIM_ALPHA)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().statusBarsPadding(),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 22.dp),
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).size(width = 32.dp, height = 4.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                Spacer(Modifier.height(16.dp))
                content()
            }
        }
    }
}

private const val SCRIM_ALPHA = 0.4f

/**
 * A stand-in for the home screen behind the preview, so 0% and 30% are judged against a
 * background: a mid-tone gradient in the wallpaper's own colours (Android derives the system
 * colours from it), with a lighter patch where white text has to hold up.
 */
@Composable
private fun PreviewPanel(preview: @Composable () -> Unit) {
    val context = LocalContext.current
    val tones = remember(context) { dynamicLightColorScheme(context) }
    val base = Brush.linearGradient(listOf(tones.tertiary, lerp(tones.primary, Color.Black, 0.35f)))
    val patch = tones.tertiaryContainer.copy(alpha = 0.55f)
    Box(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .drawBehind {
                drawRect(base)
                drawCircle(
                    Brush.radialGradient(listOf(patch, Color.Transparent), center = Offset(size.width * 0.15f, size.height * 0.2f), radius = size.width * 0.5f),
                    radius = size.width * 0.5f,
                    center = Offset(size.width * 0.15f, size.height * 0.2f),
                )
            }
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        preview()
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.PresetPill(value: Int, selected: Boolean, onClick: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.weight(1f).clip(CircleShape)
            .background(if (selected) colours.primary else colours.primaryContainer)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$value%",
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colours.onPrimary else colours.onPrimaryContainer,
        )
    }
}

/**
 * A Compose copy of the widget, kept in step with the Glance one: the same colours, icon
 * backdrop ([iconBackdropFor]), type weights and, for the scene, the same sky art with the moon
 * and stars kept clear of the text, and no condition icon. As in the widget, only the clock has
 * a real text shadow.
 */
@Composable
private fun WidgetPreview(state: WidgetState, snapshot: WeatherSnapshot, kind: WidgetKind, opacityPct: Int) {
    val scene = kind == WidgetKind.SCENE
    // The scene widget keeps white text on its own background whatever the opacity.
    val look = if (scene) widgetTextStyle(0) else widgetTextStyle(opacityPct)
    val scheme = MaterialTheme.colorScheme
    val white = look.whiteWithShadow
    val text = if (white) Color.White else scheme.onSurface
    val subtle = when {
        scene -> Color.White.copy(alpha = 0.9f)
        white -> Color.White
        else -> scheme.onSurfaceVariant
    }
    // The widget clock's shadow (widget_clock.xml), whose offset and radius are in pixels.
    val clockShadow = if (white) Shadow(Color(0x73000000), offset = Offset(0f, 1f), blurRadius = 4f) else null
    val pillBg = when {
        scene -> Color(0x38FFFFFF)
        white -> Color.Black.copy(alpha = SHADOW_ALPHA)
        else -> scheme.primaryContainer
    }
    val pillFg = if (white) Color.White else scheme.onPrimaryContainer
    val divider = if (white) Color.White.copy(alpha = DIVIDER_ALPHA_ON_WALLPAPER) else scheme.onSurfaceVariant.copy(alpha = DIVIDER_ALPHA)
    val iconDisc = when (iconBackdropFor(look, isSystemInDarkTheme())) {
        IconBackdrop.SHADOW -> Color.Black.copy(alpha = SHADOW_ALPHA)
        IconBackdrop.TINT -> scheme.primary.copy(alpha = ICON_TINT_ALPHA)
        IconBackdrop.NONE -> Color.Transparent
    }
    val now = snapshot.now
    val icon = weatherIconRes(now.condition, now.isDay)
    val label = conditionLabel(now.condition, now.isDay)
    fun style(size: Int, weight: FontWeight = FontWeight.Normal, colour: Color = text) =
        TextStyle(color = colour, fontSize = size.sp, fontWeight = weight)

    val pill = @Composable {
        Text(
            "Feels ${formatDegrees(now.feelsLikeC)}",
            style = style(11, FontWeight.Medium, pillFg),
            maxLines = 1,
            modifier = Modifier.clip(CircleShape).background(pillBg).padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
    val weatherIcon = @Composable { size: androidx.compose.ui.unit.Dp ->
        Box(Modifier.clip(CircleShape).background(iconDisc).padding(iconBackdropPadding(size))) {
            androidx.compose.foundation.Image(painterResource(icon), label, Modifier.size(size))
        }
    }
    // Android's own widget corner radius, as the real widgets use.
    val corners = RoundedCornerShape(dimensionResource(android.R.dimen.system_app_widget_background_radius))
    val card = if (scene) {
        val fontScale = LocalDensity.current.fontScale
        val sceneText = sceneTextOf(state.copy(snapshot = snapshot), snapshot)
        Modifier.clip(corners).drawWithCache {
            val bitmap = sceneBitmap(snapshot, opacityPct, sceneText, size.width.toInt(), size.height.toInt(), density, fontScale)
            onDrawBehind { bitmap?.let { drawImage(it) } }
        }
    } else {
        Modifier.clip(corners).background(scheme.surface.copy(alpha = look.backgroundAlpha))
    }

    if (kind == WidgetKind.STRIP) {
        val (headline, detail) = stripLines(snapshot.summary)
        Row(
            card.fillMaxWidth().height(64.dp).padding(start = 14.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            weatherIcon(28.dp)
            Spacer(Modifier.width(6.dp))
            Text(formatDegrees(now.temperatureC), style = style(24), maxLines = 1)
            Spacer(Modifier.width(8.dp))
            pill()
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(1.dp).height(26.dp).background(divider))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(headline, style = style(12, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) Text(detail, style = style(11, colour = subtle), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        return
    }

    if (kind == WidgetKind.SMALL) {
        Column(card.size(140.dp).padding(14.dp)) {
            Text(state.areaLine().ifEmpty { snapshot.place.areaName }, style = style(11, FontWeight.Medium, subtle), maxLines = 2)
            Spacer(Modifier.weight(1f))
            Text(formatDegrees(now.temperatureC), style = style(40), maxLines = 1)
            Spacer(Modifier.height(4.dp))
            pill()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                weatherIcon(15.dp)
                Spacer(Modifier.width(4.dp))
                Text(label, style = style(11), maxLines = 1)
            }
        }
    } else {
        val time = LocalDateTime.now()
        Column(card.fillMaxWidth().height(150.dp).padding(16.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    state.areaLine().ifEmpty { snapshot.place.areaName },
                    style = style(11, FontWeight.Medium, if (scene) text else subtle),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "$label · H${formatDegrees(snapshot.todayHighC)} L${formatDegrees(snapshot.todayLowC)}",
                    style = style(11, FontWeight.Medium),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        time.format(DateTimeFormatter.ofPattern("HH:mm")),
                        style = style(38, FontWeight.Medium).copy(shadow = clockShadow, lineHeight = 38.sp),
                        maxLines = 1,
                    )
                    Text(
                        time.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.UK)),
                        style = style(12, FontWeight.Medium).copy(shadow = clockShadow),
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // As in the widget, the scene shows the weather in its sky, not an icon.
                        if (!scene) {
                            weatherIcon(28.dp)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(formatDegrees(now.temperatureC), style = style(34), maxLines = 1)
                    }
                    Spacer(Modifier.height(4.dp))
                    pill()
                }
            }
        }
    }
}

/** Material 3 with the wallpaper colours, light or dark like the system. */
@Composable
private fun ConfigTheme(content: @Composable () -> Unit) {
    val context: Context = LocalContext.current
    val scheme: ColorScheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colorScheme = scheme, content = content)
}

/** The scene widget's background, drawn by the same renderer and with the same text zones as the widget. */
private fun sceneBitmap(
    snapshot: WeatherSnapshot,
    opacityPct: Int,
    text: SceneText,
    w: Int,
    h: Int,
    density: Float,
    fontScale: Float,
): androidx.compose.ui.graphics.ImageBitmap? {
    if (w <= 0 || h <= 0) return null
    val zones = sceneTextZones(w / density, h / density, fontScale, text)
    val now = snapshot.now
    return renderScene(
        now.condition,
        now.isDay,
        w,
        h,
        seed = snapshot.fetchedAt.epochSecond.toInt(),
        alpha = opacityPct / 100f,
        textZones = zones,
    ).asImageBitmap()
}
