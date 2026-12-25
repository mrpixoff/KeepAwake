package io.github.mrpixoff.keepawake.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.Toast
import androidx.annotation.AttrRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import io.github.mrpixoff.keepawake.AppContainer
import io.github.mrpixoff.keepawake.R
import io.github.mrpixoff.keepawake.core.KeepAwakeState
import io.github.mrpixoff.keepawake.core.Preset
import io.github.mrpixoff.keepawake.core.StopReason
import io.github.mrpixoff.keepawake.databinding.ActivityMainBinding
import io.github.mrpixoff.keepawake.service.KeepAwakeService
import io.github.mrpixoff.keepawake.util.Permissions
import kotlinx.coroutines.delay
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
        binding.presetGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (syncingPresets || !isChecked) return@addOnButtonCheckedListener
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
                launch {
                    AppContainer.controller().state.collect { render(it) }
                }
                launch {
                    // Refresh the countdown and wave progress a few times per second.
                    while (true) {
                        delay(TIMER_TICK_MS)
                        val state = AppContainer.controller().state.value
                        if (state.isActive) renderTimer(state)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) updatePermissionUi()
    }

    override fun onStop() {
        if (::binding.isInitialized) binding.wavyProgress.setActive(false)
        super.onStop()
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
        binding.heroSubtitle.setText(
            when {
                !active -> R.string.hero_subtitle
                state.preset == Preset.INDEFINITE -> R.string.timer_caption_indefinite
                else -> R.string.timer_caption_timed
            }
        )

        binding.timerText.visibility = if (active) View.VISIBLE else View.GONE
        binding.wavyProgress.visibility = if (active) View.VISIBLE else View.GONE
        binding.wavyProgress.setActive(active)
        renderTimer(state)

        // The highlighted preset must match the preset the running mode actually uses.
        if (active) {
            applySelectedPreset(state.preset, persist = false)
        }

        // Idle: filled primary action. Active: a distinct tonal stop action.
        val backgroundAttr = if (active) MaterialR.attr.colorTertiaryContainer else AppCompatR.attr.colorPrimary
        val foregroundAttr = if (active) MaterialR.attr.colorOnTertiaryContainer else MaterialR.attr.colorOnPrimary
        val foreground = ColorStateList.valueOf(themeColor(foregroundAttr))
        binding.toggleButton.backgroundTintList = ColorStateList.valueOf(themeColor(backgroundAttr))
        binding.toggleButton.setTextColor(foreground)
        binding.toggleButton.setIconResource(if (active) R.drawable.ic_stop else R.drawable.ic_power)
        binding.toggleButton.iconTint = foreground
        binding.toggleButton.setText(if (active) R.string.toggle_off else R.string.toggle_on)
    }

    private fun renderTimer(state: KeepAwakeState) {
        if (!state.isActive) {
            binding.timerText.text = ""
            binding.timerText.fontFeatureSettings = null
            binding.wavyProgress.setProgress(0f)
            return
        }

        // Tabular figures keep the countdown from jittering while it is running.
        binding.timerText.fontFeatureSettings = "tnum"
        val controller = AppContainer.controller()
        if (state.preset == Preset.INDEFINITE) {
            binding.timerText.text = getString(R.string.timer_indefinite)
            binding.wavyProgress.setProgress(1f)
            return
        }

        val remaining = (controller.remainingMs() ?: 0L).coerceAtLeast(0L)
        val totalSeconds = (remaining + 999L) / 1_000L
        binding.timerText.text = String.format(
            Locale.US,
            "%02d:%02d",
            totalSeconds / 60L,
            totalSeconds % 60L
        )
        val totalMs = state.preset.durationMs?.coerceAtLeast(1L) ?: 1L
        binding.wavyProgress.setProgress(remaining.toFloat() / totalMs.toFloat())
    }

    private fun updatePermissionUi() {
        val writeGranted = AppContainer.canWriteSettings()
        renderPermissionIcon(binding.writeSettingsCheck, writeGranted)
        binding.buttonWriteSettings.visibility = if (writeGranted) View.GONE else View.VISIBLE

        val notificationsGranted = Permissions.hasNotificationPermission(this)
        renderPermissionIcon(binding.notificationsCheck, notificationsGranted)
        binding.buttonNotifications.visibility = if (notificationsGranted) View.GONE else View.VISIBLE

        binding.permissionsCard.visibility = if (writeGranted && notificationsGranted) {
            View.GONE
        } else {
            View.VISIBLE
        }
    }

    private fun renderPermissionIcon(icon: ImageView, granted: Boolean) {
        icon.setImageResource(if (granted) R.drawable.ic_check else R.drawable.ic_circle_outline)
        icon.imageTintList = ColorStateList.valueOf(
            themeColor(if (granted) AppCompatR.attr.colorPrimary else MaterialR.attr.colorOnSurfaceVariant)
        )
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
        binding.presetGroup.check(targetId)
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
        const val TIMER_TICK_MS = 250L
    }
}
