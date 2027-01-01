package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SavedGameSlot
import com.example.game.SavedGamesUiState
import com.example.platform.AppPlatform
import com.example.platform.formatSaveTime
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMid
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.WalnutBorder
import com.example.ui.theme.WalnutElevated
import com.example.ui.theme.WalnutSurface

@Composable
fun SaveGameDialog(
    initialTitle: String,
    hasExistingSlot: Boolean,
    isSaving: Boolean,
    isPlaytestMode: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (title: String, overwriteExisting: Boolean) -> Unit
) {
    var saveTitle by remember(initialTitle) { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = WalnutSurface,
        titleContentColor = BrassBright,
        textContentColor = ParchmentLight,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (AppPlatform.supportsAccounts) Icons.Default.CloudUpload else Icons.Default.Save, contentDescription = null, tint = BrassGold)
                Text(if (isPlaytestMode) "SAVE OPERATION (LOCAL)" else "SAVE OPERATION")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isPlaytestMode) {
                        "Playtest Mode: saves this battle locally for your current session. Sign in with Google on a device for cloud sync."
                    } else {
                        AppPlatform.saveDescription
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ParchmentMid
                )
                OutlinedTextField(
                    value = saveTitle,
                    onValueChange = { if (it.length <= 80) saveTitle = it },
                    label = { Text("Operation Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrassGold,
                        unfocusedBorderColor = WalnutBorder,
                        focusedLabelColor = BrassBright,
                        unfocusedLabelColor = ParchmentMuted,
                        focusedTextColor = ParchmentLight,
                        unfocusedTextColor = ParchmentLight
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_game_title_input")
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasExistingSlot) {
                    OutlinedButton(
                        onClick = { onSave(saveTitle, false) },
                        enabled = !isSaving && saveTitle.isNotBlank(),
                        modifier = Modifier.testTag("save_as_new_button")
                    ) {
                        Text("SAVE NEW")
                    }
                }
                Button(
                    onClick = { onSave(saveTitle, hasExistingSlot) },
                    enabled = !isSaving && saveTitle.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                    modifier = Modifier.testTag("confirm_save_game_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = SepiaInk, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (hasExistingSlot) "OVERWRITE" else "SAVE GAME")
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isSaving
            ) {
                Text("CANCEL")
            }
        }
    )
}

@Composable
fun LoadSavedGamesDialog(
    savedGamesState: SavedGamesUiState,
    isLoadingBattle: Boolean,
    isPlaytestMode: Boolean = false,
    onDismiss: () -> Unit,
    onLoadSlot: (SavedGameSlot) -> Unit,
    onDeleteSlot: (SavedGameSlot) -> Unit
) {
    Dialog(
        onDismissRequest = { if (!isLoadingBattle) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 580.dp),
            shape = RoundedCornerShape(16.dp),
            color = WalnutSurface,
            border = BorderStroke(1.5.dp, BrassGold)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = BrassGold)
                        Text(
                            text = if (isPlaytestMode) "LOCAL PLAYTEST SAVES" else "SAVED OPERATIONS",
                            style = MaterialTheme.typography.titleLarge,
                            color = BrassBright
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_saved_games_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close saved games", tint = ParchmentLight)
                    }
                }
                HorizontalDivider(color = WalnutBorder)
                Spacer(modifier = Modifier.height(10.dp))

                when (savedGamesState) {
                    is SavedGamesUiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = BrassGold)
                        }
                    }

                    is SavedGamesUiState.Error -> {
                        Text(
                            text = savedGamesState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CrimsonAlert,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    is SavedGamesUiState.Success -> {
                        if (savedGamesState.saves.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Save,
                                    contentDescription = null,
                                    tint = ParchmentMuted,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "No saved battles yet.",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ParchmentLight
                                )
                                Text(
                                    text = "Tap the Save button during any battle to preserve your trenches and troops.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ParchmentMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                items(savedGamesState.saves, key = { it.id }) { slot ->
                                    val dateText = formatSaveTime(slot.updatedAt ?: slot.createdAt)

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = WalnutElevated,
                                        border = BorderStroke(1.dp, WalnutBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = slot.title.ifBlank { "Saved Operation" },
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = BrassBright,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = slot.summaryLine,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = ParchmentMid,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Saved $dateText",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ParchmentMuted
                                                )
                                            }
                                            Button(
                                                onClick = { onLoadSlot(slot) },
                                                enabled = !isLoadingBattle,
                                                colors = ButtonDefaults.buttonColors(containerColor = BrassGold, contentColor = SepiaInk),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier.testTag("load_slot_${slot.id}")
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("LOAD", style = MaterialTheme.typography.labelMedium)
                                            }
                                            IconButton(
                                                onClick = { onDeleteSlot(slot) },
                                                enabled = !isLoadingBattle,
                                                modifier = Modifier.testTag("delete_slot_${slot.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Delete saved game",
                                                    tint = CrimsonAlert,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
