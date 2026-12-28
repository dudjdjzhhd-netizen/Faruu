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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.UiState
import com.example.state.FaruViewModel
import com.example.ui.components.FaruGlowButton
import com.example.ui.components.FaruNeonCard
import com.example.ui.components.FaruTopBar
import com.example.ui.theme.BrightAmethyst
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.GlowingLavender
import com.example.ui.theme.NeonPink
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.SoftRose
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceCardElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Personal Memory screen: facts & preferences synced to Firestore and automatically
 * injected into FARU AI's conversation context!
 */
@Composable
fun MemoryScreen(
    viewModel: FaruViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val memories = (memoriesState as? UiState.Success)?.data.orEmpty()

    var showEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MemoryItem?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        FaruTopBar(
            title = "Personal Memory",
            subtitle = "Facts FARU AI remembers about you",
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
                    text = "Add New Memory",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        editingItem = null
                        showEditor = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "add_memory_button"
                )
            }

            if (memories.isEmpty() && memoriesState is UiState.Success) {
                item {
                    FaruNeonCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Psychology,
                                contentDescription = null,
                                tint = BrightAmethyst,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Teach FARU about you",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Save your favorite songs, birthday, goals, or inside jokes so FARU remembers them in every conversation.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            items(memories, key = { it.id }) { item ->
                FaruNeonCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.toggleMemoryPinned(item) }) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = stringResource(R.string.cd_pin),
                                    tint = if (item.pinned) NeonPink else TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingItem = item
                                    showEditor = true
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit memory",
                                    tint = GlowingLavender,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { viewModel.deleteMemory(item.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.cd_delete),
                                    tint = ErrorCrimson.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = item.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = MemoryCategory.fromRaw(item.category).label + if (item.pinned) " · Pinned" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftRose
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        MemoryEditorDialog(
            initial = editingItem,
            onDismiss = { showEditor = false },
            onSave = { title, content, category, pinned ->
                val current = editingItem
                if (current == null) {
                    viewModel.addMemory(title, content, category, pinned)
                } else {
                    viewModel.updateMemory(current.id, title, content, category, pinned)
                }
                showEditor = false
            }
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: MemoryItem?,
    onDismiss: () -> Unit,
    onSave: (String, String, MemoryCategory, Boolean) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember(initial) { mutableStateOf(initial?.content.orEmpty()) }
    var category by remember(initial) { mutableStateOf(MemoryCategory.fromRaw(initial?.category)) }
    var pinned by remember(initial) { mutableStateOf(initial?.pinned ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCardElevated,
        title = {
            Text(
                text = if (initial == null) "Add Memory" else "Edit Memory",
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text("Title (e.g. Favorite drink)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceCard,
                        unfocusedContainerColor = SurfaceCard,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = NeonPink
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_title_input")
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it.take(600) },
                    label = { Text("What should FARU remember?") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceCard,
                        unfocusedContainerColor = SurfaceCard,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = NeonPink
                    ),
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_content_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MemoryCategory.entries) { cat ->
                        val selected = cat == category
                        FilterChip(
                            selected = selected,
                            onClick = { category = cat },
                            label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = pinned,
                        onCheckedChange = { pinned = it },
                        colors = CheckboxDefaults.colors(checkedColor = NeonPink)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Pin so FARU always remembers", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (title.isNotBlank() && content.isNotBlank()) {
                        onSave(title, content, category, pinned)
                    }
                },
                modifier = Modifier.testTag("memory_save_button")
            ) {
                Text("Save", color = NeonPink, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
