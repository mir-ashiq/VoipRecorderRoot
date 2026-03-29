package com.voiprecorderroot

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.voiprecorderroot.consent.ConsentManager
import com.voiprecorderroot.capture.MediaProjectionController
import com.voiprecorderroot.service.RecordingService
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var projectionController: MediaProjectionController
    private lateinit var consentManager: ConsentManager
    private var currentSessionId: String = ""

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val serviceIntent = Intent(this, RecordingService::class.java).apply {
                    action = RecordingService.ACTION_START
                    putExtra(RecordingService.EXTRA_PROJECTION_RESULT_CODE, result.resultCode)
                    putExtra(RecordingService.EXTRA_PROJECTION_DATA, result.data)
                }
                ContextCompat.startForegroundService(this, serviceIntent)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        projectionController = MediaProjectionController(this)
        consentManager = ConsentManager(this)
        requestRuntimePermissions()
        currentSessionId = UUID.randomUUID().toString()

        val status = TextView(this).apply {
            text = "Recorder ready. Consent + projection grant is required each session."
            textSize = 16f
        }

        val consentCheckbox = CheckBox(this).apply {
            text = "I confirm all participants consent to recording."
        }

        val startButton = Button(this).apply {
            text = "Start Recorder Service"
            setOnClickListener {
                if (!consentCheckbox.isChecked) {
                    status.text = "Consent is required before recording."
                    return@setOnClickListener
                }

                consentManager.markAcknowledgedForSession(currentSessionId)
                projectionLauncher.launch(projectionController.createCaptureIntent())
            }
        }

        val stopButton = Button(this).apply {
            text = "Stop Recorder Service"
            setOnClickListener {
                val serviceIntent = Intent(this@MainActivity, RecordingService::class.java).apply {
                    action = RecordingService.ACTION_STOP
                }
                startService(serviceIntent)
                currentSessionId = UUID.randomUUID().toString()
                consentCheckbox.isChecked = false
            }
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
            addView(status)
            addView(consentCheckbox)
            addView(startButton)
            addView(stopButton)
        }

        setContentView(layout)
    }

    private fun requestRuntimePermissions() {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val needed = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), REQUEST_PERMISSIONS)
        }
    }

    companion object {
        private const val REQUEST_PERMISSIONS = 10
    }
}
