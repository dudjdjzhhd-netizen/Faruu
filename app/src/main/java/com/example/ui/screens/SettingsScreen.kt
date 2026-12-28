package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ConversationStyle
import com.example.data.GeminiGirlVoice
import com.example.data.LanguagePreference
import com.example.data.UiState
import com.example.state.FaruViewModel
import com.example.state.onGoogleSignInClicked
import com.example.state.signOut
import com.example.ui.components.FaruAvatar
import com.example.ui.components.FaruNeonCard
import com.example.ui.components.FaruTopBar
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.GlowingLavender
import com.example.ui.theme.NeonPink
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.SoftRose
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Settings screen for nickname, personality style, Bengali/Banglish language preference,
 * female voice selector, TTS speed/pitch/volume, and Google Sign-Out.
 */
@Composable
fun SettingsScreen(
    viewModel: FaruViewModel,
    userEmail: String?,
    isGuestMode: Boolean = false,
    guestId: String? = null,
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    onLinkedWithGoogle: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data
    val availableVoices by viewModel.voiceManager.availableVoices.collectAsStateWithLifecycle()
    val selectedVoiceName by viewModel.voiceManager.selectedVoiceName.collectAsStateWithLifecycle()

    var nicknameDraft by remember { mutableStateOf("") }
    var speedDraft by remember { mutableStateOf(1.0f) }
    var pitchDraft by remember { mutableStateOf(1.12f) }
    var volumeDraft by remember { mutableStateOf(0.95f) }

    LaunchedEffect(profile?.nickname, profile?.voiceSpeed, profile?.voicePitch, profile?.voiceVolume) {
        if (profile != null) {
            if (nicknameDraft.isEmpty() && !profile.nickname.isNullOrBlank()) {
                nicknameDraft = profile.nickname
            }
            speedDraft = profile.voiceSpeed.toFloat()
            pitchDraft = profile.voicePitch.toFloat()
            volumeDraft = profile.voiceVolume.toFloat()
        }
    }

    val currentStyle = ConversationStyle.fromRaw(profile?.preferredStyle)
    val currentLanguage = LanguagePreference.fromRaw(profile?.preferredLanguage)
    val autoSpeak by viewModel.autoSpeakEnabled.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        FaruTopBar(
            title = "Settings",
            subtitle = "Voice, personality & account",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Profile card
            item {
                FaruNeonCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FaruAvatar(size = 56.dp, showOnlineDot = true)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName ?: "Friend",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (isGuestMode) {
                                    "Guest Mode · ID: ${guestId.orEmpty()}"
                                } else {
                                    userEmail ?: profile?.email ?: "Signed in with Google"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isGuestMode) SoftRose else TextSecondary
                            )
                            if (isGuestMode) {
                                Text(
                                    text = "Saved locally on this device",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                        if (isGuestMode && !guestId.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(guestId))
                                    viewModel.notifyMessage("Guest ID copied: $guestId")
                                },
                                modifier = Modifier.testTag("settings_copy_guest_id_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Guest ID",
                                    tint = GlowingLavender,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Nickname & Personality
            item {
                FaruNeonCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("What should FARU call you?", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = nicknameDraft,
                                onValueChange = { nicknameDraft = it.take(40) },
                                placeholder = { Text("e.g. Sayem, Janu, Babu...", color = TextMuted) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = SurfaceCard,
                                    unfocusedContainerColor = SurfaceCard,
                                    focusedBorderColor = NeonPink,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_nickname_input")
                            )
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    viewModel.updatePreferences(nickname = nicknameDraft)
                                    viewModel.notifyMessage("Nickname saved!")
                                },
                                modifier = Modifier.testTag("settings_save_nickname_button")
                            ) {
                                Text("Save", color = NeonPink, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Text("Default Personality", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ConversationStyle.entries) { style ->
                                val selected = style == currentStyle
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.updatePreferences(preferredStyle = style) },
                                    label = { Text(style.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = SurfaceCard,
                                        selectedContainerColor = NeonPink.copy(alpha = 0.28f),
                                        selectedLabelColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = OutlineGlow.copy(alpha = 0.4f),
                                        selectedBorderColor = NeonPink
                                    )
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Text("Preferred Language", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(LanguagePreference.entries) { lang ->
                                val selected = lang == currentLanguage
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.updatePreferences(preferredLanguage = lang) },
                                    label = { Text(lang.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = SurfaceCard,
                                        selectedContainerColor = ElectricViolet.copy(alpha = 0.35f),
                                        selectedLabelColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = OutlineGlow.copy(alpha = 0.4f),
                                        selectedBorderColor = ElectricViolet
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Female Voice Assistant Settings
            item {
                FaruNeonCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Speak Replies Aloud", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text("Automatically read AI replies out loud", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Switch(
                                checked = autoSpeak,
                                onCheckedChange = { viewModel.setAutoSpeakEnabled(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = NeonPink),
                                modifier = Modifier.testTag("settings_auto_speak_switch")
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Voice Speed", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("${String.format("%.2f", speedDraft)}x", style = MaterialTheme.typography.labelMedium, color = SoftRose)
                        }
                        Slider(
                            value = speedDraft,
                            onValueChange = {
                                speedDraft = it
                                viewModel.voiceManager.updateSettings(it, pitchDraft, volumeDraft)
                            },
                            onValueChangeFinished = { viewModel.updatePreferences(voiceSpeed = speedDraft.toDouble()) },
                            valueRange = 0.6f..1.8f,
                            colors = SliderDefaults.colors(thumbColor = NeonPink, activeTrackColor = NeonPink)
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Voice Pitch", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("${String.format("%.2f", pitchDraft)}", style = MaterialTheme.typography.labelMedium, color = SoftRose)
                        }
                        Slider(
                            value = pitchDraft,
                            onValueChange = {
                                pitchDraft = it
                                viewModel.voiceManager.updateSettings(speedDraft, it, volumeDraft)
                            },
                            onValueChangeFinished = { viewModel.updatePreferences(voicePitch = pitchDraft.toDouble()) },
                            valueRange = 0.7f..1.6f,
                            colors = SliderDefaults.colors(thumbColor = NeonPink, activeTrackColor = NeonPink)
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Voice Volume", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("${(volumeDraft * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = SoftRose)
                        }
                        Slider(
                            value = volumeDraft,
                            onValueChange = {
                                volumeDraft = it
                                viewModel.voiceManager.updateSettings(speedDraft, pitchDraft, it)
                            },
                            onValueChangeFinished = { viewModel.updatePreferences(voiceVolume = volumeDraft.toDouble()) },
                            valueRange = 0.1f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = ElectricViolet, activeTrackColor = ElectricViolet)
                        )

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sweet Girl AI Voices", style = MaterialTheme.typography.titleSmall, color = SoftRose)
                            TextButton(onClick = { viewModel.voiceManager.openTtsSettings() }) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, tint = GlowingLavender, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Device TTS", color = GlowingLavender)
                            }
                        }
                        Text(
                            text = "Natural neural Bengali & English female voices powered by Gemini TTS.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            GeminiGirlVoice.entries.forEach { voice ->
                                val active = selectedVoiceName == voice.storageKey
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.selectSweetGirlVoice(voice, playPreview = true)
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp)
                                        .testTag("settings_sweet_voice_${voice.voiceId.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.RecordVoiceOver,
                                        contentDescription = null,
                                        tint = if (active) NeonPink else SoftRose,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${voice.label} · ${voice.vibe}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (active) Color.White else TextPrimary,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    }
                                    Text(
                                        text = if (active) "Active" else "Preview",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) NeonPink else TextMuted
                                    )
                                }
                            }
                        }

                        if (availableVoices.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Text("Offline Device Voices (Fallback)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Spacer(Modifier.height(4.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                availableVoices.take(6).forEach { voice ->
                                    val active = voice.name == selectedVoiceName
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.voiceManager.selectVoice(voice.name)
                                                viewModel.updatePreferences(selectedVoiceName = voice.name)
                                                viewModel.voiceManager.speak("Hi! Ami Faru AI, tomar sathe kotha bolte bhalo lagche.", currentStyle)
                                            }
                                            .padding(vertical = 7.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.RecordVoiceOver,
                                            contentDescription = null,
                                            tint = if (active) NeonPink else GlowingLavender,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = voice.displayLabel + if (voice.isBengali) " · বাংলা" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (active) Color.White else TextSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Account action buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isGuestMode) {
                        Button(
                            onClick = {
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = { onLinkedWithGoogle() },
                                    onAuthError = { msg -> viewModel.notifyMessage(msg) },
                                    scope = scope
                                )
                            },
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonPink,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("settings_google_sync_button")
                        ) {
                            Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign In with Google (Cloud Sync)", fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.voiceManager.stopSpeaking()
                            if (isGuestMode) {
                                onSignedOut()
                            } else {
                                signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = onSignedOut
                                )
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCrimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isGuestMode) "Exit Guest Mode" else "Sign Out", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
