package com.busmovie.app.ui.tv

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput

/**
 * `androidx.tv.material3.Surface` and `Button` handle D-pad/Enter via `tvClickable` and ignore
 * touchscreen/mouse taps. Adding `tvTapSupport` enables pointer taps without double-firing on D-pad.
 */
fun Modifier.tvTapSupport(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val currentOnClick by rememberUpdatedState(onClick)
    val currentEnabled by rememberUpdatedState(enabled)
    pointerInput(Unit) {
        detectTapGestures(
            onTap = {
                if (currentEnabled) {
                    currentOnClick()
                }
            }
        )
    }
}
