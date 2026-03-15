package com.sensorlab.m03

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.util.concurrent.atomic.AtomicBoolean

class RecordingManager(private val context: Context) {

    private var writer: BufferedWriter? = null
    val isRecording = AtomicBoolean(false)

    fun startRecording(): String {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val file = File(dir, "m03_recording_${System.currentTimeMillis()}.ndjson")
        writer = BufferedWriter(FileWriter(file))
        isRecording.set(true)
        return file.absolutePath
    }

    fun stopRecording() {
        isRecording.set(false)
        writer?.flush()
        writer?.close()
        writer = null
    }

    fun record(headPose: HeadPoseData, gaze: BinocularGaze, scaleFactor: Float) {
        if (!isRecording.get()) return
        try {
            val obj = JSONObject().apply {
                put("ts", System.currentTimeMillis())
                put("module", "M03")

                // Iris centers (3D normalized)
                val lIris = headPose.landmarks[LEFT_EYE_INDICES.irisCenter]
                val rIris = headPose.landmarks[RIGHT_EYE_INDICES.irisCenter]
                put("left_iris_center", JSONArray(listOf(lIris.x(), lIris.y(), lIris.z())))
                put("right_iris_center", JSONArray(listOf(rIris.x(), rIris.y(), rIris.z())))

                // Eye centers (2D)
                val lEyeCorners = LEFT_EYE_INDICES.corners.map { headPose.landmarks[it] }
                val rEyeCorners = RIGHT_EYE_INDICES.corners.map { headPose.landmarks[it] }
                put("left_eye_center", JSONArray(listOf(
                    lEyeCorners.map { it.x() }.average(),
                    lEyeCorners.map { it.y() }.average()
                )))
                put("right_eye_center", JSONArray(listOf(
                    rEyeCorners.map { it.x() }.average(),
                    rEyeCorners.map { it.y() }.average()
                )))

                // Gaze directions
                put("left_gaze_dir",  JSONArray(gaze.left.direction.toFloatArray().map { it }))
                put("right_gaze_dir", JSONArray(gaze.right.direction.toFloatArray().map { it }))
                put("combined_gaze_dir", JSONArray(gaze.combined.direction.toFloatArray().map { it }))

                // EAR values
                put("left_EAR",   gaze.left.ear)
                put("right_EAR",  gaze.right.ear)
                put("is_blinking", gaze.combined.isBlinking)
                put("gaze_confidence", gaze.combined.confidence)
                put("iris_scale_factor", scaleFactor)
            }
            writer?.write(obj.toString())
            writer?.newLine()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
