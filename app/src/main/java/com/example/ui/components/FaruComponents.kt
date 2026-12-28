package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DeepPlum
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.FaruGradients
import com.example.ui.theme.GlowingLavender
import com.example.ui.theme.HotMagenta
import com.example.ui.theme.NeonPink
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.SoftRose
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VoidObsidian

/**
 * Full-screen atmospheric dark purple & neon pink radial backdrop.
 */
@Composable
fun FaruAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FaruGradients.screenBackground)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x38FF2EA6), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                    radius = size.width * 0.72f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.08f),
                radius = size.width * 0.72f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x338B3DFF), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.42f),
                    radius = size.width * 0.65f
                ),
                center = Offset(size.width * 0.12f, size.height * 0.42f),
                radius = size.width * 0.65f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x28D946EF), Color.Transparent),
                    center = Offset(size.width * 0.55f, size.height * 0.92f),
                    radius = size.width * 0.7f
                ),
                center = Offset(size.width * 0.55f, size.height * 0.92f),
                radius = size.width * 0.7f
            )
        }
        content()
    }
}

/**
 * Circular glowing avatar featuring the provided FARU AI portrait.
 */
@Composable
fun FaruAvatar(
    size: Dp = 44.dp,
    pulse: Boolean = false,
    showOnlineDot: Boolean = false,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "avatar_pulse")
    val glowScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (pulse) 1.07f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_scale"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (pulse) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .scale(glowScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(NeonPink.copy(alpha = 0.55f), Color.Transparent)
                        )
                    )
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .border(2.dp, FaruGradients.neonPinkToPurple, CircleShape)
                .padding(2.dp)
                .clip(CircleShape)
        ) {
            Image(
                painter = painterResource(id = R.drawable.faru_avatar),
                contentDescription = stringResource(R.string.cd_faru_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.27f).dp.coerceIn(10.dp, 16.dp))
                    .clip(CircleShape)
                    .background(VoidObsidian)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(OnlineEmerald)
            )
        }
    }
}

/**
 * Glowing gradient primary action button (min 50.dp tall for comfortable touch targets).
 */
@Composable
fun FaruGlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    testTag: String = "glow_button"
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(26.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = SurfaceCard.copy(alpha = 0.5f),
            contentColor = Color.White,
            disabledContentColor = TextMuted
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .height(52.dp)
            .shadow(
                elevation = if (enabled) 12.dp else 0.dp,
                shape = RoundedCornerShape(26.dp),
                ambientColor = NeonPink.copy(alpha = 0.55f),
                spotColor = ElectricViolet.copy(alpha = 0.7f)
            )
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = if (enabled) FaruGradients.neonPinkToPurple
                    else Brush.horizontalGradient(listOf(SurfaceCard, SurfaceCard)),
                    shape = RoundedCornerShape(26.dp)
                )
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Glassmorphic neon-bordered surface card used across dashboard and feature screens.
 */
@Composable
fun FaruNeonCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    borderBrush: Brush = FaruGradients.cardBorderGlow,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = NeonPink.copy(alpha = 0.3f)),
            onClick = onClick
        )
    } else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .background(FaruGradients.tileSurface, shape)
            .border(1.dp, borderBrush, shape)
            .then(clickMod)
    ) {
        content()
    }
}

/**
 * Standard top app bar with back button (48.dp touch target) and optional trailing actions.
 */
@Composable
fun FaruTopBar(
    title: String,
    subtitle: String? = null,
    showAvatar: Boolean = false,
    showOnlineDot: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("top_bar_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = TextPrimary
                )
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        if (showAvatar) {
            FaruAvatar(size = 40.dp, showOnlineDot = showOnlineDot)
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showOnlineDot) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(OnlineEmerald)
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (showOnlineDot) OnlineEmerald else GlowingLavender
                    )
                }
            }
        }
        actions()
    }
}

enum class BottomNavTab(val labelRes: Int, val testTag: String) {
    HOME(R.string.nav_home, "nav_tab_home"),
    HISTORY(R.string.nav_history, "nav_tab_history"),
    MEMORY(R.string.nav_memory, "nav_tab_memory"),
    SETTINGS(R.string.nav_settings, "nav_tab_settings")
}

/**
 * Custom bottom navigation bar matching the reference design with a raised glowing Mic button.
 * Explicitly applies navigationBars inset padding so gesture/3-button bars never clip labels.
 */
@Composable
fun FaruBottomBar(
    activeTab: BottomNavTab,
    onSelectTab: (BottomNavTab) -> Unit,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xE6140826),
            border = BorderStroke(1.dp, OutlineGlow.copy(alpha = 0.55f)),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                BottomNavItem(
                    tab = BottomNavTab.HOME,
                    selected = activeTab == BottomNavTab.HOME,
                    selectedIcon = Icons.Rounded.Home,
                    unselectedIcon = Icons.Outlined.Home,
                    onClick = { onSelectTab(BottomNavTab.HOME) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    tab = BottomNavTab.HISTORY,
                    selected = activeTab == BottomNavTab.HISTORY,
                    selectedIcon = Icons.Rounded.History,
                    unselectedIcon = Icons.Outlined.History,
                    onClick = { onSelectTab(BottomNavTab.HISTORY) },
                    modifier = Modifier.weight(1f)
                )
                // Spacer for raised center mic orb
                Spacer(modifier = Modifier.width(68.dp))
                BottomNavItem(
                    tab = BottomNavTab.MEMORY,
                    selected = activeTab == BottomNavTab.MEMORY,
                    selectedIcon = Icons.Rounded.Psychology,
                    unselectedIcon = Icons.Outlined.Psychology,
                    onClick = { onSelectTab(BottomNavTab.MEMORY) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    tab = BottomNavTab.SETTINGS,
                    selected = activeTab == BottomNavTab.SETTINGS,
                    selectedIcon = Icons.Rounded.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    onClick = { onSelectTab(BottomNavTab.SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Raised center glowing Voice Assistant button
        Box(
            modifier = Modifier
                .offset(y = (-16).dp)
                .size(64.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(NeonPink.copy(alpha = 0.55f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .shadow(16.dp, CircleShape, ambientColor = NeonPink, spotColor = ElectricViolet)
                    .clip(CircleShape)
                    .background(FaruGradients.micOrb)
                    .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = Color.White),
                        onClick = onMicClick
                    )
                    .testTag("bottom_bar_mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.cd_voice_mic),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    tab: BottomNavTab,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = NeonPink.copy(alpha = 0.3f)),
                onClick = onClick
            )
            .testTag(tab.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = stringResource(tab.labelRes),
            tint = if (selected) NeonPink else TextMuted,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = if (selected) SoftRose else TextMuted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * Animated typing indicator dots for AI streaming state.
 */
@Composable
fun TypingDotsIndicator(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(550, delayMillis = index * 160),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_$index"
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(NeonPink.copy(alpha = alpha))
            )
        }
    }
}

/**
 * Animated multi-bar waveform for the Voice Assistant listening/speaking states.
 */
@Composable
fun VoiceWaveform(
    active: Boolean,
    color: Color = NeonPink,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    Row(
        modifier = modifier.height(36.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val heights = listOf(0.45f, 0.9f, 0.65f, 1.0f, 0.7f, 0.85f, 0.4f)
        heights.forEachIndexed { index, maxRatio ->
            val anim by transition.animateFloat(
                initialValue = 0.22f,
                targetValue = if (active) maxRatio else 0.22f,
                animationSpec = infiniteRepeatable(
                    animation = tween(380 + index * 70, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "bar_$index"
            )
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height((34f * anim).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(color, HotMagenta.copy(alpha = 0.7f), ElectricViolet)
                        )
                    )
            )
        }
    }
}
