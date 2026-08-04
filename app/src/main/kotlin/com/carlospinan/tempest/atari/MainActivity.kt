package com.carlospinan.tempest.atari

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.carlospinan.tempest.atari.presentation.nav.TempestNavHost
import com.carlospinan.tempest.atari.presentation.uikit.TempestTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Both bars are forced to the *dark* style, meaning light icons.
        //
        // The no-argument enableEdgeToEdge() uses SystemBarStyle.auto, which picks icon colour from
        // the system's light/dark setting. This app is deliberately single-theme dark (see
        // TempestTheme) and draws a near-black background whatever the system is doing, so on a
        // phone in light mode the bars were choosing dark icons and rendering them invisibly
        // against black. "auto" is only correct for an app that actually follows the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            TempestTheme {
                TempestNavHost()
            }
        }
    }
}
