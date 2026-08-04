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
            "Each level releases a finite wave of enemies. Destroy every one of them and the tube " +
                "warps you to the next shape. Watch the lane you're standing on as it warps: a " +
                "fully grown spike there costs a life."
        )
        Spacer(Modifier.height(8.dp))
        ScreenLabel("STAYING ALIVE")
        ScreenBody(
            "Closed tubes (circle, square, star) let you orbit forever, so keep moving and sweep " +
                "fire around the rim. Open fields (V, U, flat line, W) have hard ends -- enemies " +
                "can pin you against a border, so never get cornered there."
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
        CodexEntry("FLIPPER", TempestColors.Amber, 150, "Climbs toward the rim and flips lane to lane hunting you. Reaching you on your own lane costs a life.")
        CodexEntry("SPIKER", TempestColors.CyanDim, 50, "Rides up and down its lane spinning out a spike behind it. Harmless to touch -- the spike it leaves is the danger.")
        CodexEntry("FUSEBALL", TempestColors.Ink, 50, "Rolls along the rim in bursts. Unsafe to be near even one lane away, not just on its exact lane.")
        CodexEntry("PULSAR", TempestColors.Violet, 200, "Sits still and electrifies its whole lane on a telegraphed cycle. It is never destroyed by discharging -- shoot it.")
        CodexEntry("TANKER", TempestColors.InkFaint, 100, "Slow and harmless itself, but splits into two of whatever it carries when destroyed or when it reaches the rim.")
        Spacer(Modifier.height(6.dp))
        ScreenBody("Tanker cargo shifts with difficulty tier: Flippers early, then Fuseballs and Pulsars.")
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
        ScreenBody("Steering is the spinner-style stick. Sensitivity, dead zone and a left-handed layout are the next things to land here.")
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
        ScreenLabel("THIS BUILD")
        ScreenBody(
            "Kotlin and Jetpack Compose. MVI with a pure reducer: all game rules live in one " +
                "side-effect-free function, all Android APIs stay at the UI edge, and the tube is " +
                "drawn with Canvas vectors in a 1/z perspective projection."
        )
        Spacer(Modifier.height(10.dp))
        ScreenLabel("SHAPES")
        ScreenBody("All sixteen arcade geometries: circle, square, plus, bow-tie, cross, triangle, clover, V, steps, U, flat line, heart, star, W, fan and figure-8.")
    }
}
