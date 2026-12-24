package com.ktuongfx.app.ui.common

import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** Fling trượt xa hơn mặc định một chút (cảm giác "trôi" như Netflix). */
@Composable
fun rememberGlideFling(multiplier: Float = 1.3f): FlingBehavior {
    val inner = ScrollableDefaults.flingBehavior()
    return remember(inner, multiplier) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float =
                with(inner) { performFling(initialVelocity * multiplier) }
        }
    }
}
