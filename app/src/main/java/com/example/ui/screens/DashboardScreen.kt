package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ConversationStyle
import com.example.data.UserProfile
import com.example.ui.components.FaruAvatar
import com.example.ui.components.FaruNeonCard
import com.example.ui.theme.BrightAmethyst
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.FaruGradients
import com.example.ui.theme.GlowingLavender
import com.example.ui.theme.NeonPink
import com.example.ui.theme.OutlinePinkGlow
import com.example.ui.theme.PacificoFontFamily
import com.example.ui.theme.SoftRose
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Premium Dashboard matching the center phone layout in the FARU AI reference image.
 */
@Composable
fun DashboardScreen(
    userDisplayName: String,
    profile: UserProfile?,
    memoryCount: Int,
    conversationCount: Int,
    onOpenChat: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenImageGen: () -> Unit,
    onOpenDocReader: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val firstName = (profile?.nickname?.takeIf { it.isNotBlank() } ?: userDisplayName)
        .substringBefore(" ")
        .ifBlank { "Friend" }
    val activeStyle = ConversationStyle.fromRaw(profile?.preferredStyle)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Greeting header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FaruAvatar(size = 52.dp, pulse = true, showOnlineDot = true)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Hello, $firstName",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.WavingHand,
                            contentDescription = null,
                            tint = Color(0xFFFFD166),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Welcome back to FARU AI",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = NeonPink,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x33B66DFF))
                        .testTag("dashboard_style_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Personality mode",
                        tint = SoftRose,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Hero Banner: "Dream Big... I'm here for you" with portrait
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(FaruGradients.heroBanner)
                    .border(1.5.dp, OutlinePinkGlow, RoundedCornerShape(24.dp))
                    .testTag("dashboard_hero_banner")
            ) {
                Image(
                    painter = painterResource(id = R.drawable.faru_avatar),
                    contentDescription = stringResource(R.string.cd_faru_avatar),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(176.dp)
                        .align(Alignment.CenterEnd)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0f to Color(0xFF280B4D),
                                0.45f to Color(0xE8361066),
                                0.68f to Color(0x555E1778),
                                1f to Color.Transparent
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(start = 20.dp, top = 18.dp, bottom = 18.dp, end = 140.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.brand_hero_quote),
                        fontFamily = PacificoFontFamily,
                        fontSize = 21.sp,
                        lineHeight = 28.sp,
                        color = Color.White
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x55FF2EA6))
                            .border(1.dp, NeonPink.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${activeStyle.label} Mode",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 2x3 Feature Tile Grid matching the reference dashboard
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DashboardTile(
                        title = stringResource(R.string.tile_chat_title),
                        subtitle = stringResource(R.string.tile_chat_subtitle),
                        icon = Icons.Rounded.ChatBubble,
                        iconTint = CyberBlue,
                        testTag = "tile_ai_chat",
                        onClick = onOpenChat,
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTile(
                        title = stringResource(R.string.tile_voice_title),
                        subtitle = stringResource(R.string.tile_voice_subtitle),
                        icon = Icons.Rounded.Mic,
                        iconTint = Color(0xFF60A5FA),
                        testTag = "tile_voice_assistant",
                        onClick = onOpenVoice,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DashboardTile(
                        title = stringResource(R.string.tile_image_title),
                        subtitle = stringResource(R.string.tile_image_subtitle),
                        icon = Icons.Rounded.Image,
                        iconTint = NeonPink,
                        testTag = "tile_image_generator",
                        onClick = onOpenImageGen,
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTile(
                        title = stringResource(R.string.tile_doc_title),
                        subtitle = stringResource(R.string.tile_doc_subtitle),
                        icon = Icons.Rounded.Description,
                        iconTint = SoftRose,
                        testTag = "tile_document_reader",
                        onClick = onOpenDocReader,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DashboardTile(
                        title = stringResource(R.string.tile_memory_title),
                        subtitle = if (memoryCount > 0) "$memoryCount Saved" else stringResource(R.string.tile_memory_subtitle),
                        icon = Icons.Rounded.Psychology,
                        iconTint = BrightAmethyst,
                        testTag = "tile_personal_memory",
                        onClick = onOpenMemory,
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTile(
                        title = stringResource(R.string.tile_history_title),
                        subtitle = if (conversationCount > 0) "$conversationCount Chats" else stringResource(R.string.tile_history_subtitle),
                        icon = Icons.Rounded.History,
                        iconTint = CyberBlue,
                        testTag = "tile_chat_history",
                        onClick = onOpenHistory,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Bengali/Banglish conversation starter chip
        item {
            FaruNeonCard(
                onClick = onOpenChat,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_quick_chat_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(NeonPink, ElectricViolet))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kemon acho aajke?",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Tap to start chatting with FARU AI in Bengali or Banglish",
                            style = MaterialTheme.typography.bodySmall,
                            color = GlowingLavender
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FaruNeonCard(
        modifier = modifier
            .height(126.dp)
            .testTag(testTag),
        cornerRadius = 20.dp,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconTint.copy(alpha = 0.16f))
                    .border(1.dp, iconTint.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
