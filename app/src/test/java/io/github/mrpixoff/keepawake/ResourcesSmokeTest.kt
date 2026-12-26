package io.github.mrpixoff.keepawake

import android.content.Context
import android.graphics.Typeface
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import io.github.mrpixoff.keepawake.core.Preset
import io.github.mrpixoff.keepawake.databinding.ActivityMainBinding
import io.github.mrpixoff.keepawake.databinding.ActivityOnboardingBinding
import io.github.mrpixoff.keepawake.domain.KeepAwakeController
import io.github.mrpixoff.keepawake.domain.ScreenTimeoutManager
import io.github.mrpixoff.keepawake.fakes.FakeAppStateStore
import io.github.mrpixoff.keepawake.fakes.FakeClock
import io.github.mrpixoff.keepawake.fakes.FakeNotificationGuard
import io.github.mrpixoff.keepawake.fakes.FakeSystemSettingsGateway
import io.github.mrpixoff.keepawake.fakes.FakeTimerScheduler
import io.github.mrpixoff.keepawake.fakes.FakeWriteSettingsGuard
import io.github.mrpixoff.keepawake.ui.MainActivity
import io.github.mrpixoff.keepawake.ui.WavyProgressView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ResourcesSmokeTest {

    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Shadows.shadowOf(app).setSystemService(
            Context.AUDIO_SERVICE,
            io.mockk.mockk<android.media.AudioManager>(relaxed = true)
        )
        val store = FakeAppStateStore()
        val controller = KeepAwakeController(
            context = app,
            store = store,
            timeoutManager = ScreenTimeoutManager(FakeSystemSettingsGateway(value = 6_000), store),
            timer = FakeTimerScheduler(),
            clock = FakeClock(elapsedRealtimeMs = 1_000L),
            writeSettingsGuard = FakeWriteSettingsGuard(canWrite = true),
            notificationGuard = FakeNotificationGuard(granted = true)
        )
        AppContainer.setControllerForTests(controller)
        AppContainer.setOnboardingCompleted(true)
        AppContainer.setWriteSettingsAllowedForTests(true)
        AppContainer.setSelectedPreset(Preset.INDEFINITE)
    }

    @After
    fun tearDown() {
        AppContainer.setControllerForTests(null)
        AppContainer.setOnboardingCompleted(false)
        AppContainer.setWriteSettingsAllowedForTests(null)
    }

    private fun themedInflater(): LayoutInflater = LayoutInflater.from(
        ContextThemeWrapper(app, R.style.Theme_KeepAwake)
    )

    @Test
    fun app_name_and_tile_icons_are_resolvable() {
        assertEquals("KeepAwake", app.getString(R.string.app_name))
        assertNotNull(app.resources.getDrawable(R.drawable.ic_tile_active, null))
        assertNotNull(app.resources.getDrawable(R.drawable.ic_tile_inactive, null))
        assertNotNull(app.resources.getDrawable(R.drawable.ic_tile_error, null))
        assertNotNull(app.resources.getDrawable(R.drawable.ic_notification_small, null))
    }

    @Test
    fun main_layout_inflates_with_view_binding() {
        val binding = ActivityMainBinding.inflate(themedInflater())

        assertNotNull(binding.root)
        assertNotNull(binding.toggleButton)
        assertNotNull(binding.statusText)
    }

    @Test
    fun main_layout_uses_material3_components() {
        val binding = ActivityMainBinding.inflate(themedInflater())

        assertTrue(binding.toolbar is MaterialToolbar)
        assertTrue(binding.statusCard is MaterialCardView)
        assertTrue(binding.tileCard is MaterialCardView)
        assertTrue(binding.permissionsCard is MaterialCardView)
        assertTrue(binding.toggleButton is MaterialButton)
        assertTrue(binding.helpButton is MaterialButton)
        assertTrue(binding.presetGrid is LinearLayout)
        assertTrue(binding.presetRowTop is LinearLayout)
        assertTrue(binding.presetRowBottom is LinearLayout)
        assertEquals(2, binding.presetRowTop.childCount)
        assertEquals(2, binding.presetRowBottom.childCount)
        val density = app.resources.displayMetrics.density
        val minPresetHeightPx = (56 * density).toInt()
        listOf(binding.radioIndefinite, binding.radio15, binding.radio30, binding.radio60).forEach { button ->
            assertTrue("Preset tiles must be checkable", button.isCheckable)
            assertTrue(
                "Preset tiles need a >= 56dp touch target",
                button.layoutParams.height >= minPresetHeightPx
            )
        }
        assertTrue(binding.wavyProgress is WavyProgressView)
        assertEquals(32f * density, binding.statusCard.radius, 0.5f)
    }

    @Test
    fun onboarding_layout_inflates_with_material3_components() {
        val binding = ActivityOnboardingBinding.inflate(themedInflater())

        assertTrue(binding.onboardingToolbar is MaterialToolbar)
        assertTrue(binding.continueButton is MaterialButton)
        assertTrue(binding.onboardingWriteSettingsButton is MaterialButton)
        assertTrue(binding.onboardingNotificationsButton is MaterialButton)
    }

    @Test
    fun activities_have_no_monospace_text() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val textViews = mutableListOf<TextView>()
        collectTextViews(activity.window.decorView, textViews)

        assertTrue(textViews.isNotEmpty())
        textViews.forEach { textView ->
            assertFalse(
                "Monospace is not part of the Material 3 look: '${textView.text}'",
                isMonospace(textView.typeface)
            )
        }
    }

    @Test
    fun theme_exposes_required_material3_color_roles() {
        val context: Context = ContextThemeWrapper(app, R.style.Theme_KeepAwake)
        val roles = listOf(
            AppCompatR.attr.colorPrimary,
            MaterialR.attr.colorOnPrimary,
            MaterialR.attr.colorSurface,
            MaterialR.attr.colorSurfaceContainer,
            MaterialR.attr.colorOnSurface,
            MaterialR.attr.colorOnSurfaceVariant,
            MaterialR.attr.colorOutlineVariant
        )

        roles.forEach { role ->
            assertTrue("Theme role $role must resolve", MaterialColors.getColor(context, role, 0) != 0)
        }
    }

    private fun isMonospace(typeface: Typeface?): Boolean {
        if (typeface == null) return false
        if (typeface == Typeface.MONOSPACE) return true
        return runCatching {
            val method = Typeface::class.java.getMethod("isMonospace")
            method.invoke(typeface) as Boolean
        }.getOrDefault(false)
    }

    private fun collectTextViews(view: View, out: MutableList<TextView>) {
        if (view is TextView) out.add(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collectTextViews(view.getChildAt(i), out)
        }
    }
}
