package com.sensorlab.m03

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin

class GazePointView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var dotX = 0.5f  // 0..1 normalized in this view
    private var dotY = 0.5f
    private var confidence = 0f
    private var isBlinking = false

    // Heatmap accumulation (grid 20x20)
    private val GRID = 20
    private val heatmap = Array(GRID) { IntArray(GRID) }
    private var heatmapEnabled = false
    private var maxHeat = 1

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#444466")
    }
    private val heatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 20f
        color = Color.parseColor("#888899")
        textAlign = Paint.Align.CENTER
    }

    fun updateGaze(gazeDir: Vector3, confidence: Float, isBlinking: Boolean) {
        this.confidence = confidence
        this.isBlinking = isBlinking
        if (!isBlinking && confidence > 0.3f) {
            // Simple 2D projection: map gaze X,Y component to screen coords
            // gaze_x ∈ [-1,1] → screen x, gaze_y ∈ [-1,1] → screen y
            val gz = gazeDir.z.coerceAtLeast(0.1f)
            val projX = (gazeDir.x / gz).coerceIn(-1f, 1f)
            val projY = (gazeDir.y / gz).coerceIn(-1f, 1f)
            dotX = (projX * 0.4f + 0.5f).coerceIn(0.05f, 0.95f)
            dotY = (projY * 0.4f + 0.5f).coerceIn(0.05f, 0.95f)

            if (heatmapEnabled) {
                val gx = (dotX * GRID).toInt().coerceIn(0, GRID - 1)
                val gy = (dotY * GRID).toInt().coerceIn(0, GRID - 1)
                heatmap[gy][gx]++
                if (heatmap[gy][gx] > maxHeat) maxHeat = heatmap[gy][gx]
            }
        }
        invalidate()
    }

    fun setHeatmapEnabled(enabled: Boolean) {
        heatmapEnabled = enabled
        if (!enabled) {
            for (row in heatmap) row.fill(0)
            maxHeat = 1
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()

        // Background
        canvas.drawColor(Color.parseColor("#1A1A2E"))
        canvas.drawRect(0f, 0f, w, h, borderPaint)

        // Corner markers
        borderPaint.color = Color.parseColor("#333355")
        val markSize = 12f
        canvas.drawLine(0f, 0f, markSize, 0f, borderPaint)
        canvas.drawLine(0f, 0f, 0f, markSize, borderPaint)
        canvas.drawLine(w - markSize, 0f, w, 0f, borderPaint)
        canvas.drawLine(w, 0f, w, markSize, borderPaint)
        canvas.drawLine(0f, h - markSize, 0f, h, borderPaint)
        canvas.drawLine(0f, h, markSize, h, borderPaint)
        canvas.drawLine(w - markSize, h, w, h, borderPaint)
        canvas.drawLine(w, h - markSize, w, h, borderPaint)
        borderPaint.color = Color.parseColor("#444466")

        // Heatmap
        if (heatmapEnabled) {
            val cellW = w / GRID
            val cellH = h / GRID
            for (gy in 0 until GRID) {
                for (gx in 0 until GRID) {
                    val v = heatmap[gy][gx]
                    if (v > 0) {
                        val alpha = (v.toFloat() / maxHeat * 180).toInt().coerceIn(0, 255)
                        heatPaint.color = Color.argb(alpha, 255, 100, 0)
                        canvas.drawRect(
                            gx * cellW, gy * cellH,
                            (gx + 1) * cellW, (gy + 1) * cellH,
                            heatPaint
                        )
                    }
                }
            }
        }

        // Center crosshair
        borderPaint.color = Color.parseColor("#222244")
        canvas.drawLine(w / 2f, 0f, w / 2f, h, borderPaint)
        canvas.drawLine(0f, h / 2f, w, h / 2f, borderPaint)
        borderPaint.color = Color.parseColor("#444466")

        // Gaze dot
        val px = dotX * w
        val py = dotY * h
        if (isBlinking || confidence <= 0f) {
            dotPaint.color = Color.parseColor("#444444")
            canvas.drawCircle(px, py, 8f, dotPaint)
        } else {
            val alpha = (confidence * 255).toInt().coerceIn(100, 255)
            dotPaint.color = Color.argb(alpha, 0, 255, 150)
            canvas.drawCircle(px, py, 12f, dotPaint)
            dotPaint.color = Color.WHITE
            canvas.drawCircle(px, py, 4f, dotPaint)
        }

        // Label
        if (isBlinking) {
            canvas.drawText("BLINK", w / 2f, h - 8f, labelPaint)
        }
    }
}
