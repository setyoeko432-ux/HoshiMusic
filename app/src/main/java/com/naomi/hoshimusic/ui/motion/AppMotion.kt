package com.naomi.hoshimusic.ui.motion

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import com.naomi.hoshimusic.ui.LocalLowDeviceMode

@OptIn(ExperimentalSharedTransitionApi::class)
internal object AppMotion {
    const val DURATION_SCREEN = 350
    const val DURATION_PLAYER = 400
    const val DURATION_FADE = 280

    const val DURATION_SCREEN_LOW = 160
    const val DURATION_PLAYER_LOW = 180
    const val DURATION_FADE_LOW = 120

    val EASING: Easing = FastOutSlowInEasing

    val PlayerBoundsTransform = BoundsTransform { _, _ ->
        tween(durationMillis = DURATION_PLAYER, easing = EASING)
    }

    val LowDevicePlayerBoundsTransform = BoundsTransform { _, _ ->
        tween(durationMillis = DURATION_PLAYER_LOW, easing = EASING)
    }

    @Composable
    fun rememberPlayerBoundsTransform(): BoundsTransform {
        return if (LocalLowDeviceMode.current) LowDevicePlayerBoundsTransform else PlayerBoundsTransform
    }
}
