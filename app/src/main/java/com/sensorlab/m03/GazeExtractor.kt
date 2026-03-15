package com.sensorlab.m03

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import kotlin.math.*

class GazeExtractor {

    var scaleRadPerUnit: Float = 0.8f   // tunable: maps iris offset ratio to gaze angle
    var blinkThreshold: Float = 0.15f   // EAR below this = blink

    fun extract(
        landmarks: List<NormalizedLandmark>,
        imageWidth: Int,
        imageHeight: Int
    ): BinocularGaze {
        if (landmarks.size < 478) {
            val fallback = GazeRay(Vector3.ZERO, Vector3.FORWARD, 0f, true, 0f)
            return BinocularGaze(fallback, fallback, fallback)
        }

        val leftGaze  = extractEyeGaze(landmarks, EyeSide.LEFT,  imageWidth, imageHeight)
        val rightGaze = extractEyeGaze(landmarks, EyeSide.RIGHT, imageWidth, imageHeight)

        val totalConf = leftGaze.confidence + rightGaze.confidence
        val combined = if (totalConf > 0f) {
            val w = leftGaze.confidence / totalConf
            GazeRay(
                origin    = lerp(leftGaze.origin, rightGaze.origin, 0.5f),
                direction = normalize(leftGaze.direction * w + rightGaze.direction * (1f - w)),
                confidence = totalConf / 2f,
                isBlinking = leftGaze.isBlinking && rightGaze.isBlinking,
                ear = (leftGaze.ear + rightGaze.ear) / 2f
            )
        } else {
            leftGaze
        }

        return BinocularGaze(leftGaze, rightGaze, combined)
    }

    private fun extractEyeGaze(
        landmarks: List<NormalizedLandmark>,
        side: EyeSide,
        imageWidth: Int,
        imageHeight: Int
    ): GazeRay {
        val idx = if (side == EyeSide.LEFT) LEFT_EYE_INDICES else RIGHT_EYE_INDICES

        // 1. Eye center in normalized landmark coords
        //    Camera image is 90° rotated: lm.y() = screen X, lm.x() = screen Y
        val eyeCenter = meanPoint(landmarks, idx.corners)
        // eyeCenter.first  = mean lm.x() → screen Y direction
        // eyeCenter.second = mean lm.y() → screen X direction

        // 2. Eye width in screen X pixels (outer→inner span uses lm.y() * imageHeight)
        val eyeWidthPx = kotlin.math.abs(
            landmarks[idx.outer].y() - landmarks[idx.inner].y()
        ) * imageHeight

        // 3. Iris center
        val iris = landmarks[idx.irisCenter]

        // 4. Iris offset, normalized by half eye width
        //    horizontal (screen X): iris.y() vs eyeCenter.second, scaled by imageHeight
        //    vertical   (screen Y): iris.x() vs eyeCenter.first,  scaled by imageWidth
        val halfEye = (eyeWidthPx / 2f).coerceAtLeast(1f)
        val dx = (iris.y() - eyeCenter.second) * imageHeight / halfEye  // horizontal gaze
        val dy = (iris.x() - eyeCenter.first)  * imageWidth  / halfEye  // vertical gaze

        // 5. Blink detection via EAR
        val ear = eyeAspectRatio(landmarks, idx)
        val blinking = ear < blinkThreshold

        // 6. Confidence
        // Iris landmarks don't carry meaningful visibility() in FaceLandmarker —
        // the Optional is typically empty (→ 0). Use 1.0 when eye is open.
        val conf = if (blinking) 0f else 1.0f

        // 7. Gaze ray direction in head frame
        val angleH = dx * scaleRadPerUnit
        val angleV = dy * scaleRadPerUnit
        val dir = normalize(Vector3(
            sin(angleH),
            -sin(angleV),
            cos(angleH) * cos(angleV)
        ))

        // 8. Eye origin in head frame (use 3D coords from landmarks)
        val eyeOriginLm = landmarks[idx.corners[0]]
        val eyeOrigin = Vector3(eyeOriginLm.x(), eyeOriginLm.y(), eyeOriginLm.z())

        return GazeRay(eyeOrigin, dir, conf, blinking, ear)
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private fun eyeAspectRatio(
        landmarks: List<NormalizedLandmark>,
        idx: EyeIndices
    ): Float {
        val v = dist(landmarks[idx.top], landmarks[idx.bottom])
        val h = dist(landmarks[idx.outer], landmarks[idx.inner]).coerceAtLeast(1e-6f)
        return v / h
    }

    private fun meanPoint(
        landmarks: List<NormalizedLandmark>,
        indices: IntArray
    ): Pair<Float, Float> {
        var sumX = 0f; var sumY = 0f
        for (i in indices) { sumX += landmarks[i].x(); sumY += landmarks[i].y() }
        return Pair(sumX / indices.size, sumY / indices.size)
    }

    private fun dist(a: NormalizedLandmark, b: NormalizedLandmark): Float {
        val dx = a.x() - b.x(); val dy = a.y() - b.y()
        return sqrt(dx * dx + dy * dy)
    }
}
