package com.iwankurnia.weather.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.os.BundleCompat
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.GlanceRemoteViews
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * What the four widget receivers share: the background refresh, tidying removed widgets, and
 * drawing straight from the cache whenever Android asks for an update.
 *
 * Android sends that update after the app is updated and after the phone starts, having
 * dropped the widget's last picture, so the home screen shows the initial layout until the app
 * answers. Glance answers through a WorkManager job, which can wait until the app is next
 * opened; [drawFromCache] puts the cached weather up at once, without the job, and Glance's own
 * session takes over when it runs.
 */
abstract class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {

    /** The widget's content for [state] at [opacityPct], as its Glance session draws it. */
    @Composable
    internal abstract fun Content(state: WidgetState, opacityPct: Int)

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.schedule(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // An app update or a restart drops the periodic job along with the picture.
        WidgetUpdater.schedule(context)
        drawFromCache(context.applicationContext, appWidgetManager, appWidgetIds)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        forgetWidgets(context, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetUpdater.cancelIfUnused(context)
    }

    /**
     * Composes each widget once from the cache and hands it to Android. Glance already holds the
     * receiver's `goAsync`, so this runs fire-and-forget, like [forgetWidgets]; it takes a moment,
     * and a failure only leaves the widget for Glance's session to draw.
     */
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun drawFromCache(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        receiverScope.launch {
            val state = try {
                loadWidgetState(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch
            }
            // Nothing cached yet (first install, or a cache from an older version): the widget
            // says "Updating…", so start that update now rather than at the next periodic run.
            if (state.snapshot == null && state.canLocate) WidgetUpdater.refreshNow(context)
            for (id in appWidgetIds) {
                try {
                    val options = manager.getAppWidgetOptions(id)
                    val sizes = widgetSizes(options)
                    if (sizes.isEmpty()) continue
                    val opacity = WidgetPrefs.opacity(context, id)
                    val views = sizes.associate { size ->
                        val result = GlanceRemoteViews().compose(context, size, appWidgetOptions = options) {
                            GlanceTheme { Content(state, opacity) }
                        }
                        SizeF(size.width.value, size.height.value) to result.remoteViews
                    }
                    manager.updateAppWidget(id, views.values.singleOrNull() ?: RemoteViews(views))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Glance's session draws it instead.
                }
            }
        }
    }
}

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/**
 * The sizes the launcher shows the widget at: the exact list on Android 12+, otherwise the
 * portrait (narrowest, tallest) and landscape (widest, shortest) sizes. Empty when unknown.
 */
private fun widgetSizes(options: Bundle): List<DpSize> {
    val exact = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
    if (!exact.isNullOrEmpty()) return exact.map { DpSize(it.width.dp, it.height.dp) }.distinct().take(MAX_SIZES)
    val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
    val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    if (minWidth <= 0 || minHeight <= 0) return emptyList()
    return listOf(DpSize(minWidth.dp, maxHeight.dp), DpSize(maxWidth.dp, minHeight.dp)).distinct()
}

/** RemoteViews takes at most 16 sizes. */
private const val MAX_SIZES = 16

/**
 * Drops the settings of removed widgets. Glance already holds the receiver's `goAsync`, so this
 * runs fire-and-forget; a leftover key is harmless because widget ids are never reused.
 */
internal fun forgetWidgets(context: Context, appWidgetIds: IntArray) {
    val app = context.applicationContext
    receiverScope.launch { runCatching { WidgetPrefs.clear(app, appWidgetIds) } }
}
