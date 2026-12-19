package com.netra.vpn

import android.content.ActivityNotFoundException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.netra.vpn.vpn.core.VpnConsentBroker
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var consentBroker: VpnConsentBroker

    private val consentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        // The OS owns the consent dialog; VpnCoordinator polls system VPN state.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NetraApp() }
    }

    override fun onStart() {
        super.onStart()
        consentBroker.attach { intent ->
            try {
                consentLauncher.launch(intent)
            } catch (_: ActivityNotFoundException) {
                // Consent UI is unavailable on this device.
            }
        }
    }

    override fun onStop() {
        consentBroker.detach()
        super.onStop()
    }
}
