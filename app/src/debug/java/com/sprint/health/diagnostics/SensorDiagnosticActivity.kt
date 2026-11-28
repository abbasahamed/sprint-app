package com.sprint.health.diagnostics

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope

/**
 * Debug-only activity for inspecting real Android hardware step sensors and
 * comparing live telemetry with read-only provider queries.
 * Completely stripped and excluded from release APKs and manifests.
 */
class SensorDiagnosticActivity : ComponentActivity() {

    private lateinit var collector: SensorDiagnosticCollector
    private var userSessionRequested: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val device = AndroidStepSensorDevice(sensorManager)
        // Diagnostics have no coordinator lease. Hardware comparisons remain
        // explicit, but protected provider history must not bypass ownership.
        val providerReader = object : StepProviderReader {
            override suspend fun readTodaySteps(): Long? = null
        }

        collector = SensorDiagnosticCollector(
            sensorDevice = device,
            providerReader = providerReader,
            coroutineScope = lifecycleScope
        )

        setContent {
            SensorDiagnosticScreen(
                collector = collector,
                onStartSession = { handleStartSession() },
                onStopSession = { handleStopSession() },
                onBack = { finish() }
            )
        }
    }

    private fun checkActivityPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun handleStartSession() {
        // A boot-wide hardware counter is also device history. This independent
        // Activity has no coordinator lease, so neither hardware nor provider
        // values may bypass the production ownership boundary.
        userSessionRequested=false
        collector.stopSession("Account-bound diagnostic authorization unavailable")
        android.widget.Toast.makeText(this,"Use the authorized source in Data sources. This diagnostic entry point has no account ownership capability.",android.widget.Toast.LENGTH_LONG).show()
    }

    private fun handleStopSession() {
        userSessionRequested = false
        collector.stopSession("User Stopped")
    }

    override fun onResume() {
        super.onResume()
        val hasPermission = checkActivityPermission()
        collector.updatePermissionStatus(hasPermission)
        if (userSessionRequested && hasPermission) {
            collector.startSession(hasActivityPermission = true)
        }
    }

    override fun onPause() {
        super.onPause()
        collector.onLifecyclePause()
    }

    override fun onDestroy() {
        super.onDestroy()
        collector.close()
    }
}
