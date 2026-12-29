package com.finanzasiglesia

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.finanzasiglesia.data.security.AppPreferences
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.presentation.AppRoot
import com.finanzasiglesia.presentation.theme.FinanzasTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var sessionRepository: SessionRepository

    @Inject
    lateinit var appPreferences: AppPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                appPreferences.screenshotProtection.collect { enabled ->
                    if (enabled) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
        }
        setContent {
            FinanzasTheme {
                AppRoot()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { sessionRepository.checkInactivity() }
    }

    override fun onStop() {
        super.onStop()
        lifecycleScope.launch { sessionRepository.markBackground() }
    }
}
