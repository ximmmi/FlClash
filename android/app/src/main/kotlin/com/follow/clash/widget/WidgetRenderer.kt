package com.follow.clash.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.follow.clash.R
import com.follow.clash.RunState
import com.follow.clash.common.Components
import com.follow.clash.common.QuickAction
import com.follow.clash.common.intent
import com.follow.clash.common.quickIntent
import com.follow.clash.models.WidgetPendingAction
import com.follow.clash.models.WidgetSnapshot
import com.follow.clash.service.models.Traffic
import kotlin.math.roundToInt

private data class ChartCacheKey(
    val widthPx: Int,
    val heightPx: Int,
    val topPaddingPx: Int,
    val downStrokeTenths: Int,
)

internal object WidgetRenderer {
    private const val REQUEST_OPEN_APP = 100
    private const val REQUEST_TOGGLE = 101
    private const val REQUEST_CYCLE_MODE = 102
    private const val REQUEST_SELECT_PROXY = 103

    fun extractOptionsSnapshot(options: Bundle?): WidgetOptionsSnapshot {
        if (options == null) return WidgetOptionsSnapshot()
        val explicitSizes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            extractExplicitSizes(options)
        } else {
            emptyList()
        }
        return WidgetOptionsSnapshot(
            explicitSizes = explicitSizes,
            minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
            maxWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0),
            minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0),
            maxHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0),
        )
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun extractExplicitSizes(options: Bundle): List<WidgetSizeDp> {
        val rawSizes: List<SizeF?>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            options.getParcelableArrayList(
                AppWidgetManager.OPTION_APPWIDGET_SIZES,
                SizeF::class.java,
            )
        } else {
            @Suppress("DEPRECATION")
            options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        }
        return rawSizes?.mapNotNull { size ->
            if (size != null && size.width > 0f && size.height > 0f) {
                WidgetSizeDp(widthDp = size.width, heightDp = size.height)
            } else {
                null
            }
        } ?: emptyList()
    }

    fun bind(
        context: Context,
        manager: AppWidgetManager,
        widgetIds: IntArray,
        kind: WidgetKind,
        runState: RunState,
        snapshot: WidgetSnapshot,
        traffic: Traffic,
        history: List<Traffic>,
        startedAtMillis: Long = 0L,
        optionsProvider: (Int) -> WidgetOptionsSnapshot = { id ->
            extractOptionsSnapshot(manager.getAppWidgetOptions(id))
        },
    ) {
        if (widgetIds.isEmpty()) return
        val isDark = isDarkMode(context)
        val density = context.resources.displayMetrics.density.takeIf { it.isFinite() && it > 0f } ?: 1f
        val fontScale = context.resources.configuration.fontScale.takeIf { it.isFinite() && it > 0f } ?: 1f
        val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val isRtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val supportsMultiSize = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val systemOuterRadiusDp = resolveSystemOuterRadiusDp(context, density)

        val model = WidgetDisplayReducer.reduce(
            kind = kind,
            runState = runState,
            snapshot = snapshot,
            traffic = traffic,
        ) { key -> fallbackString(context, key) }

        val customPrimary = if (isDark) snapshot.primaryColorDark else snapshot.primaryColorLight
        val downColor = if (customPrimary != 0) {
            customPrimary
        } else {
            ContextCompat.getColor(context, R.color.widget_chart_down)
        }
        val upColor = ContextCompat.getColor(context, R.color.widget_chart_up)

        val sparkBarsBitmap = if (kind == WidgetKind.BAR_4X1 && model.status == WidgetVisualStatus.STARTED) {
            val (sparkW, sparkH) = WidgetChartRenderer.resolveSparkBarsSize(density)
            WidgetChartRenderer.renderSparkBars(
                samples = history,
                downColor = downColor,
                upColor = upColor,
                isDark = isDark,
                width = sparkW,
                height = sparkH,
            )
        } else {
            null
        }

        val chronometerBase = if (kind == WidgetKind.WIDE_4X2 && model.status == WidgetVisualStatus.STARTED) {
            WidgetDisplayReducer.computeChronometerBase(
                startedAtWallMillis = startedAtMillis,
                nowWallMillis = System.currentTimeMillis(),
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
            )
        } else {
            null
        }

        val chartCache = HashMap<ChartCacheKey, Bitmap?>()
        fun chartFor(spec: WidgetLayoutSpec): Bitmap? {
            if (!kind.hasTrafficCard || !spec.showChart || model.status != WidgetVisualStatus.STARTED) {
                return null
            }
            val chartSpec = WidgetChartRenderer.resolveChartSpec(spec, density, fontScale) ?: return null
            val key = ChartCacheKey(
                widthPx = chartSpec.widthPx,
                heightPx = chartSpec.heightPx,
                topPaddingPx = chartSpec.topPaddingPx.roundToInt(),
                downStrokeTenths = (chartSpec.downStrokePx * 10f).roundToInt(),
            )
            return chartCache.getOrPut(key) {
                WidgetChartRenderer.render(
                    samples = history,
                    downColor = downColor,
                    upColor = upColor,
                    isDark = isDark,
                    spec = chartSpec,
                )
            }
        }

        try {
            for (id in widgetIds) {
                val options = optionsProvider(id)
                val sizes = WidgetSizingResolver.resolveSizes(
                    kind = kind,
                    options = options,
                    isLandscape = isLandscape,
                    supportsMultiSizeRemoteViews = supportsMultiSize,
                )
                val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && sizes.size > 1) {
                    buildResponsiveRemoteViews(
                        context = context,
                        kind = kind,
                        sizes = sizes,
                        snapshot = snapshot,
                        model = model,
                        isDark = isDark,
                        density = density,
                        isRtl = isRtl,
                        systemOuterRadiusDp = systemOuterRadiusDp,
                        chartFor = ::chartFor,
                        sparkBarsBitmap = sparkBarsBitmap,
                        chronometerBase = chronometerBase,
                    )
                } else {
                    val primarySize = sizes.first()
                    val spec = WidgetLayoutSpecResolver.resolve(
                        kind = kind,
                        size = primarySize,
                        supportsDynamicLayoutParams = supportsMultiSize,
                    )
                    buildRemoteViewsForSize(
                        context = context,
                        kind = kind,
                        size = primarySize,
                        snapshot = snapshot,
                        model = model,
                        isDark = isDark,
                        density = density,
                        isRtl = isRtl,
                        systemOuterRadiusDp = systemOuterRadiusDp,
                        chartBitmap = chartFor(spec),
                        sparkBarsBitmap = sparkBarsBitmap,
                        chronometerBase = chronometerBase,
                        resolvedSpec = spec,
                    )
                }
                manager.updateAppWidget(id, views)
            }
        } finally {
            chartCache.values.forEach { it?.recycle() }
            sparkBarsBitmap?.recycle()
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildResponsiveRemoteViews(
        context: Context,
        kind: WidgetKind,
        sizes: List<WidgetSizeDp>,
        snapshot: WidgetSnapshot,
        model: WidgetDisplayModel,
        isDark: Boolean,
        density: Float,
        isRtl: Boolean,
        systemOuterRadiusDp: Float,
        chartFor: (WidgetLayoutSpec) -> Bitmap?,
        sparkBarsBitmap: Bitmap?,
        chronometerBase: Long?,
    ): RemoteViews {
        val viewsBySize = LinkedHashMap<SizeF, RemoteViews>(sizes.size)
        for (size in sizes) {
            val spec = WidgetLayoutSpecResolver.resolve(kind, size)
            viewsBySize[SizeF(size.widthDp, size.heightDp)] = buildRemoteViewsForSize(
                context = context,
                kind = kind,
                size = size,
                snapshot = snapshot,
                model = model,
                isDark = isDark,
                density = density,
                isRtl = isRtl,
                systemOuterRadiusDp = systemOuterRadiusDp,
                chartBitmap = chartFor(spec),
                sparkBarsBitmap = sparkBarsBitmap,
                chronometerBase = chronometerBase,
                resolvedSpec = spec,
            )
        }
        return RemoteViews(viewsBySize)
    }

    private fun buildRemoteViewsForSize(
        context: Context,
        kind: WidgetKind,
        size: WidgetSizeDp,
        snapshot: WidgetSnapshot,
        model: WidgetDisplayModel,
        isDark: Boolean,
        density: Float,
        isRtl: Boolean,
        systemOuterRadiusDp: Float,
        chartBitmap: Bitmap?,
        sparkBarsBitmap: Bitmap?,
        chronometerBase: Long?,
        resolvedSpec: WidgetLayoutSpec,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, kind.layoutId)
        val radii = WidgetRadiusResolver.resolve(
            kind = kind,
            size = size,
            systemOuterRadiusDp = systemOuterRadiusDp,
            innerInsetDp = resolvedSpec.innerRadiusInsetDp,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyDynamicSurfacesAndRadii(views, kind, radii, snapshot.pureBlack)
        }

        applyLayoutSpec(views, resolvedSpec, density, isRtl)

        val glyphRes = when (model.status) {
            WidgetVisualStatus.STARTED, WidgetVisualStatus.STARTING -> R.drawable.ic_widget_glyph
            else -> R.drawable.ic_widget_glyph_idle
        }
        views.setImageViewResource(R.id.widget_glyph, glyphRes)

        val (statusBgRes, statusFgRes) = when (model.status) {
            WidgetVisualStatus.STARTED -> R.drawable.widget_bg_status_ok to R.color.widget_status_ok_fg
            WidgetVisualStatus.STARTING,
            WidgetVisualStatus.STOPPING,
            WidgetVisualStatus.SUSPENDED,
            -> R.drawable.widget_bg_status_warn to R.color.widget_status_warn_fg
            WidgetVisualStatus.STOPPED,
            WidgetVisualStatus.NO_PROFILE,
            -> R.drawable.widget_bg_status_idle to R.color.widget_text_secondary
        }
        if (kind == WidgetKind.BAR_4X1) {
            views.setImageViewResource(R.id.widget_status_dot, R.drawable.ic_widget_dot)
            setImageTintRes(views, context, R.id.widget_status_dot, statusFgRes)
            if (model.status == WidgetVisualStatus.STARTED) {
                val barTitle = model.nodeLabel.ifBlank { model.statusLabel }
                views.setTextViewText(R.id.widget_bar_node_text, barTitle)
                views.setViewVisibility(R.id.widget_bar_node_text, View.VISIBLE)
                views.setViewVisibility(R.id.widget_status_text, View.GONE)
            } else {
                views.setTextViewText(R.id.widget_status_text, model.statusLabel)
                views.setViewVisibility(R.id.widget_status_text, View.VISIBLE)
                views.setViewVisibility(R.id.widget_bar_node_text, View.GONE)
            }
        } else {
            views.setInt(R.id.widget_status_badge, "setBackgroundResource", statusBgRes)
            views.setImageViewResource(R.id.widget_status_dot, R.drawable.ic_widget_dot)
            setImageTintRes(views, context, R.id.widget_status_dot, statusFgRes)
            views.setTextViewText(R.id.widget_status_text, model.statusLabel)
            setTextColorRes(views, context, R.id.widget_status_text, statusFgRes)
        }

        val toggleBgRes = when (model.status) {
            WidgetVisualStatus.STARTED -> R.drawable.widget_toggle_bg_active
            WidgetVisualStatus.STARTING,
            WidgetVisualStatus.STOPPING,
            WidgetVisualStatus.SUSPENDED,
            -> R.drawable.widget_toggle_bg_warn
            WidgetVisualStatus.STOPPED,
            WidgetVisualStatus.NO_PROFILE,
            -> R.drawable.widget_toggle_bg_idle
        }
        views.setInt(R.id.widget_toggle_button, "setBackgroundResource", toggleBgRes)
        val hasCustomPrimary = snapshot.primaryColorLight != 0 || snapshot.primaryColorDark != 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (model.status == WidgetVisualStatus.STARTED && hasCustomPrimary) {
                val lightTint = snapshot.primaryColorLight.takeIf { it != 0 }?.let(ColorStateList::valueOf)
                val darkTint = snapshot.primaryColorDark.takeIf { it != 0 }?.let(ColorStateList::valueOf)
                views.setColorStateList(R.id.widget_toggle_button, "setBackgroundTintList", lightTint, darkTint)
            } else {
                views.setColorStateList(R.id.widget_toggle_button, "setBackgroundTintList", null)
            }
        }

        val isTransitioning = model.status == WidgetVisualStatus.STARTING ||
            model.status == WidgetVisualStatus.STOPPING
        if (isTransitioning) {
            views.setViewVisibility(R.id.widget_toggle_icon, View.GONE)
            views.setViewVisibility(R.id.widget_toggle_progress, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.widget_toggle_progress, View.GONE)
            views.setViewVisibility(R.id.widget_toggle_icon, View.VISIBLE)
            if (model.status == WidgetVisualStatus.STARTED) {
                views.setImageViewResource(R.id.widget_toggle_icon, R.drawable.ic_widget_stop)
                if (hasCustomPrimary) {
                    val lightFg = if (snapshot.primaryColorLight != 0) {
                        readableForeground(snapshot.primaryColorLight)
                    } else {
                        Color.WHITE
                    }
                    val darkFg = if (snapshot.primaryColorDark != 0) {
                        readableForeground(snapshot.primaryColorDark)
                    } else {
                        Color.WHITE
                    }
                    setImageTintDynamic(views, R.id.widget_toggle_icon, lightFg, darkFg, isDark)
                } else {
                    setImageTintRes(views, context, R.id.widget_toggle_icon, R.color.widget_on_primary)
                }
            } else {
                views.setImageViewResource(R.id.widget_toggle_icon, R.drawable.ic_widget_play)
                val iconColorRes = when (model.status) {
                    WidgetVisualStatus.SUSPENDED -> R.color.widget_status_warn_fg
                    WidgetVisualStatus.NO_PROFILE -> R.color.widget_text_secondary
                    else -> R.color.widget_text_primary
                }
                setImageTintRes(views, context, R.id.widget_toggle_icon, iconColorRes)
            }
        }

        val modeIconRes = when (model.modeKey) {
            "global" -> R.drawable.ic_widget_mode_global
            "direct" -> R.drawable.ic_widget_mode_direct
            else -> R.drawable.ic_widget_mode_rule
        }
        views.setImageViewResource(R.id.widget_mode_icon, modeIconRes)
        views.setTextViewText(R.id.widget_mode_text, model.modeLabel)

        if (kind != WidgetKind.BAR_4X1) {
            views.setTextViewText(R.id.widget_node_text, model.nodeLabel)
            val nodeColorRes = if (model.status == WidgetVisualStatus.NO_PROFILE) {
                R.color.widget_text_secondary
            } else {
                R.color.widget_text_primary
            }
            setTextColorRes(views, context, R.id.widget_node_text, nodeColorRes)
            views.setViewVisibility(
                R.id.widget_node_chevron,
                if (model.canSelectProxy) View.VISIBLE else View.GONE,
            )
        }
        if (kind == WidgetKind.WIDE_4X2) {
            val headerVisibility = WidgetDisplayReducer.resolveWideHeaderVisibility(
                isRunning = model.status == WidgetVisualStatus.STARTED,
                hasChronometerBase = chronometerBase != null,
                tunEnabled = snapshot.tunEnabled,
                widthDp = size.widthDp.roundToInt(),
            )
            if (headerVisibility.showChronometer && chronometerBase != null) {
                views.setChronometer(R.id.widget_chronometer, chronometerBase, null, true)
                views.setViewVisibility(R.id.widget_chronometer, View.VISIBLE)
            } else {
                views.setChronometer(R.id.widget_chronometer, SystemClock.elapsedRealtime(), null, false)
                views.setViewVisibility(R.id.widget_chronometer, View.GONE)
            }
            views.setViewVisibility(
                R.id.widget_tun_badge,
                if (headerVisibility.showTunBadge) View.VISIBLE else View.GONE,
            )
            views.setTextViewText(R.id.widget_group_text, model.groupLabel)
        }

        val isRunning = model.status == WidgetVisualStatus.STARTED
        if (isRunning) {
            views.setViewVisibility(R.id.widget_speed_running, View.VISIBLE)
            views.setTextViewText(R.id.widget_down_value, model.downParts.value)
            views.setTextViewText(R.id.widget_down_unit, model.downParts.unit)
            views.setTextViewText(R.id.widget_up_value, model.upParts.value)
            views.setTextViewText(R.id.widget_up_unit, model.upParts.unit)
            if (hasCustomPrimary) {
                setTextColorDynamic(
                    views = views,
                    context = context,
                    viewId = R.id.widget_down_arrow,
                    lightColor = snapshot.primaryColorLight,
                    darkColor = snapshot.primaryColorDark,
                    fallbackResId = R.color.widget_chart_down,
                    isDark = isDark,
                )
            } else {
                setTextColorRes(views, context, R.id.widget_down_arrow, R.color.widget_chart_down)
            }
            if (kind.hasTrafficCard) {
                views.setViewVisibility(R.id.widget_speed_idle, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_speed_primary, View.GONE)
                val barSpec = resolvedSpec as Bar4x1LayoutSpec
                if (barSpec.showSparkBars && sparkBarsBitmap != null) {
                    views.setImageViewBitmap(R.id.widget_spark_bars, sparkBarsBitmap)
                    views.setViewVisibility(R.id.widget_spark_bars, View.VISIBLE)
                } else {
                    views.setViewVisibility(R.id.widget_spark_bars, View.GONE)
                }
            }
        } else {
            views.setViewVisibility(R.id.widget_speed_running, View.GONE)
            views.setTextViewText(R.id.widget_speed_primary, model.primaryLine)
            if (kind.hasTrafficCard) {
                views.setViewVisibility(R.id.widget_speed_idle, View.VISIBLE)
                views.setTextViewText(R.id.widget_speed_secondary, model.secondaryLine)
                val allowSecondary = when (resolvedSpec) {
                    is Compact2x2LayoutSpec -> resolvedSpec.showIdleSecondary
                    is Wide4x2LayoutSpec -> resolvedSpec.showIdleSecondary
                    is Bar4x1LayoutSpec -> false
                }
                views.setViewVisibility(
                    R.id.widget_speed_secondary,
                    if (allowSecondary && model.secondaryLine.isNotBlank()) View.VISIBLE else View.GONE,
                )
            } else {
                views.setViewVisibility(R.id.widget_speed_primary, View.VISIBLE)
                views.setViewVisibility(R.id.widget_spark_bars, View.GONE)
            }
        }

        if (kind.hasTrafficCard) {
            if (chartBitmap != null) {
                views.setImageViewBitmap(R.id.widget_traffic_chart, chartBitmap)
                views.setViewVisibility(R.id.widget_traffic_chart, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_traffic_chart, View.GONE)
            }
        }

        val openAppIntent = openAppPendingIntent(context)
        views.setOnClickPendingIntent(R.id.widget_open_app, openAppIntent)
        if (kind.hasTrafficCard) {
            views.setOnClickPendingIntent(R.id.widget_traffic_card, openAppIntent)
        }

        val toggleIntent = if (model.status == WidgetVisualStatus.NO_PROFILE) {
            openAppIntent
        } else {
            togglePendingIntent(context)
        }
        views.setOnClickPendingIntent(R.id.widget_toggle_button, toggleIntent)

        val modeIntent = if (model.status == WidgetVisualStatus.NO_PROFILE) {
            openAppIntent
        } else {
            actionPendingIntent(context, WidgetPendingAction.ACTION_CYCLE_MODE, REQUEST_CYCLE_MODE)
        }
        views.setOnClickPendingIntent(R.id.widget_mode_button, modeIntent)

        if (kind != WidgetKind.BAR_4X1) {
            val nodeIntent = if (model.canSelectProxy) {
                actionPendingIntent(context, WidgetPendingAction.ACTION_SELECT_PROXY, REQUEST_SELECT_PROXY)
            } else {
                openAppIntent
            }
            views.setOnClickPendingIntent(R.id.widget_node_button, nodeIntent)
        }

        return views
    }


    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Components.mainActivity.intent.apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_OPEN_APP,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun togglePendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            REQUEST_TOGGLE,
            QuickAction.TOGGLE.quickIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun actionPendingIntent(
        context: Context,
        actionKey: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, WidgetActionActivity::class.java).apply {
            action = "${context.packageName}.widget.$actionKey"
            putExtra(WidgetActionActivity.EXTRA_ACTION, actionKey)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

}
