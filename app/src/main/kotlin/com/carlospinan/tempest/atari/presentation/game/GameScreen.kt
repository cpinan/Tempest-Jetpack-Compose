package com.carlospinan.tempest.atari.presentation.game

import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.carlospinan.tempest.atari.domain.engine.LevelFactory
import com.carlospinan.tempest.atari.presentation.uikit.RotaryJoystick
import com.carlospinan.tempest.atari.presentation.uikit.TempestColors
import com.carlospinan.tempest.atari.presentation.uikit.VectorButton
import com.carlospinan.tempest.atari.presentation.uikit.VectorPanel
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

@Composable
fun GameScreen(
    startLevel: Int,
    onExitToMenu: () -> Unit,
    viewModel: GameViewModel = viewModel(factory = GameViewModel.factory(LocalContext.current)),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val vibrator = remember { context.getSystemService(Vibrator::class.java) }

    LaunchedEffect(startLevel) {
        val highScoreAtStart = viewModel.highScoreRepository.highScore.first()
        viewModel.onIntent(GameIntent.StartGame(startLevel, highScoreAtStart = highScoreAtStart))
    }

    // Effect collection: SaveHighScore persists via the repository, RequestExitToMenu hands off
    // to the nav host's callback -- GameScreen never touches NavController directly (spec.md §8.2).
    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is GameEffect.SaveHighScore -> viewModel.highScoreRepository.submitHighScore(effect.score, effect.initials)
                GameEffect.RequestExitToMenu -> onExitToMenu()
                GameEffect.ZapperFiredAll -> {
                    viewModel.soundEngine.play(SoundId.SuperzapperFull)
                    vibrator?.vibrate(VibrationEffect.createOneShot(80L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                GameEffect.ZapperFiredRandom -> {
                    viewModel.soundEngine.play(SoundId.SuperzapperRandom)
                    vibrator?.vibrate(VibrationEffect.createOneShot(80L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                is GameEffect.PlaySound -> viewModel.soundEngine.play(effect.id)
                is GameEffect.Vibrate -> {
                    val durationMs = when (effect.pattern) {
                        HapticPattern.Capture -> 200L
                        HapticPattern.Zapper -> 80L
                    }
                    vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
        }
    }

    // Game loop: one Tick per Compose frame, synced to the display's frame clock (spec.md §11) —
    // not a fixed delay(), so the reducer's dt computation reflects actual elapsed frame time.
    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { frameTimeNanos ->
                viewModel.onIntent(GameIntent.Tick(frameTimeNanos, randomSeed = Random.nextInt()))
            }
        }
    }

    val warpProgress = if (state.status == GameStatus.Warping) {
        1f - (state.warpTimerSec / WARP_DURATION_SEC).coerceIn(0f, 1f)
    } else {
        0f
    }

    // Steering is a dedicated joystick rather than a drag-anywhere gesture: the cabinet's spinner
    // is a velocity control (spin it, the claw keeps going), and a drag is a position control that
    // runs out of screen. See RotaryJoystick's doc comment.
    Box(Modifier.fillMaxSize()) {
        // Tube renderer (background)
        TubeRenderer(
            web = state.web,
            playerLane = state.playerLane,
            projectiles = state.projectiles,
            enemies = state.enemies,
            enemyBullets = state.enemyBullets,
            playerDepth = if (state.status == GameStatus.Warping) state.warpPlayerDepth else 1f,
            spikes = state.spikes,
            warpProgress = warpProgress,
            paletteIndex = LevelFactory.paletteIndexFor(state.level),
            invisibleWeb = LevelFactory.isInvisibleLevel(state.level),
            modifier = Modifier.fillMaxSize(),
        )

        // HUD overlay (foreground) -- arcade-style readout (score/level/lives/zapper) plus a
        // persistent, unobtrusive control legend. Real cabinet controls (spinner + 2 buttons) are
        // self-explanatory by touch; this app's drag-to-steer gesture is not, so "DRAG ANYWHERE TO
        // MOVE" and the HOLD/TAP captions on the fire/zapper buttons exist specifically to answer
        // the "I don't understand how to move, shoot, play" feedback (Phase 14 fix).
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()  // never draw the score under the system clock
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = "SCORE ${state.score}",
                    style = TextStyle(
                        color = TempestColors.Cyan,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        letterSpacing = 2.sp,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = "LEVEL ${state.level}",
                        style = TextStyle(
                            color = TempestColors.InkDim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            letterSpacing = 2.sp,
                        ),
                    )
                    BasicText(
                        text = "II",
                        modifier = Modifier
                            .pointerInput(Unit) {
                                detectTapGestures { viewModel.onIntent(GameIntent.TogglePause) }
                            }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        style = TextStyle(
                            color = TempestColors.Cyan,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            letterSpacing = 1.sp,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Lives as small ship glyphs -- one per remaining life, same triangle silhouette
                // TubeRenderer draws for the player (spec.md §8.6 vector look, no digit-only count).
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(state.lives) {
                        BasicText(
                            text = "▲",
                            style = TextStyle(color = TempestColors.Green, fontSize = 16.sp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = "ZAPPER",
                        style = TextStyle(
                            color = TempestColors.InkFaint,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                        ),
                    )
                    repeat(2) { i ->
                        Box(
                            Modifier
                                .size(12.dp)
                                .background(
                                    color = if (i < state.zapperCharges) TempestColors.Magenta else TempestColors.InkFaint,
                                    shape = CircleShape,
                                )
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // Wave progress: how many enemies still stand between the player and the warp. This
            // is the whole answer to "how do I know when the level ends" -- the wave budget was
            // already tracked in state, it just had no readout. Enemies still to spawn plus
            // enemies currently alive = enemies left to destroy.
            val enemiesLeft = state.waveEnemiesRemaining + state.enemies.size
            val waveTotal = (state.waveTotalThisLevel).coerceAtLeast(1)
            val cleared = (waveTotal - enemiesLeft).coerceIn(0, waveTotal)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(
                    text = "WAVE",
                    style = TextStyle(
                        color = TempestColors.InkFaint,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 2.sp,
                    ),
                )
                Box(
                    Modifier
                        .width(120.dp)
                        .height(6.dp)
                        .background(TempestColors.Line),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(cleared.toFloat() / waveTotal)
                            .height(6.dp)
                            .background(TempestColors.Cyan),
                    )
                }
                BasicText(
                    text = "$enemiesLeft LEFT",
                    style = TextStyle(
                        color = if (enemiesLeft == 0) TempestColors.Green else TempestColors.InkDim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            BasicText(
                text = "(hold the stick to spin)",
                style = TextStyle(
                    color = TempestColors.InkFaint,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                ),
            )
        }

        // Fire button (bottom-right corner) — real press-and-hold, not a tap-to-toggle:
        // fires while the finger is down, stops the instant it lifts, matching the arcade's
        // "hold to fire" behavior (spec.md §7/§10). "HOLD" caption above it reinforces that this
        // is a press-and-hold control, not a tap (Phase 14 control-legend fix).
        Column(
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = "HOLD",
                style = TextStyle(color = TempestColors.InkFaint, fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp),
            )
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(TempestColors.Green, shape = CircleShape)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitFirstDown()
                                viewModel.onIntent(GameIntent.FireDown)
                                waitForUpOrCancellation()
                                viewModel.onIntent(GameIntent.FireUp)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("FIRE")
            }
        }

        // Steering stick (bottom-left) — the spinner substitute. Emits a small Drag delta every
        // frame while deflected, so the claw keeps rotating as long as the stick is held.
        Column(
            modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = "SPIN",
                style = TextStyle(color = TempestColors.InkFaint, fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp),
            )
            RotaryJoystick(
                onSteer = { deltaDeg -> viewModel.onIntent(GameIntent.Drag(deltaAngleDeg = deltaDeg)) },
            )
        }

        // Zapper — a single discrete tap, not press-and-hold like FIRE. randomSeed is generated
        // here, at the impure UI edge, and handed to the pure reducer; GameReducer never calls
        // Random itself (spec.md §17, same externalize-the-input pattern Tick uses for
        // frameTimeNanos). Sits above FIRE now that the stick owns the bottom-left corner.
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 40.dp, bottom = 150.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = "TAP",
                style = TextStyle(color = TempestColors.InkFaint, fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp),
            )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(TempestColors.Magenta, shape = CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures {
                            viewModel.onIntent(GameIntent.ZapperPressed(randomSeed = Random.nextInt()))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("ZAP")
            }
        }

        // Pause overlay. Sits above the controls but below the Game Over overlay, matching the
        // z-order rule Chapter 9 established: the later sibling wins hit-testing, and a finished
        // run must always beat a paused one.
        if (state.status == GameStatus.Paused) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                VectorPanel {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        BasicText(
                            text = "PAUSED",
                            style = TextStyle(
                                color = TempestColors.Cyan,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                letterSpacing = 5.sp,
                            ),
                        )
                        BasicText(
                            text = "SCORE ${state.score}",
                            style = TextStyle(
                                color = TempestColors.Ink,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                            ),
                        )
                        VectorButton(text = "RESUME", onClick = { viewModel.onIntent(GameIntent.TogglePause) })
                        VectorButton(text = "QUIT", onClick = { viewModel.onIntent(GameIntent.ExitToMenu) })
                    }
                }
            }
        }

        // Game Over overlay — deliberately the LAST child in this Box so it wins hit-testing
        // over the Fire button / drag-detecting Box beneath it (a real Compose gotcha: a later
        // sibling with its own pointer input, like VectorButton's .clickable, wins hit-testing
        // over an earlier one at the same screen position). Initials entry only if isNewHighScore
        // (spec.md §8.6) -- once SubmitInitials fires, the reducer flips isNewHighScore back to
        // false and this recomposes straight to the MENU button, no extra local "submitted" flag
        // needed.
        if (state.status == GameStatus.GameOver) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                VectorPanel {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        BasicText(
                            text = "GAME OVER",
                            style = TextStyle(
                                color = TempestColors.Magenta,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                letterSpacing = 4.sp,
                            ),
                        )
                        BasicText(
                            text = "SCORE: ${state.score}",
                            style = TextStyle(
                                color = TempestColors.Ink,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 16.sp,
                            ),
                        )
                        if (state.isNewHighScore) {
                            BasicText(
                                text = "NEW HIGH SCORE!",
                                style = TextStyle(
                                    color = TempestColors.Amber,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                ),
                            )
                            var initials by remember { mutableStateOf("") }
                            val focusRequester = remember { FocusRequester() }
                            // Auto-focus so the keyboard comes up on its own -- the player just
                            // died, making them hunt for an invisible tap target is hostile.
                            LaunchedEffect(Unit) { focusRequester.requestFocus() }

                            val submit = {
                                // Accepts 1-3 characters, not exactly 3. Requiring a precise length
                                // made the button silently do nothing for any shorter entry, with
                                // no disabled state or message to explain why (Phase 15 fix).
                                if (initials.isNotEmpty()) {
                                    viewModel.onIntent(GameIntent.SubmitInitials(initials))
                                }
                            }

                            Box(contentAlignment = Alignment.Center) {
                                // Placeholder slots make it visible that this IS an input and how
                                // many characters it wants; a bare BasicTextField renders as
                                // literally nothing until the first keystroke lands.
                                if (initials.isEmpty()) {
                                    BasicText(
                                        text = "___",
                                        style = TextStyle(
                                            color = TempestColors.InkFaint,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 20.sp,
                                            letterSpacing = 8.sp,
                                        ),
                                    )
                                }
                                BasicTextField(
                                    value = initials,
                                    onValueChange = { raw ->
                                        initials = raw.filter { it.isLetterOrDigit() }.take(3).uppercase()
                                    },
                                    modifier = Modifier.focusRequester(focusRequester),
                                    singleLine = true,
                                    cursorBrush = SolidColor(TempestColors.Cyan),
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Characters,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { submit() }),
                                    textStyle = TextStyle(
                                        color = TempestColors.Cyan,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp,
                                        letterSpacing = 8.sp,
                                        textAlign = TextAlign.Center,
                                    ),
                                )
                            }
                            VectorButton(text = "SUBMIT", onClick = submit)
                        } else {
                            VectorButton(
                                text = "MENU",
                                onClick = { viewModel.onIntent(GameIntent.ExitToMenu) },
                            )
                        }
                    }
                }
            }
        }
    }
}
