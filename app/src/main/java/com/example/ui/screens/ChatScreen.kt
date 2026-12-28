package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ChatMessage
import com.example.data.ConversationStyle
import com.example.data.UiState
import com.example.state.FaruViewModel
import com.example.ui.components.FaruAvatar
import com.example.ui.components.FaruNeonCard
import com.example.ui.components.FaruTopBar
import com.example.ui.components.TypingDotsIndicator
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.FaruGradients
import com.example.ui.theme.GlowingLavender
import com.example.ui.theme.NeonPink
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.OutlinePinkGlow
import com.example.ui.theme.SoftRose
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceCardElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Real-time AI Chat screen matching the right phone in the FARU AI reference image.
 */
@Composable
fun ChatScreen(
    viewModel: FaruViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val messagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isChatGenerating.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val activeStyle by viewModel.activeChatStyle.collectAsStateWithLifecycle()
    val smsModeEnabled by viewModel.smsModeEnabled.collectAsStateWithLifecycle()
    val autoSpeakEnabled by viewModel.autoSpeakEnabled.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceManager.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceManager.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceManager.partialTranscript.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var showImagePromptDialog by remember { mutableStateOf(false) }
    var imagePromptDraft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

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
                viewModel.sendChatMessage(spoken, isVoiceMessage = true)
            } else {
                viewModel.notifyMessage("I didn't hear any words. Try again.")
            }
        }
    }

    val launchSystemSpeechFallback: (Intent) -> Unit = { fallbackIntent ->
        try {
            systemSpeechLauncher.launch(fallbackIntent)
        } catch (_: Exception) {
            viewModel.notifyMessage("Voice recognition is not installed on this device.")
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.voiceManager.startListening(
                languageTag = "bn-BD",
                onResult = { spoken -> viewModel.sendChatMessage(spoken, isVoiceMessage = true) },
                onError = { err -> viewModel.notifyMessage(err) },
                onNeedSystemFallback = launchSystemSpeechFallback
            )
        } else {
            viewModel.notifyMessage("Microphone permission is needed for voice messages.")
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(messages.size, streamingReply.length, isGenerating) {
        val total = messages.size + if (isGenerating || streamingReply.isNotBlank()) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
    ) {
        FaruTopBar(
            title = stringResource(R.string.brand_display_title),
            subtitle = when {
                isListening -> "listening..."
                isGenerating -> "typing..."
                smsModeEnabled -> "online • real SMS mode"
                else -> stringResource(R.string.status_online)
            },
            showAvatar = true,
            showOnlineDot = true,
            onBack = onBack,
            actions = {
                if (isSpeaking) {
                    IconButton(
                        onClick = { viewModel.voiceManager.stopSpeaking() },
                        modifier = Modifier.testTag("chat_stop_speaking_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_stop_speaking),
                            tint = NeonPink
                        )
                    }
                }
                IconButton(
                    onClick = { viewModel.toggleAutoSpeak() },
                    modifier = Modifier.testTag("chat_voice_toggle_button")
                ) {
                    Icon(
                        imageVector = if (autoSpeakEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = if (autoSpeakEnabled) "Turn text voice off" else "Turn text voice on",
                        tint = if (autoSpeakEnabled) NeonPink else TextMuted
                    )
                }
                IconButton(
                    onClick = { viewModel.startNewChat() },
                    modifier = Modifier.testTag("chat_new_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = stringResource(R.string.cd_new_chat),
                        tint = GlowingLavender
                    )
                }
            }
        )

        // SMS mode, Text Voice ON/OFF toggle & conversation style switcher chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "voice_mode_toggle") {
                FilterChip(
                    selected = autoSpeakEnabled,
                    onClick = { viewModel.toggleAutoSpeak() },
                    leadingIcon = {
                        Icon(
                            imageVector = if (autoSpeakEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (autoSpeakEnabled) "Voice ON" else "Voice OFF",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = SurfaceCard,
                        labelColor = TextSecondary,
                        iconColor = TextMuted,
                        selectedContainerColor = NeonPink.copy(alpha = 0.28f),
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = NeonPink
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = autoSpeakEnabled,
                        borderColor = OutlineGlow.copy(alpha = 0.4f),
                        selectedBorderColor = NeonPink
                    ),
                    modifier = Modifier.testTag("voice_mode_toggle_chip")
                )
            }
            item(key = "sms_mode_toggle") {
                FilterChip(
                    selected = smsModeEnabled,
                    onClick = { viewModel.toggleSmsMode() },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Sms,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (smsModeEnabled) "SMS ON" else "SMS OFF",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = SurfaceCard,
                        labelColor = TextSecondary,
                        iconColor = TextSecondary,
                        selectedContainerColor = NeonPink.copy(alpha = 0.28f),
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = NeonPink
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = smsModeEnabled,
                        borderColor = OutlineGlow.copy(alpha = 0.4f),
                        selectedBorderColor = NeonPink
                    ),
                    modifier = Modifier.testTag("sms_mode_toggle_chip")
                )
            }
            items(ConversationStyle.entries) { style ->
                val selected = style == activeStyle
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setActiveChatStyle(style) },
                    label = {
                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = SurfaceCard,
                        labelColor = TextSecondary,
                        selectedContainerColor = NeonPink.copy(alpha = 0.25f),
                        selectedLabelColor = Color.White
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = OutlineGlow.copy(alpha = 0.4f),
                        selectedBorderColor = NeonPink
                    ),
                    modifier = Modifier.testTag("style_chip_${style.name.lowercase()}")
                )
            }
        }

        if (!chatError.isNullOrBlank()) {
            Surface(
                color = ErrorCrimson.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clickable { viewModel.clearChatError() }
            ) {
                Text(
                    text = chatError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFFD6E4),
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Chat message list with grouped SMS bubbles
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            if (messages.isEmpty() && !isGenerating) {
                item {
                    ChatEmptyWelcome(
                        onQuickPrompt = { prompt ->
                            viewModel.sendChatMessage(prompt)
                        }
                    )
                }
            }

            itemsIndexed(
                items = messages,
                key = { _, msg -> msg.id.ifBlank { msg.hashCode().toString() } }
            ) { index, message ->
                val isFirstInGroup = index == 0 || messages[index - 1].role != message.role
                val isLastInGroup = index == messages.lastIndex || messages[index + 1].role != message.role
                val speakText = if (message.role == "MODEL" && isLastInGroup) {
                    var start = index
                    while (start > 0 && messages[start - 1].role == "MODEL") start--
                    messages.subList(start, index + 1)
                        .map { it.text.trim() }
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .ifBlank { message.text }
                } else {
                    message.text
                }
                ChatBubbleItem(
                    message = message,
                    viewModel = viewModel,
                    isFirstInGroup = isFirstInGroup,
                    isLastInGroup = isLastInGroup,
                    onSpeak = { viewModel.voiceManager.speak(speakText, activeStyle) }
                )
            }

            if (isGenerating || streamingReply.isNotBlank()) {
                item(key = "streaming_bubble") {
                    val lastIsModel = messages.lastOrNull()?.role == "MODEL"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (lastIsModel) 4.dp else 10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (!lastIsModel) {
                            FaruAvatar(size = 34.dp, pulse = true)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Spacer(Modifier.width(42.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp),
                            color = SurfaceCardElevated,
                            border = BorderStroke(1.dp, OutlineGlow.copy(alpha = 0.5f)),
                            modifier = Modifier.widthIn(max = 285.dp)
                        ) {
                            if (streamingReply.isBlank()) {
                                Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                                    TypingDotsIndicator()
                                }
                            } else {
                                Text(
                                    text = streamingReply,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isListening && partialTranscript.isNotBlank()) {
            Text(
                text = "Heard: $partialTranscript",
                style = MaterialTheme.typography.bodySmall,
                color = SoftRose,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            )
        }

        // Quick relatable SMS reply chips above the composer
        if (messages.isNotEmpty() && !isGenerating && inputText.isBlank()) {
            val quickReplies = remember(activeStyle) { quickSmsRepliesFor(activeStyle) }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(quickReplies) { idx, chipText ->
                    SuggestionChip(
                        onClick = { viewModel.sendChatMessage(chipText) },
                        label = {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelMedium,
                                color = GlowingLavender
                            )
                        },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = SurfaceCard.copy(alpha = 0.85f)
                        ),
                        border = BorderStroke(1.dp, OutlineGlow.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("quick_sms_chip_$idx")
                    )
                }
            }
        }

        // Composer bar matching reference chat screen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xE6100620))
                .border(1.dp, OutlineGlow.copy(alpha = 0.35f))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { showImagePromptDialog = true },
                modifier = Modifier.testTag("chat_image_gen_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = "Create image in chat",
                    tint = SoftRose
                )
            }
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        text = "Type in Bengali, Banglish, or English...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1
                    )
                },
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
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank()) {
                            val toSend = inputText
                            inputText = ""
                            viewModel.sendChatMessage(toSend)
                        }
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input")
            )
            Spacer(Modifier.width(6.dp))
            if (inputText.isBlank()) {
                IconButton(
                    onClick = {
                        if (isListening) {
                            viewModel.voiceManager.stopListening()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.voiceManager.startListening(
                                    languageTag = "bn-BD",
                                    onResult = { spoken -> viewModel.sendChatMessage(spoken, isVoiceMessage = true) },
                                    onError = { err -> viewModel.notifyMessage(err) },
                                    onNeedSystemFallback = launchSystemSpeechFallback
                                )
                            } else {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FaruGradients.micOrb)
                        .testTag("chat_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.cd_voice_mic),
                        tint = Color.White
                    )
                }
            } else {
                IconButton(
                    onClick = {
                        val toSend = inputText
                        inputText = ""
                        viewModel.sendChatMessage(toSend)
                    },
                    enabled = !isGenerating,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FaruGradients.neonPrimary)
                        .testTag("chat_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_message),
                        tint = Color.White
                    )
                }
            }
        }
    }

    if (showImagePromptDialog) {
        AlertDialog(
            onDismissRequest = { showImagePromptDialog = false },
            containerColor = SurfaceCardElevated,
            title = { Text("Create AI Image", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = imagePromptDraft,
                    onValueChange = { imagePromptDraft = it },
                    placeholder = { Text("e.g. Neon pink glowing heart by a moonlit lake", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = NeonPink
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_image_prompt_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val prompt = imagePromptDraft.trim()
                        if (prompt.isNotBlank()) {
                            imagePromptDraft = ""
                            showImagePromptDialog = false
                            viewModel.generateImageInsideChat(prompt)
                        }
                    }
                ) {
                    Text("Generate", color = NeonPink, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImagePromptDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

private fun quickSmsRepliesFor(style: ConversationStyle): List<String> = when (style) {
    ConversationStyle.ROMANTIC -> listOf(
        "Miss korchilam",
        "Ki korcho jaan?",
        "Tumi khub cute",
        "Kotha bolte ichche korche"
    )
    ConversationStyle.FUNNY -> listOf(
        "Ekta joke bolo na",
        "Boring lagche khub",
        "Ki khobor?",
        "Hasao ektu!"
    )
    ConversationStyle.CARING -> listOf(
        "Mon ta ektu kharap",
        "Aaj khub tired",
        "Ektu shuno na",
        "Khaoa hoyeche?"
    )
    ConversationStyle.FRIENDLY -> listOf(
        "Ki korcho?",
        "Kemon acho aaj?",
        "Golpo koro na",
        "Ki khele?"
    )
    ConversationStyle.SWEET -> listOf(
        "Kemon acho?",
        "Ki korcho?",
        "Khaoa hoyeche?",
        "Miss korchilam"
    )
}

@Composable
private fun ChatEmptyWelcome(onQuickPrompt: (String) -> Unit) {
    val suggestions = listOf(
        "Kemon acho Faru? Aajke tomay khub mone porche",
        "Aajke amar mon ta ektu kharap, ektu kotha bolo",
        "একটা মজার জোক বলো তো!",
        "Ki korcho? Ektu real SMS-er moto kotha bolo"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 22.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FaruAvatar(size = 86.dp, pulse = true, showOnlineDot = true)
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Hey dear! Kemon acho?",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "SMS Mode is ON — I'll text you back in sweet, short, relatable messages just like a real chat.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.forEach { prompt ->
                FaruNeonCard(
                    onClick = { onQuickPrompt(prompt) },
                    cornerRadius = 16.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyLarge,
                        color = GlowingLavender,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: ChatMessage,
    viewModel: FaruViewModel,
    isFirstInGroup: Boolean,
    isLastInGroup: Boolean,
    onSpeak: () -> Unit
) {
    val isUser = message.role == "USER"
    var loadedBitmap by remember(message.localImagePath) { mutableStateOf<Bitmap?>(null) }

    val formattedTime = remember(message.createdAt) {
        val date: Date = message.createdAt?.toDate() ?: return@remember ""
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
    }

    LaunchedEffect(message.localImagePath) {
        val fileName = message.localImagePath
        if (!fileName.isNullOrBlank()) {
            loadedBitmap = viewModel.imageStore.loadBitmap(fileName)
        }
    }

    val bubbleShape = remember(isUser, isFirstInGroup, isLastInGroup) {
        if (isUser) {
            when {
                isFirstInGroup && isLastInGroup -> RoundedCornerShape(20.dp, 6.dp, 20.dp, 20.dp)
                isFirstInGroup -> RoundedCornerShape(20.dp, 6.dp, 8.dp, 20.dp)
                isLastInGroup -> RoundedCornerShape(20.dp, 8.dp, 20.dp, 20.dp)
                else -> RoundedCornerShape(20.dp, 8.dp, 8.dp, 20.dp)
            }
        } else {
            when {
                isFirstInGroup && isLastInGroup -> RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp)
                isFirstInGroup -> RoundedCornerShape(6.dp, 20.dp, 20.dp, 8.dp)
                isLastInGroup -> RoundedCornerShape(8.dp, 20.dp, 20.dp, 20.dp)
                else -> RoundedCornerShape(8.dp, 20.dp, 20.dp, 8.dp)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (isFirstInGroup) 11.dp else 3.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            if (isFirstInGroup) {
                FaruAvatar(size = 34.dp)
                Spacer(Modifier.width(8.dp))
            } else {
                Spacer(Modifier.width(42.dp))
            }
        }
        Column(
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 285.dp)
                    .clip(bubbleShape)
                    .then(
                        if (isUser) Modifier.background(FaruGradients.userBubble)
                        else Modifier
                            .background(SurfaceCardElevated)
                            .border(1.dp, OutlineGlow.copy(alpha = 0.45f), bubbleShape)
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                    if (message.text.isNotBlank()) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
                        )
                    }
                    if (loadedBitmap != null) {
                        Spacer(Modifier.height(8.dp))
                        Image(
                            bitmap = loadedBitmap!!.asImageBitmap(),
                            contentDescription = "Generated AI artwork",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, OutlinePinkGlow, RoundedCornerShape(14.dp))
                        )
                    }
                    if (message.voiceMessage) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = SoftRose,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Voice",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftRose
                            )
                        }
                    }
                }
            }

            if (isUser && isLastInGroup && formattedTime.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 3.dp, end = 4.dp)
                ) {
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = "Seen",
                        tint = SoftRose,
                        modifier = Modifier.size(14.dp)
                    )
                }
            } else if (!isUser && (isLastInGroup || loadedBitmap != null)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = onSpeak) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.cd_speak_message),
                            tint = GlowingLavender,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (formattedTime.isNotBlank()) {
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    if (loadedBitmap != null) {
                        IconButton(onClick = { viewModel.saveBitmapToGallery(loadedBitmap!!) }) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = stringResource(R.string.cd_save_image),
                                tint = GlowingLavender,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { viewModel.shareBitmap(loadedBitmap!!, message.text) }) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.cd_share_image),
                                tint = GlowingLavender,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
