package com.sensorlab.m03

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import kotlin.math.*

object HeadPoseProcessor {

    data class CameraIntrinsics(val fx: Float, val fy: Float, val cx: Float, val cy: Float)

    fun approximateIntrinsics(width: Int, height: Int): CameraIntrinsics {
        val fx = (width / (2.0 * tan(Math.toRadians(30.0)))).toFloat()
        return CameraIntrinsics(fx, fx, width / 2f, height / 2f)
    }

    fun rotationToEuler(R: FloatArray): Triple<Float, Float, Float> {
        val sy = sqrt((R[0] * R[0] + R[3] * R[3]).toDouble())
        val singular = sy < 1e-6
        val pitch: Double
        val yaw: Double
        val roll: Double
        if (!singular) {
            pitch = atan2(R[7].toDouble(), R[8].toDouble())
            yaw   = atan2(-R[6].toDouble(), sy)
            roll  = atan2(R[3].toDouble(), R[0].toDouble())
        } else {
            pitch = atan2(-R[5].toDouble(), R[4].toDouble())
            yaw   = atan2(-R[6].toDouble(), sy)
            roll  = 0.0
        }
        return Triple(
            Math.toDegrees(pitch).toFloat(),
            Math.toDegrees(yaw).toFloat(),
            Math.toDegrees(roll).toFloat()
        )
    }

    fun estimatePoseFromLandmarks(
        landmarks: List<NormalizedLandmark>,
        imageWidth: Int,
        imageHeight: Int
    ): Pair<FloatArray, FloatArray> {
        val identity = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        if (landmarks.size < 478) return Pair(identity, floatArrayOf(0f, 0f, 500f))

        val intrinsics = approximateIntrinsics(imageWidth, imageHeight)

        val lEye  = landmarks[33]
        val rEye  = landmarks[263]
        val nose  = landmarks[1]
        val chin  = landmarks[152]

        var rx = rEye.x() - lEye.x()
        var ry = rEye.y() - lEye.y()
        var rz = rEye.z() - lEye.z()
        val rLen = sqrt((rx*rx + ry*ry + rz*rz).toDouble()).toFloat().coerceAtLeast(1e-6f)
        rx /= rLen; ry /= rLen; rz /= rLen

        val eyeMidX = (lEye.x() + rEye.x()) * 0.5f
        val eyeMidY = (lEye.y() + rEye.y()) * 0.5f
        val eyeMidZ = (lEye.z() + rEye.z()) * 0.5f
        var ux = eyeMidX - chin.x()
        var uy = eyeMidY - chin.y()
        var uz = eyeMidZ - chin.z()
        val uLen = sqrt((ux*ux + uy*uy + uz*uz).toDouble()).toFloat().coerceAtLeast(1e-6f)
        ux /= uLen; uy /= uLen; uz /= uLen

        var fx = ry*uz - rz*uy
        var fy = rz*ux - rx*uz
        var fz = rx*uy - ry*ux
        val fLen = sqrt((fx*fx + fy*fy + fz*fz).toDouble()).toFloat().coerceAtLeast(1e-6f)
        fx /= fLen; fy /= fLen; fz /= fLen

        ux = fy*rz - fz*ry; uy = fz*rx - fx*rz; uz = fx*ry - fy*rx

        val R = floatArrayOf(rx, ry, rz, ux, uy, uz, fx, fy, fz)

        val eyeSpanPx = sqrt(
            ((rEye.x() - lEye.x()) * imageWidth).let { it * it } +
            ((rEye.y() - lEye.y()) * imageHeight).let { it * it }.toDouble()
        ).toFloat().coerceAtLeast(1f)
        val INTER_OCULAR_MM = 63f
        val tz = intrinsics.fx * INTER_OCULAR_MM / eyeSpanPx

        val tx = (nose.x() * imageWidth  - intrinsics.cx) * tz / intrinsics.fx
        val ty = (nose.y() * imageHeight - intrinsics.cy) * tz / intrinsics.fy
        val t = floatArrayOf(tx, ty, tz)

        return Pair(R, t)
    }
}
