package com.sensorlab.m03

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Size
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.sensorlab.m03.databinding.ActivityMainBinding
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var recordingManager: RecordingManager
    private var faceMeshAnalyzer: FaceMeshAnalyzer? = null

    private val uiHandler = Handler(Looper.getMainLooper())
    private var frozen = false

    // FPS tracking
    private var frameCount = 0
    private var lastFpsTime = 0L

    // Current scale factor (from SeekBar)
    private var scaleFactor = 0.8f

    @androidx.camera.camera2.interop.ExperimentalCamera2Interop
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        cameraExecutor = Executors.newSingleThreadExecutor()
        recordingManager = RecordingManager(this)

        setupScaleFactorSeekBar()
        setupActionButtons()

        if (hasCameraPermission()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
        }
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    @androidx.camera.camera2.interop.ExperimentalCamera2Interop
    override fun onRequestPermissionsResult(req: Int, perms: Array<out String>, grants: IntArray) {
        super.onRequestPermissionsResult(req, perms, grants)
        if (req == REQUEST_CAMERA && grants.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            binding.tvStatus.text = "Camera permission denied"
        }
    }

    @androidx.camera.camera2.interop.ExperimentalCamera2Interop
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .setTargetResolution(Size(640, 480))
                .build()
                .also { it.setSurfaceProvider(binding.previewView.surfaceProvider) }

            faceMeshAnalyzer = FaceMeshAnalyzer(
                context = this,
                onResult = { headPose, gaze -> handleResult(headPose, gaze) },
                onNoFace = { handleNoFace() },
                onError  = { msg -> uiHandler.post { binding.tvStatus.text = "Error: $msg" } }
            )

            val imageAnalysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(640, 480))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
                .also { it.setAnalyzer(cameraExecutor, faceMeshAnalyzer!!) }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this, widestFrontCamera(), preview, imageAnalysis
                )
                binding.tvStatus.text = "Initializing face detection..."
            } catch (e: Exception) {
                binding.tvStatus.text = "Camera bind failed: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun handleResult(headPose: HeadPoseData, gaze: BinocularGaze) {
        if (frozen) return

        recordingManager.record(headPose, gaze, scaleFactor)

        uiHandler.post {
            binding.overlayView.update(headPose, gaze)
            binding.gazePointView.updateGaze(gaze.combined.direction, gaze.combined.confidence, gaze.combined.isBlinking)
        }

        frameCount++
        val now = System.currentTimeMillis()
        if (now - lastFpsTime >= 500) {
            val fps = frameCount * 1000f / (now - lastFpsTime).coerceAtLeast(1)
            lastFpsTime = now
            frameCount = 0

            val lGaze = gaze.left
            val rGaze = gaze.right

            uiHandler.post {
                binding.tvLeftGaze.text  = "Left:  gH=${"%.2f".format(lGaze.direction.x)}  gV=${"%.2f".format(lGaze.direction.y)}  EAR=${"%.2f".format(lGaze.ear)}"
                binding.tvRightGaze.text = "Right: gH=${"%.2f".format(rGaze.direction.x)}  gV=${"%.2f".format(rGaze.direction.y)}  EAR=${"%.2f".format(rGaze.ear)}"
                val blinkStr = if (gaze.combined.isBlinking) "YES" else "NO"
                binding.tvBlinkConf.text = "Blink: $blinkStr   Confidence: ${"%.2f".format(gaze.combined.confidence)}"
                binding.tvFps.text = "FPS: ${"%.0f".format(fps)}"
                binding.tvStatus.text = ""

                binding.sparklineView.addSample(
                    lGaze.ear, rGaze.ear,
                    lGaze.direction.x, lGaze.direction.y
                )
            }
        }
    }

    private fun handleNoFace() {
        uiHandler.post {
            binding.tvStatus.text = "No face detected"
            binding.overlayView.update(null, null)
        }
    }

    private fun setupScaleFactorSeekBar() {
        // SeekBar range 0..120 mapped to 0.3..1.5 (step 0.01)
        binding.seekScaleFactor.max = 120
        binding.seekScaleFactor.progress = 50  // default 0.8
        updateScaleLabel()

        binding.seekScaleFactor.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                scaleFactor = 0.3f + progress * 0.01f
                faceMeshAnalyzer?.getGazeExtractor()?.scaleRadPerUnit = scaleFactor
                updateScaleLabel()
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })
    }

    private fun updateScaleLabel() {
        binding.tvScaleFactor.text = "Scale factor: ${"%.2f".format(scaleFactor)}"
    }

    private fun setupActionButtons() {
        binding.btnRecord.setOnClickListener {
            if (recordingManager.isRecording.get()) {
                recordingManager.stopRecording()
                binding.btnRecord.text = "▶ Record"
            } else {
                val path = recordingManager.startRecording()
                binding.btnRecord.text = "⏹ Stop"
                Toast.makeText(this, "Recording to:\n$path", Toast.LENGTH_LONG).show()
            }
        }

        binding.btnFreeze.setOnClickListener {
            frozen = !frozen
            binding.btnFreeze.text = if (frozen) "▶ Resume" else "Freeze"
        }

        binding.btnHeatmap.setOnClickListener {
            val enabled = binding.btnHeatmap.isChecked
            binding.gazePointView.setHeatmapEnabled(enabled)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        faceMeshAnalyzer?.close()
        cameraExecutor.shutdown()
        if (recordingManager.isRecording.get()) recordingManager.stopRecording()
    }

    @androidx.camera.camera2.interop.ExperimentalCamera2Interop
    private fun widestFrontCamera(): CameraSelector =
        CameraSelector.Builder()
            .requireLensFacing(CameraSelector.LENS_FACING_FRONT)
            .addCameraFilter { cameras ->
                cameras.minByOrNull { cam ->
                    Camera2CameraInfo.from(cam)
                        .getCameraCharacteristic(
                            CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
                        )?.minOrNull() ?: Float.MAX_VALUE
                }?.let { listOf(it) } ?: cameras
            }
            .build()

    companion object {
        private const val REQUEST_CAMERA = 10
    }
}
