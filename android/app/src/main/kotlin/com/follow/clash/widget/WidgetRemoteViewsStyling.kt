package com.follow.clash.widget

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.follow.clash.R
import kotlin.math.roundToInt

private const val PURE_BLACK_BLOCK_COLOR = 0xFF1C1C1E.toInt()

@RequiresApi(Build.VERSION_CODES.S)
internal fun applyDynamicSurfacesAndRadii(
    views: RemoteViews,
    kind: WidgetKind,
    radii: WidgetCornerRadii,
    pureBlack: Boolean,
) {
    // Switch to square-cornered drawables so setViewOutlinePreferredRadius governs exact clipping without XML double-clipping.
    views.setInt(android.R.id.background, "setBackgroundResource", R.drawable.widget_bg_card_surface)
    views.setViewOutlinePreferredRadius(
        android.R.id.background,
        radii.outerRadiusDp,
        TypedValue.COMPLEX_UNIT_DIP,
    )
    applyBlockSurface(views, R.id.widget_mode_button, radii.innerRadiusDp)
    if (kind.hasTrafficCard) {
        applyBlockSurface(views, R.id.widget_traffic_card, radii.innerRadiusDp)
        applyBlockSurface(views, R.id.widget_node_button, radii.innerRadiusDp)
    }

    val cardTintDark = if (pureBlack) ColorStateList.valueOf(Color.BLACK) else null
    val blockTintDark = if (pureBlack) ColorStateList.valueOf(PURE_BLACK_BLOCK_COLOR) else null
    setDarkOnlyBackgroundTint(views, android.R.id.background, cardTintDark)
    setDarkOnlyBackgroundTint(views, R.id.widget_mode_button, blockTintDark)
    if (kind.hasTrafficCard) {
        setDarkOnlyBackgroundTint(views, R.id.widget_traffic_card, blockTintDark)
        setDarkOnlyBackgroundTint(views, R.id.widget_node_button, blockTintDark)
    }
}

@RequiresApi(Build.VERSION_CODES.S)
internal fun applyBlockSurface(
    views: RemoteViews,
    viewId: Int,
    radiusDp: Float,
) {
    views.setInt(viewId, "setBackgroundResource", R.drawable.widget_bg_block_surface)
    views.setViewOutlinePreferredRadius(viewId, radiusDp, TypedValue.COMPLEX_UNIT_DIP)
}

internal fun applyLayoutSpec(
    views: RemoteViews,
    spec: WidgetLayoutSpec,
    density: Float,
    isRtl: Boolean,
) {
    val rootPadH = dpToPx(spec.cardPaddingHorizontalDp, density)
    val rootPadV = dpToPx(spec.cardPaddingVerticalDp, density)
    views.setViewPadding(android.R.id.background, rootPadH, rootPadV, rootPadH, rootPadV)

    views.setViewVisibility(R.id.widget_glyph, if (spec.showGlyph) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_mode_text, if (spec.showModeText) View.VISIBLE else View.GONE)
    views.setTextViewTextSize(R.id.widget_mode_text, TypedValue.COMPLEX_UNIT_SP, spec.modeTextSp)

    views.setTextViewTextSize(R.id.widget_down_value, TypedValue.COMPLEX_UNIT_SP, spec.downValueSp)
    views.setTextViewTextSize(R.id.widget_down_arrow, TypedValue.COMPLEX_UNIT_SP, spec.downArrowSp)
    views.setTextViewTextSize(R.id.widget_down_unit, TypedValue.COMPLEX_UNIT_SP, spec.downUnitSp)
    views.setTextViewTextSize(R.id.widget_up_value, TypedValue.COMPLEX_UNIT_SP, spec.upValueSp)
    views.setTextViewTextSize(R.id.widget_up_arrow, TypedValue.COMPLEX_UNIT_SP, spec.upArrowSp)
    views.setTextViewTextSize(R.id.widget_up_unit, TypedValue.COMPLEX_UNIT_SP, spec.upUnitSp)
    views.setTextViewTextSize(R.id.widget_speed_primary, TypedValue.COMPLEX_UNIT_SP, spec.idlePrimarySp)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setViewSquareSizeDp(views, R.id.widget_glyph, spec.glyphSizeDp)
        setViewSquareSizeDp(views, R.id.widget_toggle_button, spec.toggleSizeDp)
        setViewSquareSizeDp(views, R.id.widget_toggle_icon, spec.toggleIconSizeDp)
        setViewSquareSizeDp(views, R.id.widget_toggle_progress, spec.toggleProgressSizeDp)
        views.setViewLayoutMargin(
            R.id.widget_mode_icon,
            RemoteViews.MARGIN_END,
            if (spec.showModeText) spec.modeIconGapDp else 0f,
            TypedValue.COMPLEX_UNIT_DIP,
        )
        val modePadH = dpToPx(
            if (spec.showModeText) spec.modePaddingHorizontalDp else spec.modeIconOnlyPaddingHorizontalDp,
            density,
        )
        views.setViewPadding(R.id.widget_mode_button, modePadH, 0, modePadH, 0)
    } else {
        if (spec.showModeText) {
            val modePadH = dpToPx(spec.modePaddingHorizontalDp, density)
            views.setViewPadding(R.id.widget_mode_button, modePadH, 0, modePadH, 0)
        } else {
            val startPx = dpToPx(spec.modeIconOnlyPaddingHorizontalDp, density)
            val endPx = dpToPx(
                (spec.modeIconOnlyPaddingHorizontalDp - spec.modeIconGapDp).coerceAtLeast(0f),
                density,
            )
            setViewPaddingRelative(views, R.id.widget_mode_button, startPx, 0, endPx, 0, isRtl)
        }
    }

    when (spec) {
        is Compact2x2LayoutSpec -> applyCompact2x2Spec(views, spec, density, isRtl)
        is Wide4x2LayoutSpec -> applyWide4x2Spec(views, spec, density)
        is Bar4x1LayoutSpec -> applyBar4x1Spec(views, spec)
    }
}

internal fun applyCompact2x2Spec(
    views: RemoteViews,
    spec: Compact2x2LayoutSpec,
    density: Float,
    isRtl: Boolean,
) {
    val badgePadH = dpToPx(spec.statusBadgePaddingHorizontalDp, density)
    views.setViewPadding(R.id.widget_status_badge, badgePadH, 0, badgePadH, 0)
    views.setTextViewTextSize(R.id.widget_status_text, TypedValue.COMPLEX_UNIT_SP, spec.statusTextSp)

    val trafficPadH = dpToPx(spec.trafficPaddingHorizontalDp, density)
    val trafficPadTop = dpToPx(spec.trafficPaddingTopDp, density)
    val trafficPadBottom = dpToPx(spec.trafficPaddingBottomDp, density)
    views.setViewPadding(R.id.widget_traffic_content, trafficPadH, trafficPadTop, trafficPadH, trafficPadBottom)
    views.setViewVisibility(R.id.widget_speed_up_row, if (spec.showUploadRow) View.VISIBLE else View.GONE)
    views.setTextViewTextSize(R.id.widget_speed_secondary, TypedValue.COMPLEX_UNIT_SP, spec.idleSecondarySp)

    setViewPaddingRelative(
        views = views,
        viewId = R.id.widget_node_button,
        startPx = dpToPx(spec.nodePaddingStartDp, density),
        topPx = 0,
        endPx = dpToPx(spec.nodePaddingEndDp, density),
        bottomPx = 0,
        isRtl = isRtl,
    )
    views.setTextViewTextSize(R.id.widget_node_text, TypedValue.COMPLEX_UNIT_SP, spec.nodeTextSp)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        views.setInt(R.id.widget_mode_button, "setMinimumWidth", dpToPx(spec.modeMinWidthDp, density))
        views.setViewLayoutHeight(R.id.widget_header, spec.headerHeightDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.widget_status_badge, spec.statusBadgeHeightDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutMargin(
            R.id.widget_traffic_card,
            RemoteViews.MARGIN_TOP,
            spec.sectionGapDp,
            TypedValue.COMPLEX_UNIT_DIP,
        )
        views.setViewLayoutMargin(
            R.id.widget_traffic_card,
            RemoteViews.MARGIN_BOTTOM,
            spec.sectionGapDp,
            TypedValue.COMPLEX_UNIT_DIP,
        )
        views.setViewLayoutHeight(R.id.widget_footer, spec.footerHeightDp, TypedValue.COMPLEX_UNIT_DIP)
    }
}

internal fun applyWide4x2Spec(
    views: RemoteViews,
    spec: Wide4x2LayoutSpec,
    density: Float,
) {
    val badgePadH = dpToPx(spec.statusBadgePaddingHorizontalDp, density)
    views.setViewPadding(R.id.widget_status_badge, badgePadH, 0, badgePadH, 0)
    views.setTextViewTextSize(R.id.widget_status_text, TypedValue.COMPLEX_UNIT_SP, spec.statusTextSp)

    val trafficPadH = dpToPx(spec.trafficPaddingHorizontalDp, density)
    val trafficPadTop = dpToPx(spec.trafficPaddingTopDp, density)
    val trafficPadBottom = dpToPx(spec.trafficPaddingBottomDp, density)
    views.setViewPadding(R.id.widget_traffic_content, trafficPadH, trafficPadTop, trafficPadH, trafficPadBottom)
    views.setViewVisibility(R.id.widget_speed_up_row, if (spec.showUploadRow) View.VISIBLE else View.GONE)
    views.setTextViewTextSize(R.id.widget_speed_secondary, TypedValue.COMPLEX_UNIT_SP, spec.idleSecondarySp)

    val nodePadH = dpToPx(spec.nodePaddingHorizontalDp, density)
    val nodePadV = dpToPx(spec.nodePaddingVerticalDp, density)
    views.setViewPadding(R.id.widget_node_button, nodePadH, nodePadV, nodePadH, nodePadV)
    views.setTextViewTextSize(R.id.widget_group_text, TypedValue.COMPLEX_UNIT_SP, spec.groupTextSp)
    views.setTextViewTextSize(R.id.widget_node_text, TypedValue.COMPLEX_UNIT_SP, spec.nodeTextSp)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        views.setViewLayoutHeight(R.id.widget_header, spec.headerHeightDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.widget_status_badge, spec.statusBadgeHeightDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.widget_mode_button, spec.modeButtonHeightDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutMargin(
            R.id.widget_body,
            RemoteViews.MARGIN_TOP,
            spec.bodyTopGapDp,
            TypedValue.COMPLEX_UNIT_DIP,
        )
        views.setViewLayoutMargin(
            R.id.widget_traffic_card,
            RemoteViews.MARGIN_END,
            spec.bodyColumnGapDp,
            TypedValue.COMPLEX_UNIT_DIP,
        )
    }
}

internal fun applyBar4x1Spec(
    views: RemoteViews,
    spec: Bar4x1LayoutSpec,
) {
    views.setTextViewTextSize(R.id.widget_status_text, TypedValue.COMPLEX_UNIT_SP, spec.statusTextSp)
    views.setTextViewTextSize(R.id.widget_bar_node_text, TypedValue.COMPLEX_UNIT_SP, spec.barNodeTextSp)
    val upVisibility = if (spec.showUploadRow) View.VISIBLE else View.GONE
    views.setViewVisibility(R.id.widget_up_arrow, upVisibility)
    views.setViewVisibility(R.id.widget_up_value, upVisibility)
    views.setViewVisibility(R.id.widget_up_unit, upVisibility)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        views.setViewLayoutHeight(R.id.widget_mode_button, spec.modeButtonHeightDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutMargin(
            R.id.widget_mode_button,
            RemoteViews.MARGIN_END,
            spec.actionGapDp,
            TypedValue.COMPLEX_UNIT_DIP,
        )
        views.setViewLayoutMargin(
            R.id.widget_open_app,
            RemoteViews.MARGIN_END,
            spec.actionGapDp,
            TypedValue.COMPLEX_UNIT_DIP,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.S)
internal fun setViewSquareSizeDp(
    views: RemoteViews,
    viewId: Int,
    sizeDp: Float,
) {
    views.setViewLayoutWidth(viewId, sizeDp, TypedValue.COMPLEX_UNIT_DIP)
    views.setViewLayoutHeight(viewId, sizeDp, TypedValue.COMPLEX_UNIT_DIP)
}

internal fun setViewPaddingRelative(
    views: RemoteViews,
    viewId: Int,
    startPx: Int,
    topPx: Int,
    endPx: Int,
    bottomPx: Int,
    isRtl: Boolean,
) {
    if (isRtl) {
        views.setViewPadding(viewId, endPx, topPx, startPx, bottomPx)
    } else {
        views.setViewPadding(viewId, startPx, topPx, endPx, bottomPx)
    }
}

internal fun dpToPx(dp: Float, density: Float): Int =
    (dp * density).roundToInt().coerceAtLeast(0)

internal fun resolveSystemOuterRadiusDp(context: Context, density: Float): Float {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return WidgetRadiusResolver.FALLBACK_OUTER_RADIUS_DP
    }
    return runCatching {
        context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / density
    }.getOrDefault(0f)
}


internal fun setDarkOnlyBackgroundTint(
    views: RemoteViews,
    viewId: Int,
    darkTint: ColorStateList?,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    if (darkTint != null) {
        views.setColorStateList(viewId, "setBackgroundTintList", null, darkTint)
    } else {
        views.setColorStateList(viewId, "setBackgroundTintList", null)
    }
}

internal fun setTextColorRes(
    views: RemoteViews,
    context: Context,
    viewId: Int,
    colorResId: Int,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        views.setColorStateList(viewId, "setTextColor", colorResId)
    } else {
        views.setTextColor(viewId, ContextCompat.getColor(context, colorResId))
    }
}

internal fun setTextColorDynamic(
    views: RemoteViews,
    context: Context,
    viewId: Int,
    lightColor: Int,
    darkColor: Int,
    fallbackResId: Int,
    isDark: Boolean,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val resolvedLight = lightColor.takeIf { it != 0 }
            ?: ContextCompat.getColor(contextForNightMode(context, false), fallbackResId)
        val resolvedDark = darkColor.takeIf { it != 0 }
            ?: ContextCompat.getColor(contextForNightMode(context, true), fallbackResId)
        views.setColorStateList(
            viewId,
            "setTextColor",
            ColorStateList.valueOf(resolvedLight),
            ColorStateList.valueOf(resolvedDark),
        )
    } else {
        val resolved = (if (isDark) darkColor else lightColor).takeIf { it != 0 }
            ?: ContextCompat.getColor(context, fallbackResId)
        views.setTextColor(viewId, resolved)
    }
}

internal fun contextForNightMode(context: Context, night: Boolean): Context {
    val config = Configuration(context.resources.configuration)
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    return context.createConfigurationContext(config)
}

internal fun setImageTintRes(
    views: RemoteViews,
    context: Context,
    viewId: Int,
    colorResId: Int,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        views.setColorStateList(viewId, "setImageTintList", colorResId)
    } else {
        views.setInt(viewId, "setColorFilter", ContextCompat.getColor(context, colorResId))
    }
}

internal fun setImageTintDynamic(
    views: RemoteViews,
    viewId: Int,
    lightColor: Int,
    darkColor: Int,
    isDark: Boolean,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        views.setColorStateList(
            viewId,
            "setImageTintList",
            ColorStateList.valueOf(lightColor),
            ColorStateList.valueOf(darkColor),
        )
    } else {
        views.setInt(viewId, "setColorFilter", if (isDark) darkColor else lightColor)
    }
}

internal fun isDarkMode(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

internal fun readableForeground(backgroundColor: Int): Int {
    val luminance = (
        0.299 * Color.red(backgroundColor) +
            0.587 * Color.green(backgroundColor) +
            0.114 * Color.blue(backgroundColor)
        ) / 255.0
    return if (luminance > 0.62) Color.BLACK else Color.WHITE
}

internal fun fallbackString(context: Context, key: String): String = when (key) {
    "running" -> context.getString(R.string.widget_status_running)
    "notRunning" -> context.getString(R.string.widget_status_not_running)
    "connecting" -> context.getString(R.string.widget_status_connecting)
    "stopping" -> context.getString(R.string.widget_status_stopping)
    "suspended" -> context.getString(R.string.widget_status_suspended)
    "noProfile" -> context.getString(R.string.widget_status_no_profile)
    "tapToStart" -> context.getString(R.string.widget_tap_to_start)
    "modeRule" -> context.getString(R.string.widget_mode_rule)
    "modeGlobal" -> context.getString(R.string.widget_mode_global)
    "modeDirect" -> context.getString(R.string.widget_mode_direct)
    "direct" -> context.getString(R.string.widget_mode_direct)
    "selectNodeTitle" -> context.getString(R.string.widget_select_node_title)
    "noNodesAvailable" -> context.getString(R.string.widget_no_nodes)
    "openApp" -> context.getString(R.string.widget_open_app)
    "appName" -> context.getString(com.follow.clash.common.R.string.app_name)
    else -> ""
}
