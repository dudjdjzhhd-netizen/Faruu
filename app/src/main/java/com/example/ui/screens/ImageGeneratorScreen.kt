package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.GeneratedImageRecord
import com.example.data.ImageAspectRatioOption
import com.example.data.UiState
import com.example.state.FaruViewModel
import com.example.state.ImageGenUiState
import com.example.ui.components.FaruGlowButton
import com.example.ui.components.FaruNeonCard
import com.example.ui.components.FaruTopBar
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.GlowingLavender
import com.example.ui.theme.NeonPink
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.OutlinePinkGlow
import com.example.ui.theme.SoftRose
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * AI Image Generator powered by Firebase AI Logic (`gemini-nano-banana-2.1`).
 * Displays genuine error states (e.g. billing required) without mock fallback drawings.
 */
@Composable
fun ImageGeneratorScreen(
    viewModel: FaruViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val imageGenState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val historyState by viewModel.generatedImagesState.collectAsStateWithLifecycle()
    var promptText by remember { mutableStateOf("") }
    var selectedRatio by remember { mutableStateOf(ImageAspectRatioOption.SQUARE_1_1) }

    val records = (historyState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        FaruTopBar(
            title = "Image Generator",
            subtitle = "Powered by Gemini AI",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 32.dp, top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FaruNeonCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Describe your dream image",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = promptText,
                            onValueChange = { promptText = it },
                            placeholder = {
                                Text(
                                    "A romantic couple under cherry blossoms with a glowing neon purple heart over a lake...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceCard,
                                unfocusedContainerColor = SurfaceCard,
                                focusedBorderColor = NeonPink,
                                unfocusedBorderColor = OutlineGlow.copy(alpha = 0.45f),
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(16.dp),
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("image_gen_prompt_input")
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ImageAspectRatioOption.entries.forEach { ratio ->
                                val selected = ratio == selectedRatio
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedRatio = ratio },
                                    label = { Text(ratio.label, style = MaterialTheme.typography.labelSmall) },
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
                                    modifier = Modifier.testTag("ratio_chip_${ratio.name.lowercase()}")
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        FaruGlowButton(
                            text = if (imageGenState is ImageGenUiState.Loading) "Creating..." else "Generate Image",
                            icon = Icons.Rounded.AutoAwesome,
                            enabled = imageGenState !is ImageGenUiState.Loading && promptText.isNotBlank(),
                            onClick = { viewModel.generateStandaloneImage(promptText, selectedRatio) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "generate_image_button"
                        )
                    }
                }
            }

            // Active generation preview / loading / real error surface
            item {
                FaruNeonCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when (val state = imageGenState) {
                            is ImageGenUiState.Idle -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Image,
                                        contentDescription = null,
                                        tint = SoftRose.copy(alpha = 0.7f),
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Your generated artwork will appear here",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            is ImageGenUiState.Loading -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 32.dp)
                                ) {
                                    CircularProgressIndicator(color = NeonPink, strokeWidth = 3.dp)
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = "Painting your image with Gemini (usually 20-60s)...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = GlowingLavender,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            is ImageGenUiState.Success -> {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(
                                        bitmap = state.bitmap.asImageBitmap(),
                                        contentDescription = state.prompt,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .border(1.dp, OutlinePinkGlow, RoundedCornerShape(16.dp))
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        TextButton(
                                            onClick = { viewModel.saveBitmapToGallery(state.bitmap) },
                                            modifier = Modifier.testTag("save_generated_image_button")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, tint = SoftRose, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save", color = SoftRose)
                                        }
                                        TextButton(
                                            onClick = { viewModel.shareBitmap(state.bitmap, state.prompt) },
                                            modifier = Modifier.testTag("share_generated_image_button")
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = null, tint = SoftRose, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Share", color = SoftRose)
                                        }
                                        TextButton(
                                            onClick = { viewModel.generateStandaloneImage(state.prompt, selectedRatio) },
                                            modifier = Modifier.testTag("regenerate_image_button")
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = NeonPink, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Regenerate", color = NeonPink)
                                        }
                                    }
                                }
                            }
                            is ImageGenUiState.Error -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 18.dp)
                                ) {
                                    Text(
                                        text = "Could not generate image",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ErrorCrimson,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFFFD6E4),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (records.isNotEmpty()) {
                item {
                    Text(
                        text = "Recent Creations",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(records, key = { it.id }) { record ->
                    GeneratedImageHistoryCard(record = record, viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun GeneratedImageHistoryCard(
    record: GeneratedImageRecord,
    viewModel: FaruViewModel
) {
    var bitmap by remember(record.localFileName) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(record.localFileName) {
        bitmap = viewModel.imageStore.loadBitmap(record.localFileName)
    }

    FaruNeonCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = record.prompt,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, OutlineGlow, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, tint = TextMuted)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = ImageAspectRatioOption.fromRaw(record.aspectRatio).label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            if (bitmap != null) {
                IconButton(onClick = { viewModel.saveBitmapToGallery(bitmap!!) }) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.cd_save_image),
                        tint = GlowingLavender,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(onClick = { viewModel.deleteGeneratedImage(record) }) {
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
