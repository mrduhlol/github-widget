package com.example.githubwidget.ui.stats

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Signed displacement for a looping frame in [0, 1). Progress 1 selects the still poster. */
internal fun studioMotion(config: ShareConfig, progress: Float, index: Int, size: Int): Float {
    val cycles = config.twinkleSpeed.cycles
    if (progress >= 1f || cycles == 0f) return 0f

    val phase = progress * cycles * (2 * PI)
    val position = (index + 0.5) / size.coerceAtLeast(1)
    return when (config.dotAnimation) {
        // Golden-angle spacing scatters peaks without storing random state per element.
        DotAnimation.TWINKLE -> sin(phase + index * 2.3999632).toFloat()
        DotAnimation.WAVE -> sin(phase - position * (2 * PI)).toFloat()
        DotAnimation.PULSE -> sin(phase - abs(position - 0.5) * (2 * PI)).toFloat()
        DotAnimation.CASCADE -> {
            val wave = sin(phase - position * (2 * PI)).toFloat()
            wave * wave * wave
        }
        DotAnimation.SPARKLE -> {
            val wave = sin(phase - index * 2.3999632).toFloat()
            val square = wave * wave
            val fourth = square * square
            fourth * fourth * wave
        }
    }
}
