package com.example.ui.performance

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.PlaybackSettings

enum class DeviceTier(val label: String) {
    LOW_END("Low-End Device"),
    MID_RANGE("Balanced Device"),
    HIGH_END("High-End Device"),
}

@Immutable
data class DeviceCapabilities(
    val totalRamMb: Long = 4096L,
    val cpuCores: Int = 4,
    val isLowRamDevice: Boolean = false,
    val tier: DeviceTier = DeviceTier.MID_RANGE,
    val systemReducedMotion: Boolean = false,
    val systemPowerSaveMode: Boolean = false,
)

@Immutable
data class ResolvedPerformanceConfig(
    val effectiveTier: DeviceTier = DeviceTier.MID_RANGE,
    val profile: PerformanceProfile = PerformanceProfile.AUTO,
    val targetMaxFps: Int = DevicePerformanceMonitor.GLOBAL_TARGET_FPS,
    val enableBlur: Boolean = false,
    val enableComplexShadows: Boolean = true,
    val enableMarquee: Boolean = true,
    val enableAmbientAnimation: Boolean = true,
    val reducedTransitions: Boolean = false,
    val useRgb565Decoding: Boolean = false,
    val decodeThumbnailMaxPx: Int = 256,
    val decodeHeroMaxPx: Int = 720,
    val coilMemoryCachePercent: Double = 0.14,
    val coilDiskCacheMb: Long = 64L,
)

@Immutable
data class DisplayModeInfo(
    val modeId: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float,
)

val LocalPerformanceConfig = compositionLocalOf { ResolvedPerformanceConfig() }

object DevicePerformanceMonitor {
    const val GLOBAL_TARGET_FPS = 60

    fun inspectCapabilities(context: Context): DeviceCapabilities {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamMb = runCatching {
            am?.getMemoryInfo(memInfo)
            (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
        }.getOrDefault(4096L)

        val isLowRam = runCatching { am?.isLowRamDevice ?: false }.getOrDefault(false)
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val animScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        val systemReducedMotion = animScale == 0f

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val systemPowerSave = runCatching { pm?.isPowerSaveMode ?: false }.getOrDefault(false)

        val tier = classifyDeviceTier(
            totalRamMb = totalRamMb,
            cpuCores = cpuCores,
            isLowRamDevice = isLowRam,
        )
        return DeviceCapabilities(
            totalRamMb = totalRamMb,
            cpuCores = cpuCores,
            isLowRamDevice = isLowRam,
            tier = tier,
            systemReducedMotion = systemReducedMotion,
            systemPowerSaveMode = systemPowerSave,
        )
    }

    fun classifyDeviceTier(
        totalRamMb: Long,
        cpuCores: Int,
        isLowRamDevice: Boolean,
    ): DeviceTier {
        if (isLowRamDevice || totalRamMb <= 4200L || cpuCores <= 4) {
            return DeviceTier.LOW_END
        }
        if (totalRamMb >= 7500L && cpuCores >= 8) {
            return DeviceTier.HIGH_END
        }
        return DeviceTier.MID_RANGE
    }

    fun resolveConfig(
        capabilities: DeviceCapabilities,
        settings: PlaybackSettings,
    ): ResolvedPerformanceConfig {
        val baseTier = when (settings.performanceProfile) {
            PerformanceProfile.AUTO -> {
                if (capabilities.systemPowerSaveMode) DeviceTier.LOW_END else capabilities.tier
            }
            PerformanceProfile.LITE -> DeviceTier.LOW_END
            PerformanceProfile.BALANCED -> DeviceTier.MID_RANGE
            PerformanceProfile.PERFORMANCE -> DeviceTier.HIGH_END
        }

        val batteryOrLow = settings.batterySaver ||
            (settings.performanceProfile == PerformanceProfile.AUTO && capabilities.systemPowerSaveMode)
        val effectiveTier = if (batteryOrLow) DeviceTier.LOW_END else baseTier
        val reduceAnim = settings.reducedMotion ||
            capabilities.systemReducedMotion ||
            settings.batterySaver ||
            settings.performanceProfile == PerformanceProfile.LITE
        val disableBlur = settings.reduceBlurEffects ||
            settings.batterySaver ||
            effectiveTier != DeviceTier.HIGH_END

        return when (effectiveTier) {
            DeviceTier.LOW_END -> ResolvedPerformanceConfig(
                effectiveTier = effectiveTier,
                profile = settings.performanceProfile,
                targetMaxFps = GLOBAL_TARGET_FPS,
                enableBlur = false,
                enableComplexShadows = false,
                enableMarquee = !reduceAnim,
                enableAmbientAnimation = false,
                reducedTransitions = reduceAnim,
                useRgb565Decoding = true,
                decodeThumbnailMaxPx = 192,
                decodeHeroMaxPx = 540,
                coilMemoryCachePercent = 0.10,
                coilDiskCacheMb = 40L,
            )

            DeviceTier.MID_RANGE -> ResolvedPerformanceConfig(
                effectiveTier = effectiveTier,
                profile = settings.performanceProfile,
                targetMaxFps = GLOBAL_TARGET_FPS,
                enableBlur = !disableBlur,
                enableComplexShadows = true,
                enableMarquee = !reduceAnim,
                enableAmbientAnimation = !reduceAnim,
                reducedTransitions = reduceAnim,
                useRgb565Decoding = false,
                decodeThumbnailMaxPx = 256,
                decodeHeroMaxPx = 720,
                coilMemoryCachePercent = 0.14,
                coilDiskCacheMb = 64L,
            )

            DeviceTier.HIGH_END -> ResolvedPerformanceConfig(
                effectiveTier = effectiveTier,
                profile = settings.performanceProfile,
                targetMaxFps = GLOBAL_TARGET_FPS,
                enableBlur = !disableBlur,
                enableComplexShadows = true,
                enableMarquee = !reduceAnim,
                enableAmbientAnimation = !reduceAnim,
                reducedTransitions = reduceAnim,
                useRgb565Decoding = false,
                decodeThumbnailMaxPx = 320,
                decodeHeroMaxPx = 900,
                coilMemoryCachePercent = 0.18,
                coilDiskCacheMb = 80L,
            )
        }
    }

    /**
     * Picks the best 60Hz (<= 61f) display mode preserving current resolution when the
     * active panel runs above 60Hz (90Hz / 120Hz / 144Hz). Returns null when the panel is
     * already <= 60Hz or no matching 60Hz mode exists, so we never force unsupported modes.
     */
    fun selectCapped60HzModeId(
        modes: List<DisplayModeInfo>,
        currentModeId: Int,
    ): Int? {
        if (modes.isEmpty()) return null
        val current = modes.firstOrNull { it.modeId == currentModeId }
        if (current != null && current.refreshRate <= 61f) {
            return null
        }

        val sameResModes = if (current != null) {
            modes.filter { it.width == current.width && it.height == current.height }
        } else {
            modes
        }
        val pool = sameResModes.ifEmpty { modes }
        val sixtyHz = pool
            .filter { it.refreshRate in 58f..61.5f }
            .maxByOrNull { it.refreshRate }
        return sixtyHz?.modeId
    }

    /**
     * Returns 60f when the display natively refreshes above 60Hz, or 0f (system default)
     * on 60Hz / 50Hz panels so lower refresh hardware stays untouched.
     */
    fun computePreferredWindowRefreshRate(displayRefreshRate: Float): Float {
        return if (displayRefreshRate > 61f) GLOBAL_TARGET_FPS.toFloat() else 0f
    }

    /**
     * Always locks a 60Hz display mode when the panel supports high refresh rates (> 61Hz),
     * even if the adaptive/LTPO display is currently idling at 60Hz on launch, preventing
     * touch-boost spikes to 90Hz/120Hz.
     */
    fun selectLocked60HzModeId(
        modes: List<DisplayModeInfo>,
        currentModeId: Int,
    ): Int? {
        if (modes.isEmpty()) return null
        val supportsHighRefresh = modes.any { it.refreshRate > 61f }
        if (!supportsHighRefresh) return null

        val current = modes.firstOrNull { it.modeId == currentModeId }
        val sameResModes = if (current != null) {
            modes.filter { it.width == current.width && it.height == current.height }
        } else {
            modes
        }
        val pool = sameResModes.ifEmpty { modes }
        return pool
            .filter { it.refreshRate in 58f..61.5f }
            .maxByOrNull { it.refreshRate }
            ?.modeId
    }

    /**
     * Returns 60f whenever the display supports or runs above 60Hz so adaptive displays
     * stay pinned to 60 FPS across idle and touch-boost states.
     */
    fun computeLockedWindowRefreshRate(
        modes: List<DisplayModeInfo>,
        displayRefreshRate: Float,
    ): Float {
        val hasHighRefresh = displayRefreshRate > 61f || modes.any { it.refreshRate > 61f }
        return if (hasHighRefresh) GLOBAL_TARGET_FPS.toFloat() else 0f
    }
}

class FrameRateCapController(private val activity: ComponentActivity) {
    private val displayManager = activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private var attached = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (attached) applyCap()
        }
    }

    fun attach() {
        if (!attached) {
            runCatching {
                displayManager?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
            }
            attached = true
        }
        applyCap()
    }

    fun reapply() {
        if (attached) applyCap()
    }

    fun detach() {
        if (attached) {
            runCatching { displayManager?.unregisterDisplayListener(displayListener) }
            attached = false
        }
    }

    private fun applyCap() {
        val window = activity.window ?: return
        val display: Display? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            }
        }.getOrNull() ?: displayManager?.getDisplay(Display.DEFAULT_DISPLAY)

        if (display == null) return

        runCatching {
            val attrs = window.attributes
            var changed = false

            val supported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                display.supportedModes.map {
                    DisplayModeInfo(
                        modeId = it.modeId,
                        width = it.physicalWidth,
                        height = it.physicalHeight,
                        refreshRate = it.refreshRate,
                    )
                }
            } else {
                emptyList()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val activeMode = display.mode
                val cappedModeId = DevicePerformanceMonitor.selectLocked60HzModeId(
                    modes = supported,
                    currentModeId = activeMode.modeId,
                )
                if (cappedModeId != null && attrs.preferredDisplayModeId != cappedModeId) {
                    attrs.preferredDisplayModeId = cappedModeId
                    changed = true
                }
            }

            val preferredRate = DevicePerformanceMonitor.computeLockedWindowRefreshRate(
                modes = supported,
                displayRefreshRate = display.refreshRate,
            )
            if (attrs.preferredRefreshRate != preferredRate) {
                attrs.preferredRefreshRate = preferredRate
                changed = true
            }

            if (Build.VERSION.SDK_INT >= 35) {
                runCatching {
                    val method = attrs.javaClass.getMethod("setFrameRateBoostOnTouchEnabled", Boolean::class.javaPrimitiveType)
                    method.invoke(attrs, false)
                    changed = true
                }
                runCatching {
                    val reqMethod = window.decorView.javaClass.getMethod("setRequestedFrameRate", Float::class.javaPrimitiveType)
                    reqMethod.invoke(window.decorView, DevicePerformanceMonitor.GLOBAL_TARGET_FPS.toFloat())
                }
            }

            if (changed) {
                window.attributes = attrs
            }
        }
    }
}
