package com.netra.vpn.vpn.core

import android.content.Intent
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges the VPN protocol layer to the Activity-scoped consent launcher.
 * The system VPN consent dialog must be launched from an Activity; the
 * coordinator is UI-agnostic, so it hands the intent to this broker.
 */
@Singleton
class VpnConsentBroker @Inject constructor() {

    private var launcher: ((Intent) -> Unit)? = null
    private var pendingIntent: Intent? = null

    fun attach(launch: (Intent) -> Unit) {
        launcher = launch
        pendingIntent?.let { launch(it) }
        pendingIntent = null
    }

    fun detach() {
        launcher = null
    }

    fun launchConsent(intent: Intent) {
        val current = launcher
        if (current != null) {
            current(intent)
        } else {
            pendingIntent = intent
        }
    }
}
