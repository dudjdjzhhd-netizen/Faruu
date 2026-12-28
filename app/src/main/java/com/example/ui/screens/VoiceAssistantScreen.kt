package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ConversationStyle
import com.example.data.GeminiGirlVoice
import com.example.data.UiState
import com.example.state.FaruViewModel
import com.example.ui.components.FaruAvatar
import com.example.ui.components.FaruNeonCard
import com.example.ui.components.FaruTopBar
import com.example.ui.components.TypingDotsIndicator
import com.example.ui.components.VoiceWaveform
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.FaruGradients
import com.example.ui.theme.GlowingLavender
import com.example.ui.theme.NeonPink
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.SoftRose
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Full-screen Female Bengali Voice Assistant with real SpeechRecognizer + Gemini + TextToSpeech.
 */
@Composable
fun VoiceAssistantScreen(
    viewModel: FaruViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isListening by viewModel.voiceManager.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceManager.isSpeaking.collectAsStateWithLifecycle()
    val isSynthesizing by viewModel.voiceManager.isSynthesizing.collectAsStateWithLifecycle()
    val selectedVoiceName by viewModel.voiceManager.selectedVoiceName.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceManager.partialTranscript.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceManager.voiceError.collectAsStateWithLifecycle()
    val hasBengaliVoice by viewModel.voiceManager.hasBengaliVoice.collectAsStateWithLifecycle()
    val isDeviceMuted by viewModel.voiceManager.isDeviceMuted.collectAsStateWithLifecycle()
    val autoSpeakEnabled by viewModel.autoSpeakEnabled.collectAsStateWithLifecycle()
    val lastHeard by viewModel.voiceLastHeard.collectAsStateWithLifecycle()
    val lastReply by viewModel.voiceConversationReply.collectAsStateWithLifecycle()
    val isThinking by viewModel.isVoiceThinking.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data
    val activeStyle = ConversationStyle.fromRaw(profile?.preferredStyle)

    var recognitionLangTag by remember { mutableStateOf("bn-BD") }
    var typedPrompt by remember { mutableStateOf("") }

    val systemSpeechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            if (spoken.isNotBlank()) {
                viewModel.sendVoiceTurn(spoken)
            } else {
                viewModel.voiceManager.setError("I didn't hear any words. Try again or type below.")
            }
        }
    }

    val launchSystemFallback: (Intent) -> Unit = { fallbackIntent ->
        try {
            systemSpeechLauncher.launch(fallbackIntent)
        } catch (_: Exception) {
            viewModel.voiceManager.setError(
                "No speech service found on this device. You can type below and Faru will still speak aloud!"
            )
        }
    }

    val startVoiceLoop = {
        viewModel.voiceManager.refreshMuteStatus()
        viewModel.voiceManager.startListening(
            languageTag = recognitionLangTag,
            onResult = { spoken -> viewModel.sendVoiceTurn(spoken) },
            onError = { /* Error is surfaced via voiceError StateFlow */ },
            onNeedSystemFallback = launchSystemFallback
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceLoop()
        else viewModel.voiceManager.setError("Microphone permission is needed to listen. You can still type below!")
    }

    val speed = (profile?.voiceSpeed ?: 1.0).toFloat()
    val volume = (profile?.voiceVolume ?: 0.95).toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
    ) {
        FaruTopBar(
            title = "Voice Assistant",
            subtitle = when {
                isListening -> "Listening to you..."
                isThinking -> "Thinking softly..."
                isSynthesizing -> "Preparing sweet voice..."
                isSpeaking -> "Speaking aloud..."
                !autoSpeakEnabled -> "Text Voice OFF · Tap speaker to turn ON"
                else -> "Sweet Girl Voice · Bengali & English"
            },
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { viewModel.toggleAutoSpeak() },
                    modifier = Modifier.testTag("voice_screen_toggle_button")
                ) {
                    Icon(
                        imageVector = if (autoSpeakEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = if (autoSpeakEnabled) "Turn text voice off" else "Turn text voice on",
                        tint = if (autoSpeakEnabled) NeonPink else TextMuted
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Recognition language selector
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("bn-BD" to "বাংলা (BD)", "bn-IN" to "বাংলা (IN)", "en-IN" to "English").forEach { (tag, label) ->
                    val selected = tag == recognitionLangTag
                    FilterChip(
                        selected = selected,
                        onClick = { recognitionLangTag = tag },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = SurfaceCard,
                            labelColor = TextSecondary,
                            selectedContainerColor = NeonPink.copy(alpha = 0.28f),
                            selectedLabelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = OutlineGlow.copy(alpha = 0.4f),
                            selectedBorderColor = NeonPink
                        ),
                        modifier = Modifier.testTag("voice_lang_${tag.lowercase().replace("-", "_")}")
                    )
                }
            }

            if (!hasBengaliVoice && selectedVoiceName?.startsWith("gemini:") != true) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = ElectricViolet.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, OutlineGlow),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = SoftRose,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "No Bengali TTS voice pack found yet. Using best available voice.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GlowingLavender,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.voiceManager.openTtsSettings() }) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, tint = SoftRose, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Install", color = SoftRose)
                        }
                    }
                }
            }

            if (isDeviceMuted) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = ErrorCrimson.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = null,
                            tint = ErrorCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Device media volume is muted — turn up volume to hear Faru speak.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFD6E4),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Sweet Girl AI Voices",
                style = MaterialTheme.typography.titleSmall,
                color = SoftRose
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(GeminiGirlVoice.entries) { voice ->
                    val selected = selectedVoiceName == voice.storageKey
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectSweetGirlVoice(voice, playPreview = true) },
                        label = {
                            Text(
                                text = "${voice.label} · ${voice.vibe.substringBefore(" ")}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = SurfaceCard,
                            labelColor = TextSecondary,
                            selectedContainerColor = NeonPink.copy(alpha = 0.3f),
                            selectedLabelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = OutlineGlow.copy(alpha = 0.45f),
                            selectedBorderColor = NeonPink
                        ),
                        modifier = Modifier.testTag("sweet_voice_chip_${voice.voiceId.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            FaruAvatar(
                size = 158.dp,
                pulse = isListening || isSpeaking || isThinking || isSynthesizing,
                showOnlineDot = true
            )
            Spacer(Modifier.height(14.dp))
            VoiceWaveform(
                active = isListening || isSpeaking || isSynthesizing,
                color = if (isListening) CyberBlue else NeonPink
            )
            Spacer(Modifier.height(18.dp))

            // Transcript & reply card
            FaruNeonCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when {
                        isListening -> {
                            Text(
                                text = partialTranscript.ifBlank { "Speak now... I'm listening" },
                                style = MaterialTheme.typography.titleMedium,
                                color = CyberBlue,
                                textAlign = TextAlign.Center
                            )
                        }
                        isThinking -> {
                            TypingDotsIndicator()
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = lastHeard,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                        isSynthesizing -> {
                            TypingDotsIndicator()
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Generating sweet voice...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SoftRose,
                                textAlign = TextAlign.Center
                            )
                        }
                        lastReply.isNotBlank() -> {
                            if (lastHeard.isNotBlank()) {
                                Text(
                                    text = "\"$lastHeard\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            Text(
                                text = lastReply,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )
                        }
                        else -> {
                            Text(
                                text = "Tap the glowing mic below and talk to FARU AI naturally in Bengali, Banglish, or English.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            if (!voiceError.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = ErrorCrimson.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.voiceManager.clearError() }
                ) {
                    Text(
                        text = voiceError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFFD6E4),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // Big Glowing Voice Mic Button
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .shadow(22.dp, CircleShape, ambientColor = NeonPink, spotColor = ElectricViolet)
                    .clip(CircleShape)
                    .background(
                        if (isListening || isSpeaking || isSynthesizing) FaruGradients.neonPrimary
                        else FaruGradients.micOrb
                    )
                    .border(2.5.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                    .clickable {
                        when {
                            isListening -> viewModel.voiceManager.stopListening()
                            isSpeaking || isSynthesizing -> viewModel.voiceManager.stopSpeaking()
                            else -> {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) startVoiceLoop()
                                else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                    .testTag("voice_assistant_mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isListening || isSpeaking || isSynthesizing) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.cd_voice_mic),
                    tint = Color.White,
                    modifier = Modifier.size(38.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = when {
                    isListening -> "Tap to stop listening"
                    isSynthesizing -> "Tap to cancel voice"
                    isSpeaking -> "Tap to stop speaking"
                    else -> "Tap to speak"
                },
                style = MaterialTheme.typography.labelMedium,
                color = SoftRose
            )

            Spacer(Modifier.height(14.dp))

            // Direct text-to-voice fallback input (works even without mic/speech service)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = typedPrompt,
                    onValueChange = { typedPrompt = it },
                    placeholder = {
                        Text(
                            text = "Or type to make Faru speak...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted,
                            maxLines = 1
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceCard,
                        unfocusedContainerColor = SurfaceCard,
                        focusedBorderColor = NeonPink,
                        unfocusedBorderColor = OutlineGlow.copy(alpha = 0.4f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = NeonPink
                    ),
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (typedPrompt.isNotBlank() && !isThinking) {
                                val toSend = typedPrompt
                                typedPrompt = ""
                                viewModel.sendVoiceTurn(toSend)
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_type_input")
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val toSend = typedPrompt
                        if (toSend.isNotBlank()) {
                            typedPrompt = ""
                            viewModel.sendVoiceTurn(toSend)
                        }
                    },
                    enabled = typedPrompt.isNotBlank() && !isThinking,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FaruGradients.neonPrimary)
                        .testTag("voice_type_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send text to Voice Assistant",
                        tint = Color.White
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // Inline Speed & Volume Controls
            FaruNeonCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    var localSpeed by remember(speed) { mutableStateOf(speed) }
                    var localVolume by remember(volume) { mutableStateOf(volume) }
                    val localPitch = (profile?.voicePitch ?: 1.12).toFloat()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Voice Speed", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("${String.format("%.2f", localSpeed)}x", style = MaterialTheme.typography.labelMedium, color = SoftRose)
                    }
                    Slider(
                        value = localSpeed,
                        onValueChange = {
                            localSpeed = it
                            viewModel.voiceManager.updateSettings(it, localPitch, localVolume)
                        },
                        onValueChangeFinished = {
                            viewModel.updatePreferences(voiceSpeed = localSpeed.toDouble())
                        },
                        valueRange = 0.6f..1.8f,
                        colors = SliderDefaults.colors(thumbColor = NeonPink, activeTrackColor = NeonPink),
                        modifier = Modifier.testTag("voice_speed_slider")
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Voice Volume", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("${(localVolume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = SoftRose)
                    }
                    Slider(
                        value = localVolume,
                        onValueChange = {
                            localVolume = it
                            viewModel.voiceManager.updateSettings(localSpeed, localPitch, it)
                        },
                        onValueChangeFinished = {
                            viewModel.updatePreferences(voiceVolume = localVolume.toDouble())
                        },
                        valueRange = 0.1f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = ElectricViolet, activeTrackColor = ElectricViolet),
                        modifier = Modifier.testTag("voice_volume_slider")
                    )
                    TextButton(
                        onClick = {
                            viewModel.voiceManager.speak(
                                "হ্যালো! আমি ফারু এআই। কেমন আছো আজকে? তোমার সাথে কথা বলতে আমার খুব ভালো লাগছে!",
                                style = activeStyle
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.End)
                            .testTag("voice_test_button")
                    ) {
                        Text(if (isSynthesizing) "Generating..." else "Test Sweet Voice", color = NeonPink, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
