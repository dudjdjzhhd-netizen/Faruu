package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.Conversation
import com.example.data.ConversationStyle
import com.example.data.UiState
import com.example.state.FaruViewModel
import com.example.ui.components.FaruGlowButton
import com.example.ui.components.FaruNeonCard
import com.example.ui.components.FaruTopBar
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.SoftRose
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Past conversations list synced in real time from Firestore.
 */
@Composable
fun HistoryScreen(
    viewModel: FaruViewModel,
    onBack: () -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onStartNewChat: () -> Unit
) {
    BackHandler(onBack = onBack)

    val state by viewModel.conversationsState.collectAsStateWithLifecycle()
    val conversations = (state as? UiState.Success)?.data.orEmpty()
    val currentLocale = LocalLocale.current.platformLocale
    val dateFormatter = remember(currentLocale) {
        SimpleDateFormat("MMM d, h:mm a", currentLocale)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FaruTopBar(
            title = "Chat History",
            subtitle = "${conversations.size} saved conversations",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaruGlowButton(
                    text = "Start New Conversation",
                    icon = Icons.Rounded.AddComment,
                    onClick = onStartNewChat,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "history_new_chat_button"
                )
            }

            if (conversations.isEmpty() && state is UiState.Success) {
                item {
                    FaruNeonCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = CyberBlue,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "No conversations yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Every chat and voice conversation with FARU AI is saved safely in the cloud so you can revisit it anytime.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            items(conversations, key = { it.id }) { conv ->
                val dateLabel = conv.updatedAt?.toDate()?.let { dateFormatter.format(it) } ?: "Just now"
                FaruNeonCard(
                    onClick = { onOpenConversation(conv) },
                    cornerRadius = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_item_${conv.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = null,
                            tint = CyberBlue,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = conv.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (conv.lastMessagePreview.isNotBlank()) {
                                Text(
                                    text = conv.lastMessagePreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "${ConversationStyle.fromRaw(conv.style).label} · ${conv.messageCount} msgs · $dateLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftRose
                            )
                        }
                        IconButton(onClick = { viewModel.deleteConversation(conv.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.cd_delete),
                                tint = ErrorCrimson.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
