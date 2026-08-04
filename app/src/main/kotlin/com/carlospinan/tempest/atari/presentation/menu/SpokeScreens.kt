package com.carlospinan.tempest.atari.presentation.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlospinan.tempest.atari.data.datastore.HighScoreDataStoreImpl
import com.carlospinan.tempest.atari.presentation.uikit.ScreenBody
import com.carlospinan.tempest.atari.presentation.uikit.ScreenLabel
import com.carlospinan.tempest.atari.presentation.uikit.ScreenScaffold
import com.carlospinan.tempest.atari.presentation.uikit.TempestColors

/**
 * The five read-only menu spokes. None of them own a ViewModel: each is a projection of either
 * DataStore (High Scores) or static domain facts (Codex, How to Play, Credits), so
 * `collectAsState` plus a `remember`ed repository is genuinely the whole story. Settings is the
 * one that would earn a ViewModel once its toggles actually persist -- see its note below.
 */

@Composable
fun HighScoresScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { HighScoreDataStoreImpl(context.applicationContext) }
    val highScore by repository.highScore.collectAsState(initial = 0)
    val initials by repository.highScoreInitials.collectAsState(initial = "")

    ScreenScaffold(title = "HIGH SCORES", onBack = onBack) {
        ScreenLabel("BEST THIS DEVICE")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = if (initials.isBlank()) "---" else initials,
                style = TextStyle(
                    color = TempestColors.Ink,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 18.sp,
                    letterSpacing = 6.sp,
                ),
            )
            BasicText(
                text = "%,d".format(highScore),
                style = TextStyle(
                    color = TempestColors.Cyan,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                ),
            )
        }
        Spacer(Modifier.height(6.dp))
        ScreenBody(
            "Only a single best score is persisted today (spec.md §15's schema stores one score " +
                "and one set of initials). A full top-ten table is a DataStore schema change, not " +
                "a UI one -- this screen is already shaped to grow into it."
        )
    }
}

@Composable
fun HowToPlayScreen(onBack: () -> Unit) {
    ScreenScaffold(title = "HOW TO PLAY", onBack = onBack) {
        ControlRow("SPIN", TempestColors.Cyan, "Hold the stick left or right. Your claw keeps riding the rim while it's held -- it's a spinner, not a drag.")
        ControlRow("FIRE", TempestColors.Green, "Hold to shoot down the lane you're sitting on. Shots travel away from you, into the tube.")
        ControlRow("ZAP", TempestColors.Magenta, "Two charges per level. The first clears the whole field; the second kills one enemy. They recharge on every warp.")
        Spacer(Modifier.height(8.dp))
        ScreenLabel("CLEARING A LEVEL")
        ScreenBody(
            "Each level releases a finite wave of enemies -- the bar at the top counts down what " +
                "is left to spawn and still alive. Destroy every one and the tube warps you to the " +
                "next shape."
        )
        Spacer(Modifier.height(8.dp))
        ScreenLabel("THE WARP IS PLAYED, NOT WATCHED")
        ScreenBody(
            "You keep full steering while you dive down the tube. Spikes left behind by Spikers " +
                "are the only thing that can kill you on the way, so pick a clear lane and hold it."
        )
        Spacer(Modifier.height(8.dp))
        ScreenLabel("THEY SHOOT BACK")
        ScreenBody(
            "From level 3 the enemy side returns fire. Their shots travel out of the tube toward " +
                "you and can be shot down by yours, so an incoming shot is something to answer as " +
                "well as dodge."
        )
        Spacer(Modifier.height(8.dp))
        ScreenLabel("STAYING ALIVE")
        ScreenBody(
            "Closed tubes (circle, square, star) let you orbit forever, so keep moving and sweep " +
                "fire around the rim. Open fields (V, U, flat line, W) have hard ends -- enemies " +
                "can pin you against a border, so never get cornered there."
        )
        Spacer(Modifier.height(8.dp))
        ScreenLabel("CONTROLLER")
        ScreenBody(
            "A connected gamepad or keyboard works too: D-pad steers, A or space fires, B or X " +
                "zaps, Start pauses. Analog sticks are not read yet."
        )
    }
}

@Composable
private fun ControlRow(name: String, color: Color, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(
            text = name,
            style = TextStyle(
                color = color,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                letterSpacing = 3.sp,
            ),
        )
        ScreenBody(description)
    }
}

@Composable
fun CodexScreen(onBack: () -> Unit) {
    ScreenScaffold(title = "ENEMY CODEX", onBack = onBack) {
        // Scores mirror GameReducer.scoreFor() exactly -- spec.md §13's table.
        CodexEntry("FLIPPER", TempestColors.Amber, 150, "Climbs its lane straight up, then flips along the rim toward you. Untouchable mid-flip -- shoot it before it starts one. Reaching you costs a life.")
        CodexEntry("SPIKER", TempestColors.CyanDim, 50, "Rides up and down its lane spinning out a spike behind it. Harmless to touch -- the spike it leaves is the danger. Only one at a time.")
        CodexEntry("FUSEBALL", TempestColors.Ink, 50, "Climbs riding the boundary between two lanes and can only be shot while it is crossing between them. Unsafe to be near even one lane away.")
        CodexEntry("PULSAR", TempestColors.Violet, 200, "Climbs while electrifying its whole lane on a telegraphed cycle -- every Pulsar on the field flashes in unison. Discharging never destroys it; shoot it.")
        CodexEntry("TANKER", TempestColors.InkFaint, 100, "Slow and harmless itself, but splits into two of whatever it carries when destroyed or when it reaches the rim.")
        Spacer(Modifier.height(6.dp))
        ScreenBody("The cast arrives by level: Flipper 1, Flipper-tanker 3, Spiker 4, Fuseball 11, Pulsar 17. Tanker cargo unlocks the same way -- Fuseballs at 33, Pulsars at 41.")
        Spacer(Modifier.height(6.dp))
        ScreenBody("From level 3 the enemy side shoots back. Their shots travel outward and can be shot down by yours.")
    }
}

@Composable
private fun CodexEntry(name: String, color: Color, score: Int, behaviour: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(Modifier.size(11.dp).background(color, CircleShape))
            BasicText(
                text = name,
                style = TextStyle(
                    color = TempestColors.Ink,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = 2.sp,
                ),
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = "$score",
                style = TextStyle(color = TempestColors.Cyan, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            )
        }
        ScreenBody(behaviour, Modifier.padding(start = 20.dp))
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    ScreenScaffold(title = "SETTINGS", onBack = onBack) {
        ScreenLabel("CONTROL")
        ScreenBody("Steering is the spinner-style stick, or a gamepad D-pad. Sensitivity, dead zone and a left-handed layout are the next things to land here.")
        Spacer(Modifier.height(10.dp))
        ScreenLabel("AUDIO & HAPTICS")
        ScreenBody("Sound is placeholder tone synthesis (ToneGenerator) until real samples exist; haptics fire on capture, death and zapper use.")
        Spacer(Modifier.height(10.dp))
        ScreenLabel("NOT YET PERSISTED")
        ScreenBody(
            "These are deliberately shown as read-only rather than as toggles that forget " +
                "themselves on back. Each one needs a DataStore key and a small ViewModel to write " +
                "it -- a switch that silently does nothing is worse than an honest note."
        )
    }
}

@Composable
fun CreditsScreen(onBack: () -> Unit) {
    ScreenScaffold(title = "CREDITS", onBack = onBack) {
        ScreenBody("In homage to Atari's TEMPEST (1981), designed by Dave Theurer.")
        Spacer(Modifier.height(10.dp))
        ScreenLabel("NOT AN ATARI PRODUCT")
        ScreenBody(
            "TEMPEST is a trademark of Atari Interactive, Inc. This is an independent, " +
                "non-commercial study reimplementation, not affiliated with or endorsed by Atari, " +
                "and contains no original Atari code, ROM data, artwork or audio."
        )
        Spacer(Modifier.height(10.dp))
        ScreenLabel("THIS BUILD")
        ScreenBody(
            "Kotlin and Jetpack Compose. MVI with a pure reducer: all game rules live in one " +
                "side-effect-free function, all Android APIs stay at the UI edge, and the tube is " +
                "drawn with Canvas vectors in a 1/z perspective projection."
        )
        Spacer(Modifier.height(10.dp))
        ScreenLabel("SHAPES")
        ScreenBody(
            "All sixteen arcade geometries: circle, square, plus, bow-tie, cross, triangle, " +
                "clover, V, steps, U, flat line, heart, star, W, fan and figure-8. Past level 99 " +
                "the tube is generated from the level number, so it never repeats and never runs out."
        )
        Spacer(Modifier.height(10.dp))
        ScreenLabel("SOURCE")
        ScreenBody("Open source under the MIT licence, with a written tutorial covering every phase of the build: github.com/cpinan/Tempest-Jetpack-Compose")
    }
}
