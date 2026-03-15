package com.sensorlab.m03

import android.content.Context
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult

class FaceMeshAnalyzer(
    private val context: Context,
    private val onResult: (HeadPoseData, BinocularGaze) -> Unit,
    private val onNoFace: () -> Unit,
    private val onError: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private var faceLandmarker: FaceLandmarker? = null
    private val gazeExtractor = GazeExtractor()
    private var imageWidth = 640
    private var imageHeight = 480

    init { setupFaceLandmarker() }

    private fun setupFaceLandmarker() {
        fun buildOptions(delegate: Delegate): FaceLandmarker {
            val base = BaseOptions.builder()
                .setModelAssetPath("face_landmarker.task")
                .setDelegate(delegate)
                .build()
            val opts = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(base)
                .setNumFaces(1)
                .setMinFaceDetectionConfidence(0.5f)
                .setMinFacePresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setOutputFaceBlendshapes(false)
                .setOutputFacialTransformationMatrixes(false)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setResultListener(::onFaceLandmarkerResult)
                .setErrorListener { e -> onError(e.message ?: "Unknown error") }
                .build()
            return FaceLandmarker.createFromOptions(context, opts)
        }
        try {
            faceLandmarker = buildOptions(Delegate.GPU)
        } catch (e: Exception) {
            Log.w("FaceMeshAnalyzer", "GPU delegate failed, using CPU: ${e.message}")
            try {
                faceLandmarker = buildOptions(Delegate.CPU)
            } catch (e2: Exception) {
                onError("Failed to init FaceLandmarker: ${e2.message}")
            }
        }
    }

    override fun analyze(imageProxy: ImageProxy) {
        imageWidth = imageProxy.width
        imageHeight = imageProxy.height
        val bitmap = imageProxy.toBitmap()
        val mpImage = BitmapImageBuilder(bitmap).build()
        faceLandmarker?.detectAsync(mpImage, imageProxy.imageInfo.timestamp)
        imageProxy.close()
    }

    private fun onFaceLandmarkerResult(result: FaceLandmarkerResult, input: com.google.mediapipe.framework.image.MPImage) {
        if (result.faceLandmarks().isEmpty()) {
            onNoFace()
            return
        }
        val landmarks = result.faceLandmarks().first()
        val (R, t) = HeadPoseProcessor.estimatePoseFromLandmarks(landmarks, imageWidth, imageHeight)
        val euler = HeadPoseProcessor.rotationToEuler(R)
        val confidence = landmarks.firstOrNull()?.visibility()?.orElse(0f) ?: 0f

        val headPose = HeadPoseData(R, t, euler, landmarks, confidence, imageWidth, imageHeight)
        val gaze = gazeExtractor.extract(landmarks, imageWidth, imageHeight)
        onResult(headPose, gaze)
    }

    fun getGazeExtractor() = gazeExtractor

    fun close() {
        faceLandmarker?.close()
        faceLandmarker = null
    }
}
