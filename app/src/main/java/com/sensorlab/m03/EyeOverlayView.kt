package com.sensorlab.m03

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import kotlin.math.sqrt

class EyeOverlayView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var headPose: HeadPoseData? = null
    private var gazeData: BinocularGaze? = null
    var mirrorMode: Boolean = false

    private val irisArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#FF8800")
    }
    private val irisCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.CYAN
    }
    private val eyeBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#44FFFF")
    }
    private val gazePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
        color = Color.GREEN
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun update(headPose: HeadPoseData?, gaze: BinocularGaze?) {
        this.headPose = headPose
        this.gazeData = gaze
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val data = headPose ?: return
        val gaze = gazeData ?: return
        val landmarks = data.landmarks
        if (landmarks.size < 478) return

        val imgW = data.imageWidth.toFloat()
        val imgH = data.imageHeight.toFloat()
        val vw = width.toFloat()
        val vh = height.toFloat()

        // Camera sensor is landscape; image is 90° rotated relative to screen.
        // FILL_CENTER: swap imgW/imgH for scale calculation.
        val scale = maxOf(vw / imgH, vh / imgW)
        val dispW = imgH * scale
        val dispH = imgW * scale
        val offX = (vw - dispW) * 0.5f
        val offY = (vh - dispH) * 0.5f

        // lm.y() → screen X,  lm.x() → screen Y  (90° rotation correction, same as m02)
        val mx: (NormalizedLandmark) -> Float = if (mirrorMode)
            { lm -> lm.y() * dispW + offX }
        else
            { lm -> (1f - lm.y()) * dispW + offX }
        val my: (NormalizedLandmark) -> Float = { lm -> (1f - lm.x()) * dispH + offY }

        drawEye(canvas, landmarks, LEFT_EYE_INDICES,  mx, my, gaze.left)
        drawEye(canvas, landmarks, RIGHT_EYE_INDICES, mx, my, gaze.right)
    }

    private fun drawEye(
        canvas: Canvas,
        landmarks: List<NormalizedLandmark>,
        idx: EyeIndices,
        mx: (NormalizedLandmark) -> Float,
        my: (NormalizedLandmark) -> Float,
        gazeRay: GazeRay
    ) {
        val cornerLms = idx.corners.map { landmarks[it] }
        val minX = cornerLms.minOf { mx(it) }
        val maxX = cornerLms.maxOf { mx(it) }
        val minY = cornerLms.minOf { my(it) }
        val maxY = cornerLms.maxOf { my(it) }
        val padX = (maxX - minX) * 0.3f
        val padY = (maxY - minY) * 0.8f
        canvas.drawRect(minX - padX, minY - padY, maxX + padX, maxY + padY, eyeBoxPaint)

        val centerX = (minX + maxX) / 2f
        val centerY = (minY + maxY) / 2f
        dotPaint.color = Color.YELLOW
        canvas.drawCircle(centerX, centerY, 4f, dotPaint)

        // Iris circle
        val irisCenter = landmarks[idx.irisCenter]
        val irisCx = mx(irisCenter)
        val irisCy = my(irisCenter)
        val irisEdge = landmarks[idx.irisRight]
        val irisRadius = sqrt(
            (mx(irisEdge) - irisCx).let { it * it } +
            (my(irisEdge) - irisCy).let { it * it }
        ).coerceAtLeast(4f)
        canvas.drawCircle(irisCx, irisCy, irisRadius, irisCirclePaint)

        dotPaint.color = Color.CYAN
        canvas.drawCircle(irisCx, irisCy, 5f, dotPaint)

        // Iris offset arrow
        canvas.drawLine(centerX, centerY, irisCx, irisCy, irisArrowPaint)

        // Gaze direction line
        if (!gazeRay.isBlinking && gazeRay.confidence > 0f) {
            val lineLen = 60f
            val gz = gazeRay.direction.z.coerceAtLeast(0.1f)
            val endX = centerX + (gazeRay.direction.x / gz) * lineLen
            val endY = centerY + (gazeRay.direction.y / gz) * lineLen
            canvas.drawLine(centerX, centerY, endX, endY, gazePaint)
        }
    }
}
