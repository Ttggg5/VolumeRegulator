package com.volumeregulator

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var controller: VolumeController
    private lateinit var status: TextView
    private lateinit var toggleEnabled: Button
    private lateinit var toggleMode: Button
    private lateinit var calibrate: Button
    private lateinit var calibrateEnd: Button
    private lateinit var volumeValue: TextView
    private lateinit var subStepsValue: TextView
    private lateinit var stepDbValue: TextView

    private val listener: () -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        controller = VolumeController.get(this)

        status = findViewById(R.id.status)
        toggleEnabled = findViewById(R.id.toggle_enabled)
        toggleMode = findViewById(R.id.toggle_mode)

        findViewById<Button>(R.id.open_accessibility).setOnClickListener { openAccessibilitySettings() }
        findViewById<Button>(R.id.open_overlay_settings).setOnClickListener {
            startActivity(Intent(this, OverlaySettingsActivity::class.java))
        }
        findViewById<Button>(R.id.open_app_info).setOnClickListener {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                )
            }
        }
        toggleEnabled.setOnClickListener { controller.enabled = !controller.enabled }
        toggleMode.setOnClickListener {
            controller.effectMode = when (controller.effectMode) {
                GlobalEffects.Mode.GLOBAL -> GlobalEffects.Mode.SESSIONS
                GlobalEffects.Mode.SESSIONS -> GlobalEffects.Mode.GLOBAL
            }
        }
        findViewById<Button>(R.id.test).setOnClickListener { controller.testAttenuation() }
        calibrate = findViewById(R.id.calibrate)
        calibrateEnd = findViewById(R.id.calibrate_end)
        calibrate.setOnClickListener { controller.toggleCompare() }
        calibrateEnd.setOnClickListener {
            controller.endCompare()
            calibrate.requestFocus()
        }

        volumeValue = setupRow(R.id.row_volume, R.string.label_volume,
            onMinus = { controller.step(-1) }, onPlus = { controller.step(1) })
        subStepsValue = setupRow(R.id.row_sub_steps, R.string.label_sub_steps,
            onMinus = { controller.subSteps -= 1 }, onPlus = { controller.subSteps += 1 })
        stepDbValue = setupRow(R.id.row_step_db, R.string.label_step_db,
            onMinus = { controller.stepDb -= 0.5f }, onPlus = { controller.stepDb += 0.5f })
    }

    override fun onResume() {
        super.onResume()
        controller.addListener(listener)
        controller.syncWithSystem()
        render()
    }

    override fun onPause() {
        controller.endCompare()
        controller.removeListener(listener)
        super.onPause()
    }

    private fun setupRow(rowId: Int, labelRes: Int, onMinus: () -> Unit, onPlus: () -> Unit): TextView {
        val row = findViewById<View>(rowId)
        row.findViewById<TextView>(R.id.label).setText(labelRes)
        row.findViewById<Button>(R.id.minus).setOnClickListener { onMinus() }
        row.findViewById<Button>(R.id.plus).setOnClickListener { onPlus() }
        return row.findViewById(R.id.value)
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        runCatching { startActivity(intent) }
            .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    private fun render() {
        val engine = controller.engine
        val out = controller.currentOutput
        val effects = controller.effects

        val serviceEnabled = VolumeKeyService.isEnabled(this)
        // Android 13+ blocks accessibility for sideloaded apps until "restricted settings" is allowed.
        val showRestricted = !serviceEnabled && Build.VERSION.SDK_INT >= 33 &&
            !packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        findViewById<View>(R.id.restricted_hint).visibility = if (showRestricted) View.VISIBLE else View.GONE
        findViewById<View>(R.id.open_app_info).visibility = if (showRestricted) View.VISIBLE else View.GONE

        val lines = mutableListOf<String>()
        lines += getString(
            if (serviceEnabled) R.string.status_accessibility_on
            else R.string.status_accessibility_off
        )
        when (effects.mode) {
            GlobalEffects.Mode.GLOBAL -> lines += if (effects.globalAttached) {
                getString(R.string.status_global_ok)
            } else {
                getString(R.string.status_global_fail, effects.lastError ?: "")
            }
            GlobalEffects.Mode.SESSIONS -> lines += getString(R.string.status_sessions, effects.sessionCount)
        }
        lines += getString(
            R.string.status_output,
            out.systemIndex, engine.maxIndex, out.gainDb,
            engine.stepSizeDb(out.systemIndex.coerceAtLeast(1)),
        )
        val stepIndex = if (controller.compareSide != null) controller.compareIndex
        else out.systemIndex.coerceIn(2, engine.maxIndex.coerceAtLeast(2))
        lines += if (controller.isStepSizeMeasured(stepIndex)) {
            getString(R.string.status_step_measured, engine.stepSizeDb(stepIndex))
        } else {
            getString(
                R.string.status_step_fallback,
                getString(if (controller.isBluetoothOutput()) R.string.output_bluetooth else R.string.output_other),
                controller.stepDb,
            )
        }
        status.text = lines.joinToString("\n")

        val compareDb = engine.stepSizeDb(stepIndex)
        calibrate.text = when (controller.compareSide) {
            null -> getString(R.string.calibrate_start, compareDb)
            VolumeController.CompareSide.LOWER ->
                getString(R.string.calibrate_lower, controller.compareIndex - 1)
            VolumeController.CompareSide.UPPER ->
                getString(R.string.calibrate_upper, controller.compareIndex, compareDb)
        }
        calibrateEnd.visibility = if (controller.compareSide != null) View.VISIBLE else View.GONE

        toggleEnabled.setText(if (controller.enabled) R.string.enabled_on else R.string.enabled_off)
        toggleMode.setText(
            if (controller.effectMode == GlobalEffects.Mode.GLOBAL) R.string.mode_global
            else R.string.mode_sessions
        )
        volumeValue.text = "${controller.level} / ${engine.maxLevel}"
        subStepsValue.text = controller.subSteps.toString()
        stepDbValue.text = String.format(Locale.US, "%.1f", controller.stepDb)
    }
}
