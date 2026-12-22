package com.busmovie.app

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.busmovie.app.core.data.local.UserPreferences
import com.busmovie.app.core.platform.TvModeDetector
import com.busmovie.app.ui.common.AppUpdateHost
import com.busmovie.app.ui.mobile.MobileApp
import com.busmovie.app.ui.theme.BusMovieTheme
import com.busmovie.app.ui.tv.TvApp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var pipAllowed by mutableStateOf(false)
    private var isInPipModeState by mutableStateOf(false)
    private var playerKeyHandler: ((KeyEvent) -> Boolean)? = null

    fun setPlayerKeyHandler(handler: ((KeyEvent) -> Boolean)?) {
        playerKeyHandler = handler
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && playerKeyHandler?.invoke(event) == true) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appContainer = (application as BusMovieApp).container

        setContent {
            val prefs by appContainer.preferencesRepository.preferences.collectAsState(
                initial = UserPreferences()
            )
            val tvEnv = TvModeDetector.inspect(this, forceTvUi = prefs.forceTvUi)

            LaunchedEffect(pipAllowed, tvEnv.effectiveTvMode) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !tvEnv.effectiveTvMode) {
                    runCatching {
                        Api26PipHelper.updateParams(this@MainActivity, pipAllowed)
                    }
                }
            }

            LaunchedEffect(Unit) {
                delay(3500L)
                appContainer.appUpdateManager.checkForUpdates(silent = true)
            }

            BusMovieTheme {
                if (tvEnv.effectiveTvMode) {
                    TvApp(
                        appContext = applicationContext,
                        container = appContainer,
                        tvEnv = tvEnv,
                        currentPrefs = prefs
                    )
                } else {
                    MobileApp(
                        appContext = applicationContext,
                        container = appContainer,
                        tvEnv = tvEnv,
                        currentPrefs = prefs,
                        onPipAllowedChanged = { pipAllowed = it },
                        onEnterPipRequested = { enterPipIfSupported() },
                        isInPipMode = isInPipModeState
                    )
                }
                AppUpdateHost(
                    updateManager = appContainer.appUpdateManager,
                    isTvMode = tvEnv.effectiveTvMode
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (pipAllowed) {
            enterPipIfSupported()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    private fun enterPipIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { Api26PipHelper.enterPip(this, pipAllowed) }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private object Api26PipHelper {
    fun buildParams(window: Window, autoEnter: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        val w = window.decorView.width
        val h = window.decorView.height
        if (w > 0 && h > 0) {
            builder.setSourceRectHint(Rect(0, 0, w, h))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }

    fun updateParams(activity: MainActivity, autoEnter: Boolean) {
        activity.setPictureInPictureParams(buildParams(activity.window, autoEnter))
    }

    fun enterPip(activity: MainActivity, autoEnter: Boolean) {
        activity.enterPictureInPictureMode(buildParams(activity.window, autoEnter))
    }
}
