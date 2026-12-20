package com.follow.clash.widget

import com.follow.clash.R
import com.follow.clash.RunState
import com.follow.clash.models.WidgetSnapshot
import com.follow.clash.service.models.Traffic
import java.util.Locale

internal enum class WidgetKind(
    val layoutId: Int,
    val hasTrafficCard: Boolean,
) {
    COMPACT_2X2(R.layout.widget_layout_2x2, hasTrafficCard = true),
    WIDE_4X2(R.layout.widget_layout_4x2, hasTrafficCard = true),
    BAR_4X1(R.layout.widget_layout_4x1, hasTrafficCard = false),
}

internal enum class WidgetVisualStatus {
    NO_PROFILE,
    STOPPED,
    STARTING,
    STARTED,
    STOPPING,
    SUSPENDED,
}

internal data class SpeedParts(
    val value: String,
    val unit: String,
)

internal data class WideHeaderVisibility(
    val showChronometer: Boolean,
    val showTunBadge: Boolean,
)

internal data class WidgetDisplayModel(
    val status: WidgetVisualStatus,
    val statusLabel: String,
    val modeKey: String,
    val modeLabel: String,
    val groupLabel: String,
    val nodeLabel: String,
    val canSelectProxy: Boolean,
    val showTunBadge: Boolean,
    val primaryLine: String,
    val secondaryLine: String,
    val downParts: SpeedParts,
    val upParts: SpeedParts,
)

internal object WidgetDisplayReducer {
    private const val EMPTY_PLACEHOLDER = "—"
    internal const val WIDE_CHRONO_MIN_WIDTH_DP = 275
    internal const val WIDE_TUN_MIN_WIDTH_DP = 310

    fun deriveStatus(
        runState: RunState,
        snapshot: WidgetSnapshot,
    ): WidgetVisualStatus = when (runState) {
        RunState.STARTING -> WidgetVisualStatus.STARTING
        RunState.STOPPING -> WidgetVisualStatus.STOPPING
        RunState.STARTED -> WidgetVisualStatus.STARTED
        RunState.STOPPED -> when {
            snapshot.suspended -> WidgetVisualStatus.SUSPENDED
            !snapshot.hasProfile -> WidgetVisualStatus.NO_PROFILE
            else -> WidgetVisualStatus.STOPPED
        }
    }

    fun formatSpeedParts(bytesPerSecond: Long): SpeedParts {
        val units = arrayOf("B/s", "KB/s", "MB/s", "GB/s", "TB/s")
        var value = bytesPerSecond.coerceAtLeast(0L).toDouble()
        var unit = 0
        while (value >= 1024.0 && unit < units.lastIndex) {
            value /= 1024.0
            unit++
        }
        val formatted = if (unit == 0) {
            value.toLong().toString()
        } else {
            String.format(Locale.ROOT, "%.1f", value)
        }
        return SpeedParts(value = formatted, unit = units[unit])
    }

    fun formatSpeedCompactParts(bytesPerSecond: Long): SpeedParts {
        val units = arrayOf("B", "K", "M", "G", "T")
        var value = bytesPerSecond.coerceAtLeast(0L).toDouble()
        var unit = 0
        while (value >= 1024.0 && unit < units.lastIndex) {
            value /= 1024.0
            unit++
        }
        val formatted = if (unit == 0) {
            value.toLong().toString()
        } else {
            String.format(Locale.ROOT, "%.1f", value)
        }
        return SpeedParts(value = formatted, unit = units[unit])
    }

    fun formatSpeed(bytesPerSecond: Long): String =
        formatSpeedParts(bytesPerSecond).let { "${it.value} ${it.unit}" }

    fun formatSpeedCompact(bytesPerSecond: Long): String =
        formatSpeedCompactParts(bytesPerSecond).let { "${it.value}${it.unit}" }

    fun computeChronometerBase(
        startedAtWallMillis: Long,
        nowWallMillis: Long,
        nowElapsedRealtimeMillis: Long,
    ): Long? {
        if (startedAtWallMillis <= 0L) return null
        val elapsedMillis = (nowWallMillis - startedAtWallMillis).coerceAtLeast(0L)
        return nowElapsedRealtimeMillis - elapsedMillis
    }

    fun resolveWideHeaderVisibility(
        isRunning: Boolean,
        hasChronometerBase: Boolean,
        tunEnabled: Boolean,
        widthDp: Int,
    ): WideHeaderVisibility {
        if (!isRunning) {
            return WideHeaderVisibility(showChronometer = false, showTunBadge = false)
        }
        val showChrono = hasChronometerBase && (widthDp <= 0 || widthDp >= WIDE_CHRONO_MIN_WIDTH_DP)
        val showTun = tunEnabled && (widthDp <= 0 || widthDp >= WIDE_TUN_MIN_WIDTH_DP)
        return WideHeaderVisibility(
            showChronometer = showChrono,
            showTunBadge = showTun,
        )
    }

    fun reduce(
        kind: WidgetKind,
        runState: RunState,
        snapshot: WidgetSnapshot,
        traffic: Traffic,
        fallbackLabel: (String) -> String,
    ): WidgetDisplayModel {
        val status = deriveStatus(runState, snapshot)
        fun label(key: String): String =
            snapshot.labels[key]?.takeIf { it.isNotBlank() } ?: fallbackLabel(key)

        val statusLabel = when (status) {
            WidgetVisualStatus.STARTED -> label("running")
            WidgetVisualStatus.STARTING -> label("connecting")
            WidgetVisualStatus.STOPPING -> label("stopping")
            WidgetVisualStatus.SUSPENDED -> label("suspended")
            WidgetVisualStatus.NO_PROFILE -> label("noProfile")
            WidgetVisualStatus.STOPPED -> label("notRunning")
        }

        val modeKey = when (snapshot.mode.lowercase(Locale.ROOT)) {
            "global" -> "global"
            "direct" -> "direct"
            else -> "rule"
        }
        val modeLabel = when (modeKey) {
            "global" -> label("modeGlobal")
            "direct" -> label("modeDirect")
            else -> label("modeRule")
        }

        val canSelect = status != WidgetVisualStatus.NO_PROFILE &&
            modeKey != "direct" &&
            snapshot.canSelectProxy &&
            snapshot.proxyNames.isNotEmpty()

        val nodeLabel = when {
            status == WidgetVisualStatus.NO_PROFILE -> EMPTY_PLACEHOLDER
            modeKey == "direct" -> label("direct")
            snapshot.nodeName.isNotBlank() -> snapshot.nodeName
            snapshot.profileName.isNotBlank() -> snapshot.profileName
            else -> modeLabel
        }

        val groupLabel = when {
            status == WidgetVisualStatus.NO_PROFILE -> label("appName")
            modeKey == "direct" -> modeLabel
            snapshot.groupName.isNotBlank() -> snapshot.groupName
            else -> modeLabel
        }

        val downParts = if (kind.hasTrafficCard) {
            formatSpeedParts(traffic.down)
        } else {
            formatSpeedCompactParts(traffic.down)
        }
        val upParts = if (kind.hasTrafficCard) {
            formatSpeedParts(traffic.up)
        } else {
            formatSpeedCompactParts(traffic.up)
        }

        val primaryLine: String
        val secondaryLine: String
        if (status == WidgetVisualStatus.STARTED) {
            if (kind.hasTrafficCard) {
                primaryLine = "↓ ${downParts.value} ${downParts.unit}"
                secondaryLine = "↑ ${upParts.value} ${upParts.unit}"
            } else {
                val down = "↓${downParts.value}${downParts.unit}"
                val up = "↑${upParts.value}${upParts.unit}"
                primaryLine = "$down $up"
                secondaryLine = up
            }
        } else {
            val profile = snapshot.profileName.trim()
            primaryLine = when (status) {
                WidgetVisualStatus.NO_PROFILE -> label("openApp")
                WidgetVisualStatus.STARTING -> label("connecting")
                WidgetVisualStatus.STOPPING -> label("stopping")
                WidgetVisualStatus.SUSPENDED -> label("suspended")
                WidgetVisualStatus.STOPPED -> profile.ifBlank { label("tapToStart") }
                WidgetVisualStatus.STARTED -> ""
            }
            secondaryLine = when (status) {
                WidgetVisualStatus.NO_PROFILE -> label("appName")
                WidgetVisualStatus.STOPPED -> if (profile.isNotBlank()) label("tapToStart") else ""
                else -> profile
            }
        }

        return WidgetDisplayModel(
            status = status,
            statusLabel = statusLabel,
            modeKey = modeKey,
            modeLabel = modeLabel,
            groupLabel = groupLabel,
            nodeLabel = nodeLabel,
            canSelectProxy = canSelect,
            showTunBadge = status == WidgetVisualStatus.STARTED && snapshot.tunEnabled,
            primaryLine = primaryLine,
            secondaryLine = secondaryLine,
            downParts = downParts,
            upParts = upParts,
        )
    }
}

