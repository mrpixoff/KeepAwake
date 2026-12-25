package io.github.mrpixoff.keepawake.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.annotation.AttrRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.R as MaterialR
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import io.github.mrpixoff.keepawake.AppContainer
import io.github.mrpixoff.keepawake.R
import io.github.mrpixoff.keepawake.core.KeepAwakeState
import io.github.mrpixoff.keepawake.core.Preset
import io.github.mrpixoff.keepawake.core.StopReason
import io.github.mrpixoff.keepawake.databinding.ActivityMainBinding
import io.github.mrpixoff.keepawake.service.KeepAwakeService
import io.github.mrpixoff.keepawake.util.Permissions
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private var syncingPresets = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AppContainer.isOnboardingCompleted() && isLauncherIntent(intent)) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySelectedPreset(AppContainer.selectedPreset(), persist = false)
        binding.presetChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            if (syncingPresets) return@setOnCheckedStateChangeListener
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            applySelectedPreset(presetFor(checkedId), persist = true)
        }

        binding.toggleButton.setOnClickListener { toggle() }
        binding.buttonWriteSettings.setOnClickListener {
            startActivity(Permissions.writeSettingsIntent(this))
        }
        binding.buttonNotifications.setOnClickListener { requestNotificationsPermission() }
        binding.helpButton.setOnClickListener {
            startActivity(
                Intent(this, OnboardingActivity::class.java)
                    .putExtra(OnboardingActivity.EXTRA_FROM_HELP, true)
            )
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AppContainer.controller().state.collect { render(it) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) updatePermissionUi()
    }

    private fun toggle() {
        val controller = AppContainer.controller()
        if (controller.state.value.isActive) {
            val stopped = controller.stop(StopReason.USER)
            KeepAwakeService.stop(this)
            if (stopped.isFailure) {
                Toast.makeText(this, R.string.error_stop_failed, Toast.LENGTH_LONG).show()
            }
            return
        }
        if (!AppContainer.canWriteSettings()) {
            startActivity(Permissions.writeSettingsIntent(this))
            return
        }
        val preset = AppContainer.selectedPreset()
        if (controller.start(preset).isFailure) {
            Toast.makeText(this, R.string.error_start_failed, Toast.LENGTH_LONG).show()
            return
        }
        if (KeepAwakeService.start(this, preset).isFailure) {
            controller.stop(StopReason.ERROR)
            Toast.makeText(this, R.string.error_start_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun render(state: KeepAwakeState) {
        val active = state.isActive
        binding.statusText.setText(if (active) R.string.status_active else R.string.status_idle)
        binding.heroStateLabel.setText(if (active) R.string.hero_state_active else R.string.hero_state_idle)
        binding.heroSubtitle.setText(if (active) R.string.hero_subtitle_active else R.string.hero_subtitle)
        binding.heroStateLabel.setTextColor(
            themeColor(if (active) MaterialR.attr.colorPrimary else MaterialR.attr.colorOnSurfaceVariant)
        )

        binding.timerText.text = timerLabel(state)
        // Tabular figures keep the countdown from jittering while it is running.
        binding.timerText.fontFeatureSettings = if (active) "tnum" else null
        binding.timerLabel.visibility = if (active && state.preset != Preset.INDEFINITE) {
            View.VISIBLE
        } else {
            View.GONE
        }

        // The highlighted preset must match the preset the running mode actually uses.
        if (active) {
            applySelectedPreset(state.preset, persist = false)
        }

        // Idle: filled primary action. Active: calm tonal stop action.
        if (active) {
            binding.toggleButton.backgroundTintList =
                ColorStateList.valueOf(themeColor(MaterialR.attr.colorSecondaryContainer))
            binding.toggleButton.setTextColor(
                ColorStateList.valueOf(themeColor(MaterialR.attr.colorOnSecondaryContainer))
            )
        } else {
            binding.toggleButton.backgroundTintList =
                ColorStateList.valueOf(themeColor(MaterialR.attr.colorPrimary))
            binding.toggleButton.setTextColor(
                ColorStateList.valueOf(themeColor(MaterialR.attr.colorOnPrimary))
            )
        }
        binding.toggleButton.setText(if (active) R.string.toggle_off else R.string.toggle_on)
    }

    private fun timerLabel(state: KeepAwakeState): String {
        if (!state.isActive) return getString(R.string.timer_idle)
        if (state.preset == Preset.INDEFINITE) return getString(R.string.timer_indefinite)
        val remaining = (AppContainer.controller().remainingMs() ?: 0L).coerceAtLeast(0L)
        val totalSeconds = (remaining + 999L) / 1_000L
        return String.format(
            Locale.US,
            "%02d:%02d",
            totalSeconds / 60L,
            totalSeconds % 60L
        )
    }

    private fun updatePermissionUi() {
        val writeGranted = AppContainer.canWriteSettings()
        binding.writeSettingsCheck.visibility = if (writeGranted) View.VISIBLE else View.INVISIBLE
        binding.buttonWriteSettings.visibility = if (writeGranted) View.GONE else View.VISIBLE

        val notificationsGranted = Permissions.hasNotificationPermission(this)
        binding.notificationsCheck.visibility = if (notificationsGranted) View.VISIBLE else View.INVISIBLE
        binding.buttonNotifications.visibility = if (notificationsGranted) View.GONE else View.VISIBLE

        binding.permissionsCard.visibility = if (writeGranted && notificationsGranted) {
            View.GONE
        } else {
            View.VISIBLE
        }
    }

    private fun requestNotificationsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        } else {
            startActivity(Permissions.appDetailsIntent(this))
        }
    }

    private fun applySelectedPreset(preset: Preset, persist: Boolean) {
        syncingPresets = true
        val targetId = when (preset) {
            Preset.INDEFINITE -> R.id.radioIndefinite
            Preset.MIN_15 -> R.id.radio15
            Preset.MIN_30 -> R.id.radio30
            Preset.HOUR_1 -> R.id.radio60
        }
        val target = binding.presetChipGroup.findViewById<Chip>(targetId)
        if (!target.isChecked) target.isChecked = true
        listOf(binding.radioIndefinite, binding.radio15, binding.radio30, binding.radio60).forEach { chip ->
            if (chip.id != targetId && chip.isChecked) chip.isChecked = false
        }
        syncingPresets = false
        if (persist) AppContainer.setSelectedPreset(preset)
    }

    private fun presetFor(checkedId: Int): Preset = when (checkedId) {
        R.id.radio15 -> Preset.MIN_15
        R.id.radio30 -> Preset.MIN_30
        R.id.radio60 -> Preset.HOUR_1
        else -> Preset.INDEFINITE
    }

    private fun themeColor(@AttrRes attr: Int): Int =
        MaterialColors.getColor(this, attr, Color.BLACK)

    private fun isLauncherIntent(intent: Intent?): Boolean =
        intent?.action == Intent.ACTION_MAIN && intent.categories?.contains(Intent.CATEGORY_LAUNCHER) == true

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1001
    }
}
