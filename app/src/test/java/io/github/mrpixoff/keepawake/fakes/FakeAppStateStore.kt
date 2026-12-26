package io.github.mrpixoff.keepawake.fakes

import io.github.mrpixoff.keepawake.core.KeepAwakeState
import io.github.mrpixoff.keepawake.data.AppStateStore

class FakeAppStateStore : AppStateStore {
    var state: KeepAwakeState = KeepAwakeState.inactive()
    var saveResult: Boolean = true
    var clearResult: Boolean = true

    override fun load(): KeepAwakeState = state

    override fun save(state: KeepAwakeState): Boolean {
        if (!saveResult) return false
        this.state = state
        return true
    }

    override fun clear(): Boolean {
        if (!clearResult) return false
        state = KeepAwakeState.inactive()
        return true
    }
}
