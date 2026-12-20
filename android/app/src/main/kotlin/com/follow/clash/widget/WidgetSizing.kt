package com.follow.clash.widget

internal data class WidgetSizeDp(
    val widthDp: Float,
    val heightDp: Float,
)

internal data class WidgetOptionsSnapshot(
    val explicitSizes: List<WidgetSizeDp> = emptyList(),
    val minWidthDp: Int = 0,
    val maxWidthDp: Int = 0,
    val minHeightDp: Int = 0,
    val maxHeightDp: Int = 0,
) {
    fun hasAnyDimension(): Boolean =
        explicitSizes.any { it.widthDp.isFinite() && it.heightDp.isFinite() && it.widthDp > 0f && it.heightDp > 0f } ||
            minWidthDp > 0 ||
            maxWidthDp > 0 ||
            minHeightDp > 0 ||
            maxHeightDp > 0
}

internal enum class WidgetDensityTier {
    COMPACT,
    REGULAR,
    SPACIOUS,
}

internal data class WidgetCornerRadii(
    val outerRadiusDp: Float,
    val innerRadiusDp: Float,
)

internal object WidgetSizingResolver {
    fun defaultSize(kind: WidgetKind): WidgetSizeDp = when (kind) {
        WidgetKind.COMPACT_2X2 -> WidgetSizeDp(widthDp = 168f, heightDp = 168f)
        WidgetKind.WIDE_4X2 -> WidgetSizeDp(widthDp = 320f, heightDp = 160f)
        WidgetKind.BAR_4X1 -> WidgetSizeDp(widthDp = 320f, heightDp = 64f)
    }

    fun resolveSizes(
        kind: WidgetKind,
        options: WidgetOptionsSnapshot,
        isLandscape: Boolean,
        supportsMultiSizeRemoteViews: Boolean,
    ): List<WidgetSizeDp> {
        if (supportsMultiSizeRemoteViews) {
            val validExplicit = options.explicitSizes
                .filter { it.widthDp.isFinite() && it.heightDp.isFinite() && it.widthDp > 0f && it.heightDp > 0f }
                .distinct()
            if (validExplicit.isNotEmpty()) {
                return validExplicit
            }
        }

        val hasMinMax = options.minWidthDp > 0 ||
            options.maxWidthDp > 0 ||
            options.minHeightDp > 0 ||
            options.maxHeightDp > 0
        if (!hasMinMax) {
            return listOf(defaultSize(kind))
        }

        val fallback = defaultSize(kind)
        val portraitWidth = (options.minWidthDp.takeIf { it > 0 } ?: options.maxWidthDp.takeIf { it > 0 })
            ?.toFloat() ?: fallback.widthDp
        val portraitHeight = (options.maxHeightDp.takeIf { it > 0 } ?: options.minHeightDp.takeIf { it > 0 })
            ?.toFloat() ?: fallback.heightDp
        val landscapeWidth = (options.maxWidthDp.takeIf { it > 0 } ?: options.minWidthDp.takeIf { it > 0 })
            ?.toFloat() ?: fallback.widthDp
        val landscapeHeight = (options.minHeightDp.takeIf { it > 0 } ?: options.maxHeightDp.takeIf { it > 0 })
            ?.toFloat() ?: fallback.heightDp

        val portrait = WidgetSizeDp(widthDp = portraitWidth, heightDp = portraitHeight)
        val landscape = WidgetSizeDp(widthDp = landscapeWidth, heightDp = landscapeHeight)

        if (supportsMultiSizeRemoteViews) {
            return if (portrait == landscape) listOf(portrait) else listOf(portrait, landscape)
        }
        return listOf(if (isLandscape) landscape else portrait)
    }
}

internal object WidgetRadiusResolver {
    const val FALLBACK_OUTER_RADIUS_DP = 24f
    const val BAR_HEIGHT_RADIUS_RATIO = 0.35f
    const val BAR_MIN_OUTER_RADIUS_DP = 10f
    const val MAX_RADIUS_SHORT_SIDE_RATIO = 0.5f

    fun resolve(
        kind: WidgetKind,
        size: WidgetSizeDp,
        systemOuterRadiusDp: Float,
        innerInsetDp: Float,
    ): WidgetCornerRadii {
        val baseOuter = if (systemOuterRadiusDp.isFinite() && systemOuterRadiusDp > 0f) {
            systemOuterRadiusDp
        } else {
            FALLBACK_OUTER_RADIUS_DP
        }
        val shortSide = minOf(size.widthDp, size.heightDp).coerceAtLeast(0f)
        val geometryMax = if (shortSide > 0f) shortSide * MAX_RADIUS_SHORT_SIDE_RATIO else baseOuter
        val outer = if (kind == WidgetKind.BAR_4X1 && size.heightDp > 0f) {
            val barCap = (size.heightDp * BAR_HEIGHT_RADIUS_RATIO)
                .coerceAtLeast(BAR_MIN_OUTER_RADIUS_DP)
                .coerceAtMost(geometryMax)
            minOf(baseOuter, barCap)
        } else {
            minOf(baseOuter, geometryMax)
        }.coerceAtLeast(0f)

        val inset = innerInsetDp.coerceAtLeast(0f)
        val inner = (outer - inset).coerceIn(0f, outer)
        return WidgetCornerRadii(
            outerRadiusDp = outer,
            innerRadiusDp = inner,
        )
    }
}

internal data class WidgetConfigSignature(
    val nightMode: Int,
    val densityDpi: Int,
    val fontScale: Float,
    val orientation: Int,
)

internal class WidgetConfigChangeTracker(
    initial: WidgetConfigSignature,
) {
    private var last: WidgetConfigSignature = initial

    fun shouldRefresh(next: WidgetConfigSignature): Boolean {
        if (next == last) return false
        last = next
        return true
    }
}
