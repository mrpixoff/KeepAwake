package io.github.mrpixoff.keepawake.fakes

import io.github.mrpixoff.keepawake.data.SystemSettingsGateway

class FakeSystemSettingsGateway(var value: Int = 600_000) : SystemSettingsGateway {
    val setCalls = mutableListOf<Int>()
    var getCalls: Int = 0
        private set
    var failNextSet: Boolean = false

    /** Simulates firmware that clamps values above this limit. */
    var maxAllowedValue: Int? = null

    /** Optional hook invoked after a successful write to the system setting. */
    var onSet: ((Int) -> Unit)? = null

    override fun getTimeoutMs(): Int {
        getCalls++
        return value
    }

    override fun setTimeoutMs(value: Int): Boolean {
        if (failNextSet) {
            failNextSet = false
            return false
        }
        setCalls.add(value)
        val limit = maxAllowedValue
        this.value = if (limit != null && value > limit) limit else value
        onSet?.invoke(value)
        return true
    }
}
