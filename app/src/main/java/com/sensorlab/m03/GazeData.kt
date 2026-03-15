package com.sensorlab.m03

data class GazeRay(
    val origin: Vector3,       // eye center in head frame (mm)
    val direction: Vector3,    // unit vector, head frame
    val confidence: Float,     // 0-1
    val isBlinking: Boolean,
    val ear: Float             // Eye Aspect Ratio (for debugging)
)

data class BinocularGaze(
    val left: GazeRay,
    val right: GazeRay,
    val combined: GazeRay      // weighted average, higher weight to less-blinking eye
)

data class EyeIndices(
    val outer: Int,
    val inner: Int,
    val top: Int,
    val bottom: Int,
    val irisCenter: Int,
    val irisTop: Int,
    val irisRight: Int,
    val irisBottom: Int,
    val irisLeft: Int,
    val corners: IntArray
)

enum class EyeSide { LEFT, RIGHT }

val LEFT_EYE_INDICES = EyeIndices(
    outer = 33, inner = 133, top = 159, bottom = 145,
    irisCenter = 468, irisTop = 469, irisRight = 470, irisBottom = 471, irisLeft = 472,
    corners = intArrayOf(33, 133, 159, 145)
)

val RIGHT_EYE_INDICES = EyeIndices(
    outer = 263, inner = 362, top = 386, bottom = 374,
    irisCenter = 473, irisTop = 474, irisRight = 475, irisBottom = 476, irisLeft = 477,
    corners = intArrayOf(263, 362, 386, 374)
)
