package com.facecheck.offline

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.File

class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private var pendingImageUri: Uri? = null
    private var pendingRequestId: String? = null
    private var detectionStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showStatus("FaceCheck is checking the image…")
        handleRequest(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        detectionStarted = false
        handleRequest(intent)
    }

    private fun showStatus(message: String) {
        if (!::statusView.isInitialized) {
            statusView = TextView(this).apply {
                textSize = 17f
                gravity = Gravity.CENTER
                setPadding(28, 28, 28, 28)
            }
            setContentView(statusView)
        }
        statusView.text = message
    }

    private fun handleRequest(request: Intent) {
        if (detectionStarted) return

        pendingRequestId = request.getStringExtra(EXTRA_REQUEST_ID)
        val imageUri = extractImageUri(request)

        if (imageUri == null) {
            finishWithError("No image was supplied. Provide image_path or image_uri.")
            return
        }

        pendingImageUri = imageUri

        if (needsLegacyStoragePermission(imageUri) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
                REQUEST_READ_STORAGE
            )
            return
        }

        runDetection(imageUri)
    }

    private fun extractImageUri(request: Intent): Uri? {
        val path = request.getStringExtra(EXTRA_IMAGE_PATH)?.trim()
        if (!path.isNullOrEmpty()) {
            return when {
                path.startsWith("content://") || path.startsWith("file://") -> Uri.parse(path)
                else -> Uri.fromFile(File(path))
            }
        }

        val uriText = request.getStringExtra(EXTRA_IMAGE_URI)?.trim()
        if (!uriText.isNullOrEmpty()) return Uri.parse(uriText)

        request.data?.let { return it }

        @Suppress("DEPRECATION")
        val streamUri = request.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        return streamUri
    }

    private fun needsLegacyStoragePermission(uri: Uri): Boolean {
        if (uri.scheme != "file") return false
        val path = uri.path ?: return false
        val sharedRoot = Environment.getExternalStorageDirectory().absolutePath
        return path.startsWith(sharedRoot)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQUEST_READ_STORAGE) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted) {
                pendingImageUri?.let { runDetection(it) }
                    ?: finishWithError("The image path was lost while requesting permission.")
            } else {
                finishWithError("Storage permission was denied. Grant access or pass a readable content URI.")
            }
        }
    }

    private fun runDetection(uri: Uri) {
        if (detectionStarted) return
        detectionStarted = true
        showStatus("Checking for faces…")

        val image = try {
            InputImage.fromFilePath(this, uri)
        } catch (error: Exception) {
            finishWithError(error.message ?: "Could not open the image.")
            return
        }

        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .build()

        val detector = FaceDetection.getClient(options)
        detector.process(image)
            .addOnSuccessListener { faces ->
                val count = faces.size
                val detected = count > 0
                sendResult(
                    faceDetected = detected,
                    faceCount = count,
                    error = ""
                )
                showStatus(if (detected) "Face detected." else "No face detected.")
                detector.close()
                finish()
            }
            .addOnFailureListener { error ->
                detector.close()
                finishWithError(error.localizedMessage ?: "Face detection failed.")
            }
    }

    private fun finishWithError(message: String) {
        sendResult(
            faceDetected = false,
            faceCount = 0,
            error = message
        )
        showStatus("FaceCheck error: $message")
        window.decorView.postDelayed({ finish() }, 500)
    }

    private fun sendResult(faceDetected: Boolean, faceCount: Int, error: String) {
        val resultIntent = Intent(ACTION_RESULT).apply {
            // MacroDroid receives the result broadcast. No network connection is used.
            setPackage(MACRODROID_PACKAGE)
            putExtra(EXTRA_FACE_DETECTED, faceDetected)
            putExtra(EXTRA_FACE_COUNT, faceCount)
            putExtra(EXTRA_RESULT, if (faceDetected) "TRUE" else "FALSE")
            putExtra(EXTRA_ERROR, error)
            putExtra(EXTRA_REQUEST_ID, pendingRequestId ?: "")
        }
        sendBroadcast(resultIntent)
    }

    companion object {
        const val ACTION_DETECT = "com.facecheck.offline.DETECT"
        const val ACTION_RESULT = "com.facecheck.offline.RESULT"

        const val EXTRA_IMAGE_PATH = "image_path"
        const val EXTRA_IMAGE_URI = "image_uri"
        const val EXTRA_REQUEST_ID = "request_id"

        const val EXTRA_FACE_DETECTED = "face_detected"
        const val EXTRA_FACE_COUNT = "face_count"
        const val EXTRA_RESULT = "result"
        const val EXTRA_ERROR = "error"

        private const val MACRODROID_PACKAGE = "com.arlosoft.macrodroid"
        private const val REQUEST_READ_STORAGE = 701
    }
}
