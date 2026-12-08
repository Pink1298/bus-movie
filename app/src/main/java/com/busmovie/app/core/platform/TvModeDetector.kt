package com.busmovie.app.core.platform

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

data class TvEnvironmentInfo(
    val isSystemTv: Boolean,
    val hasLeanbackFeature: Boolean,
    val hasTouchscreen: Boolean,
    val effectiveTvMode: Boolean
)

object TvModeDetector {
    fun isSystemTvDevice(
        isUiModeTv: Boolean,
        hasLeanback: Boolean,
        hasTouchscreen: Boolean
    ): Boolean = isUiModeTv || hasLeanback || !hasTouchscreen

    fun inspect(context: Context, forceTvUi: Boolean): TvEnvironmentInfo {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isUiModeTv = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val pm = context.packageManager
        val hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val hasTouchscreen = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        val isSystemTv = isSystemTvDevice(isUiModeTv, hasLeanback, hasTouchscreen)
        val effectiveTv = isSystemTv || forceTvUi
        return TvEnvironmentInfo(
            isSystemTv = isSystemTv,
            hasLeanbackFeature = hasLeanback,
            hasTouchscreen = hasTouchscreen,
            effectiveTvMode = effectiveTv
        )
    }
}
