package com.carlospinan.tempest.atari

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.carlospinan.tempest.atari.presentation.nav.TempestNavHost
import com.carlospinan.tempest.atari.presentation.uikit.TempestTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TempestTheme {
                TempestNavHost()
            }
        }
    }
}
