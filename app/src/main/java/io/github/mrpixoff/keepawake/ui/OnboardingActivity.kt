package io.github.mrpixoff.keepawake.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import io.github.mrpixoff.keepawake.AppContainer
import io.github.mrpixoff.keepawake.databinding.ActivityOnboardingBinding
import io.github.mrpixoff.keepawake.util.Permissions

class OnboardingActivity : AppCompatActivity() {
    private lateinit var binding: ActivityOnboardingBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.onboardingToolbar.setNavigationOnClickListener { finish() }
        binding.onboardingWriteSettingsButton.setOnClickListener {
            startActivity(Permissions.writeSettingsIntent(this))
        }
        binding.onboardingNotificationsButton.setOnClickListener { requestNotificationsAccess(REQUEST_NOTIFICATIONS) }
        binding.continueButton.setOnClickListener {
            AppContainer.setOnboardingCompleted(true)
            if (intent.getBooleanExtra(EXTRA_FROM_HELP, false)) {
                finish()
            } else {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionUi()
    }

    private fun updatePermissionUi() {
        val writeGranted = AppContainer.canWriteSettings()
        binding.onboardingWriteCheck.renderPermissionIcon(writeGranted)
        binding.onboardingWriteSettingsButton.visibility = if (writeGranted) View.GONE else View.VISIBLE

        val notificationsGranted = Permissions.hasNotificationPermission(this)
        binding.onboardingNotifyCheck.renderPermissionIcon(notificationsGranted)
        binding.onboardingNotificationsButton.visibility = if (notificationsGranted) View.GONE else View.VISIBLE
    }

    companion object {
        const val EXTRA_FROM_HELP = "from_help"
        private const val REQUEST_NOTIFICATIONS = 2001
    }
}
