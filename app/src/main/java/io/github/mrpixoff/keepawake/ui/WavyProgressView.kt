package io.github.mrpixoff.keepawake.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Compact Material 3 Expressive-style progress indicator: a pill-shaped track
 * whose filled part has a calm, smoothly animated sine-wave edge. The wave only
 * animates while [setActive] is true and the view is attached to a window.
 */
class WavyProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var progress = 0f
    private var active = false
    private var phase = 0f
    private var animator: ValueAnimator? = null

    private val density = resources.displayMetrics.density
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MaterialColors.getColor(
            context,
            MaterialR.attr.colorOutlineVariant,
            Color.LTGRAY
        )
    }
    private val waveBackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MaterialColors.getColor(context, AppCompatR.attr.colorPrimary, Color.BLUE)
        alpha = 80
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MaterialColors.getColor(context, AppCompatR.attr.colorPrimary, Color.BLUE)
    }
    private val clipPath = Path()
    private val wavePath = Path()
    private val waveBackPath = Path()

    fun setProgress(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        if (progress != clamped) {
            progress = clamped
            invalidate()
        }
    }

    fun setActive(value: Boolean) {
        if (active == value) return
        active = value
        if (active) {
            if (isAttachedToWindow) startWave()
        } else {
            stopWave()
        }
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (active) startWave()
    }

    override fun onDetachedFromWindow() {
        stopWave()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val width = width.toFloat()
        val height = height.toFloat()
        if (width <= 0f || height <= 0f) return

        val radius = height / 2f
        canvas.drawRoundRect(0f, 0f, width, height, radius, radius, trackPaint)

        val filledWidth = width * progress
        if (filledWidth <= 0f) return

        clipPath.reset()
        clipPath.addRoundRect(0f, 0f, width, height, radius, radius, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(clipPath)

        val amplitude = height * 0.24f
        val baseline = height * 0.5f
        val wavelength = (height * 2.4f).coerceAtLeast(22f * density)
        val step = (2f * density).coerceAtLeast(1.5f)

        drawWave(
            canvas = canvas,
            path = waveBackPath,
            paint = waveBackPaint,
            filledWidth = filledWidth,
            height = height,
            baseline = baseline + amplitude * 0.35f,
            amplitude = amplitude * 0.85f,
            wavelength = wavelength,
            step = step,
            phaseOffset = phase + 1.9f
        )
        drawWave(
            canvas = canvas,
            path = wavePath,
            paint = wavePaint,
            filledWidth = filledWidth,
            height = height,
            baseline = baseline,
            amplitude = amplitude,
            wavelength = wavelength,
            step = step,
            phaseOffset = phase
        )
        canvas.restoreToCount(save)
    }

    private fun drawWave(
        canvas: Canvas,
        path: Path,
        paint: Paint,
        filledWidth: Float,
        height: Float,
        baseline: Float,
        amplitude: Float,
        wavelength: Float,
        step: Float,
        phaseOffset: Float
    ) {
        path.reset()
        path.moveTo(0f, waveY(0f, baseline, amplitude, wavelength, phaseOffset))
        var x = step
        while (x < filledWidth) {
            path.lineTo(x, waveY(x, baseline, amplitude, wavelength, phaseOffset))
            x += step
        }
        path.lineTo(filledWidth, waveY(filledWidth, baseline, amplitude, wavelength, phaseOffset))
        path.lineTo(filledWidth, height)
        path.lineTo(0f, height)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun waveY(
        x: Float,
        baseline: Float,
        amplitude: Float,
        wavelength: Float,
        phaseOffset: Float
    ): Float {
        val angle = (x / wavelength) * TWO_PI + phaseOffset
        return baseline + sin(angle.toDouble()).toFloat() * amplitude
    }

    private fun startWave() {
        if (animator != null) return
        phase = 0f
        animator = ValueAnimator.ofFloat(0f, TWO_PI).apply {
            duration = WAVE_DURATION_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopWave() {
        animator?.cancel()
        animator = null
    }

    private companion object {
        const val WAVE_DURATION_MS = 1_800L
        val TWO_PI = (2.0 * PI).toFloat()
    }
}
