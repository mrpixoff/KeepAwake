package io.github.mrpixoff.keepawake.data

import android.annotation.SuppressLint
import android.content.Context
import io.github.mrpixoff.keepawake.core.Constants
import io.github.mrpixoff.keepawake.core.KeepAwakeState
import io.github.mrpixoff.keepawake.core.Preset

@SuppressLint("ApplySharedPref")
class PrefsAppStateStore(context: Context) : AppStateStore {
    private val prefs = context.applicationContext.getSharedPreferences(
        Constants.PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    override fun load(): KeepAwakeState {
        if (!prefs.getBoolean(Constants.PREF_IS_ACTIVE, false)) return KeepAwakeState.inactive()

        val preset = loadPreset()
        val startedAtMs = prefs.getLong(Constants.PREF_STARTED_AT_MS, -1L)
        val originalTimeoutMs = prefs.getInt(Constants.PREF_ORIGINAL_TIMEOUT_MS, 0)
        if (startedAtMs < 0L || originalTimeoutMs <= 0) return KeepAwakeState.inactive()

        val deadlineMs = prefs.getLong(Constants.PREF_DEADLINE_MS, -1L).takeIf { it > 0L }
        return KeepAwakeState(
            isActive = true,
            preset = preset,
            startedAtMs = startedAtMs,
            deadlineMs = deadlineMs,
            originalTimeoutMs = originalTimeoutMs
        )
    }

    override fun save(state: KeepAwakeState): Boolean {
        // commit() (not apply()) is intentional: losing the original timeout
        // while the system timeout is pinned to Int.MAX_VALUE would make the
        // user's real timeout unrecoverable after process death.
        return prefs.edit()
            .putBoolean(Constants.PREF_IS_ACTIVE, state.isActive)
            .putString(Constants.PREF_PRESET, state.preset.name)
            .putLong(Constants.PREF_STARTED_AT_MS, state.startedAtMs ?: -1L)
            .putLong(Constants.PREF_DEADLINE_MS, state.deadlineMs ?: -1L)
            .putInt(Constants.PREF_ORIGINAL_TIMEOUT_MS, state.originalTimeoutMs ?: 0)
            .commit()
    }

    override fun clear(): Boolean = prefs.edit().clear().commit()

    private fun loadPreset(): Preset {
        return when (val raw = prefs.all[Constants.PREF_PRESET]) {
            is String -> Preset.entries.firstOrNull { it.name == raw } ?: Preset.INDEFINITE
            is Int -> {
                // Migration from builds that stored the enum ordinal.
                val migrated = Preset.entries.getOrNull(raw) ?: Preset.INDEFINITE
                prefs.edit().putString(Constants.PREF_PRESET, migrated.name).commit()
                migrated
            }
            else -> Preset.INDEFINITE
        }
    }
}
