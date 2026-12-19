package com.netra.vpn.vpn.core

import com.netra.vpn.vpn.api.VpnEvent
import com.netra.vpn.vpn.api.VpnEventLevel
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Singleton
class VpnEventLog @Inject constructor() {

    private val _events = MutableStateFlow<List<VpnEvent>>(emptyList())
    val events: StateFlow<List<VpnEvent>> = _events.asStateFlow()

    fun log(level: VpnEventLevel, code: String, message: String) {
        val safeMessage = message.take(MAX_MESSAGE_LENGTH)
        _events.update { current ->
            (listOf(VpnEvent(level = level, code = code, message = safeMessage)) + current).take(MAX_EVENTS)
        }
    }

    fun clear() {
        _events.value = emptyList()
    }

    private companion object {
        const val MAX_EVENTS = 100
        const val MAX_MESSAGE_LENGTH = 300
    }
}
