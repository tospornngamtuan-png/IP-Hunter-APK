package com.netpulse.lan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netpulse.lan.ui.NetPulseSplash
import com.netpulse.lan.ui.NetPulseScreen
import com.netpulse.lan.ui.NetPulseViewModel
import com.netpulse.lan.ui.theme.NetPulseTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NetPulseTheme {
                var showSplash by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    delay(SPLASH_DURATION_MS)
                    showSplash = false
                }
                if (showSplash) {
                    NetPulseSplash()
                } else {
                    val viewModel: NetPulseViewModel = viewModel()
                    NetPulseScreen(viewModel)
                }
            }
        }
    }

    private companion object {
        const val SPLASH_DURATION_MS = 1400L
    }
}
