package com.example.presentation.voice

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.engine.DictationTextProcessor
import com.example.ui.theme.LocalWordPalette

@Immutable
data class VoiceDictationState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val rmsNormalized: Float = 0f,
    val localeTag: String = "es-ES"
)

@Stable
class VoiceDictationSession(
    val state: VoiceDictationState,
    val toggleDictation: () -> Unit,
    val stopDictation: () -> Unit
)

/**
 * Real Android on-device SpeechRecognizer controller supporting continuous dictation,
 * live partial transcripts, real-time RMS audio level feed, and clean lifecycle release.
 */
private class AndroidSpeechDictationController(
    private val context: Context,
    private val onStateChange: (isListening: Boolean, partial: String, rmsNormalized: Float) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var shouldKeepListening = false
    private var activeLocaleTag: String = "es-ES"
    private var restartRunnable: Runnable? = null

    fun isServiceAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(localeTag: String) {
        activeLocaleTag = localeTag
        shouldKeepListening = true
        mainHandler.post {
            beginRecognitionSession()
        }
    }

    fun stop() {
        shouldKeepListening = false
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.cancel() }
            onStateChange(false, "", 0f)
        }
    }

    fun release() {
        shouldKeepListening = false
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
        mainHandler.post {
            runCatching { speechRecognizer?.cancel() }
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
        }
    }

    private fun beginRecognitionSession() {
        if (!shouldKeepListening) return
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(listener)
            }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLocaleTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLocaleTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        onStateChange(true, "", 0.1f)
        runCatching {
            speechRecognizer?.startListening(intent)
        }.onFailure {
            shouldKeepListening = false
            onStateChange(false, "", 0f)
            onError("No se pudo iniciar el micrófono en este dispositivo")
        }
    }

    private fun scheduleContinuousRestart(delayMs: Long = 220L) {
        if (!shouldKeepListening) return
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { beginRecognitionSession() }
        restartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (shouldKeepListening) onStateChange(true, "", 0.12f)
        }

        override fun onBeginningOfSpeech() {
            if (shouldKeepListening) onStateChange(true, "", 0.25f)
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (!shouldKeepListening) return
            // Typical SpeechRecognizer RMS spans ~[-2, 10] dB
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
            onStateChange(true, currentPartial, normalized)
        }

        private var currentPartial: String = ""

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            if (shouldKeepListening) onStateChange(true, currentPartial, 0.08f)
        }

        override fun onError(error: Int) {
            currentPartial = ""
            if (!shouldKeepListening) {
                onStateChange(false, "", 0f)
                return
            }
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    // Natural pause between sentences — keep continuous dictation alive cleanly
                    onStateChange(true, "", 0.06f)
                    scheduleContinuousRestart(250L)
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    scheduleContinuousRestart(450L)
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    shouldKeepListening = false
                    onStateChange(false, "", 0f)
                    onError("Permiso de micrófono requerido para dictar")
                }
                SpeechRecognizer.ERROR_AUDIO -> {
                    shouldKeepListening = false
                    onStateChange(false, "", 0f)
                    onError("Error de grabación de audio")
                }
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    shouldKeepListening = false
                    onStateChange(false, "", 0f)
                    onError("Se requiere conexión o paquete de voz sin conexión")
                }
                else -> {
                    shouldKeepListening = false
                    onStateChange(false, "", 0f)
                    onError("Dictado detenido (servicio de voz no disponible)")
                }
            }
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            currentPartial = ""
            if (best.isNotEmpty()) {
                onFinalTranscript(best)
            }
            if (shouldKeepListening) {
                onStateChange(true, "", 0.1f)
                scheduleContinuousRestart(180L)
            } else {
                onStateChange(false, "", 0f)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!shouldKeepListening) return
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            currentPartial = partial
            onStateChange(true, partial, 0.45f)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}

/**
 * Composable lifecycle-aware voice dictation controller handling:
 * - Runtime RECORD_AUDIO permission request via ActivityResultContracts.RequestPermission
 * - Direct continuous on-device SpeechRecognizer with live interim results and RMS audio levels
 * - Automatic system RecognizerIntent fallback when a background RecognitionService is absent
 */
@Composable
fun rememberVoiceDictationSession(
    documentLanguage: String,
    onInsertTranscript: (String) -> Unit,
    onStatusMessage: (String) -> Unit
): VoiceDictationSession {
    val context = LocalContext.current
    val localeTag = remember(documentLanguage) {
        DictationTextProcessor.resolveLocaleTag(documentLanguage)
    }

    val latestInsert by rememberUpdatedState(onInsertTranscript)
    val latestMessage by rememberUpdatedState(onStatusMessage)
    val latestLocale by rememberUpdatedState(localeTag)

    var isListening by remember { mutableStateOf(false) }
    var partialTranscript by remember { mutableStateOf("") }
    var rmsNormalized by remember { mutableFloatStateOf(0f) }

    val controller = remember(context) {
        AndroidSpeechDictationController(
            context = context,
            onStateChange = { listening, partial, rms ->
                isListening = listening
                partialTranscript = partial
                rmsNormalized = rms
            },
            onFinalTranscript = { spoken ->
                latestInsert(spoken)
            },
            onError = { err ->
                latestMessage(err)
            }
        )
    }

    // Fallback system speech recognition activity when direct RecognitionService is unavailable
    val fallbackSpeechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                latestInsert(spoken)
            }
        }
    }

    fun startDictationNow() {
        if (controller.isServiceAvailable()) {
            controller.start(latestLocale)
        } else {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, latestLocale)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla para dictar en tu documento…")
            }
            val resolved = intent.resolveActivity(context.packageManager)
            if (resolved != null) {
                isListening = true
                runCatching { fallbackSpeechLauncher.launch(intent) }.onFailure {
                    isListening = false
                    latestMessage("No hay un motor de reconocimiento de voz instalado en este dispositivo")
                }
            } else {
                latestMessage("No hay un servicio de reconocimiento de voz disponible en este dispositivo")
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startDictationNow()
        } else {
            latestMessage("Permiso de micrófono denegado. Actívalo para usar el dictado por voz.")
        }
    }

    DisposableEffect(controller) {
        onDispose {
            controller.release()
        }
    }

    val toggleAction: () -> Unit = {
        if (isListening) {
            controller.stop()
            latestMessage("Dictado detenido")
        } else {
            val hasMicPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMicPermission) {
                startDictationNow()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val stopAction: () -> Unit = {
        if (isListening) {
            controller.stop()
        }
    }

    return VoiceDictationSession(
        state = VoiceDictationState(
            isListening = isListening,
            partialTranscript = partialTranscript,
            rmsNormalized = rmsNormalized,
            localeTag = localeTag
        ),
        toggleDictation = toggleAction,
        stopDictation = stopAction
    )
}

/**
 * Live floating Voice Dictation HUD docked above the status bar while listening.
 * Displays a pulsing mic dot, animated 5-bar RMS audio level waveform, real-time partial words,
 * active speech language tag, and an accessible one-tap Stop button.
 */
@Composable
fun VoiceDictationHud(
    state: VoiceDictationState,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "dictation_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_dot_alpha"
    )
    val smoothRms by animateFloatAsState(
        targetValue = state.rmsNormalized.coerceIn(0.08f, 1f),
        animationSpec = tween(durationMillis = 90),
        label = "rms_smooth"
    )

    AnimatedVisibility(
        visible = state.isListening,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
        modifier = modifier
    ) {
        Surface(
            color = if (palette.isDark) Color(0xF51E2634) else Color(0xF5192334),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Color(0xFFEF5350).copy(alpha = 0.65f)),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("voice_dictation_hud")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Pulsing Recording Indicator
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF5350).copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = null,
                        tint = Color(0xFFFF6B6B),
                        modifier = Modifier
                            .size(18.dp)
                            .alpha(pulseAlpha)
                    )
                }

                // Animated 5-Bar Live Acoustic Waveform
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                    modifier = Modifier.height(22.dp)
                ) {
                    val multipliers = listOf(0.55f, 0.9f, 1.0f, 0.8f, 0.5f)
                    multipliers.forEachIndexed { idx, factor ->
                        val barFraction = (smoothRms * factor + if (idx % 2 == 0) 0.14f else 0.08f)
                            .coerceIn(0.18f, 1f)
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height((20f * barFraction).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFFFF8A80))
                        )
                    }
                }

                // Live Partial Transcript + Language Tag
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Dictando",
                            color = Color(0xFFFF8A80),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = Color(0xFF2B374C),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = state.localeTag,
                                color = Color(0xFFBFD4F2),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = state.partialTranscript.ifBlank { "Escuchando… habla para insertar texto" },
                        color = if (state.partialTranscript.isBlank()) Color(0xFFA9B7CE) else Color(0xFFF5F7FB),
                        fontSize = 12.sp,
                        fontStyle = if (state.partialTranscript.isBlank()) FontStyle.Italic else FontStyle.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("dictation_partial_text")
                    )
                }

                // Accessible One-Tap Stop Button (48.dp touch target)
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.testTag("dictation_stop_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF5350)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.cd_stop_dictation),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
