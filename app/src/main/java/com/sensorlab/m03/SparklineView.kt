package com.sensorlab.m03

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import java.util.ArrayDeque

/**
 * Multi-channel sparkline for M03.
 * Channels: leftEAR (red), rightEAR (orange), gazeH (cyan), gazeV (yellow)
 */
class SparklineView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val MAX_SAMPLES = 150
    private val leftEarSamples  = ArrayDeque<Float>()
    private val rightEarSamples = ArrayDeque<Float>()
    private val gazeHSamples    = ArrayDeque<Float>()
    private val gazeVSamples    = ArrayDeque<Float>()

    private val bgPaint = Paint().apply { color = Color.parseColor("#0D0D16") }

    private val earLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.parseColor("#FF4444")
    }
    private val earRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.parseColor("#FF8800")
    }
    private val gazeHPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.CYAN
    }
    private val gazeVPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.YELLOW
    }
    private val threshPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1f
        color = Color.parseColor("#884444"); pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
    }
    private val zeroLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1f; color = Color.parseColor("#333344")
    }

    var blinkThreshold: Float = 0.15f

    fun addSample(leftEar: Float, rightEar: Float, gazeH: Float, gazeV: Float) {
        fun push(q: ArrayDeque<Float>, v: Float) {
            q.addLast(v)
            while (q.size > MAX_SAMPLES) q.pollFirst()
        }
        push(leftEarSamples, leftEar)
        push(rightEarSamples, rightEar)
        push(gazeHSamples, gazeH)
        push(gazeVSamples, gazeV)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val h = height.toFloat()
        val w = width.toFloat()

        // Top half: EAR (range 0..0.5)
        val earHeight = h * 0.5f
        drawSparkline(canvas, leftEarSamples,  0f, 0.5f, 0f,        earHeight, earLeftPaint)
        drawSparkline(canvas, rightEarSamples, 0f, 0.5f, 0f,        earHeight, earRightPaint)
        // Blink threshold line
        val threshY = earHeight - (blinkThreshold / 0.5f) * earHeight
        canvas.drawLine(0f, threshY, w, threshY, threshPaint)

        // Bottom half: gaze angles (range -1.5..1.5)
        val gazeTop = earHeight
        val gazeHeight = h - earHeight
        canvas.drawLine(0f, gazeTop + gazeHeight / 2f, w, gazeTop + gazeHeight / 2f, zeroLinePaint)
        drawSparkline(canvas, gazeHSamples, -1.5f, 1.5f, gazeTop, gazeTop + gazeHeight, gazeHPaint)
        drawSparkline(canvas, gazeVSamples, -1.5f, 1.5f, gazeTop, gazeTop + gazeHeight, gazeVPaint)
    }

    private fun drawSparkline(
        canvas: Canvas,
        data: ArrayDeque<Float>,
        minVal: Float,
        maxVal: Float,
        topY: Float,
        bottomY: Float,
        paint: Paint
    ) {
        if (data.size < 2) return
        val rangeY = (bottomY - topY).coerceAtLeast(1f)
        val rangeV = (maxVal - minVal).coerceAtLeast(1e-6f)
        val step = width.toFloat() / MAX_SAMPLES
        val path = Path()
        var first = true
        data.forEachIndexed { i, v ->
            val x = i * step
            val y = bottomY - ((v - minVal) / rangeV) * rangeY
            if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
        }
        canvas.drawPath(path, paint)
    }
}
