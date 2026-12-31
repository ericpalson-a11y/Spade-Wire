package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import com.example.data.SavedGameSlot
import com.example.data.attemptAutoSignIn
import com.example.data.onGoogleSignInClicked
import com.example.game.SavedGamesUiState
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassContainer
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMid
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.WalnutBorder
import com.example.ui.theme.WalnutDeep
import com.example.ui.theme.WalnutElevated
import com.example.ui.theme.WalnutSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onContinuePlaytest: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isCheckingAuto by remember { mutableStateOf(true) }
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingAuto = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingAuto = false
            },
            scope = scope
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF282018), WalnutDeep, Color(0xFF120F0C))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 440.dp),
            shape = RoundedCornerShape(18.dp),
            color = WalnutSurface,
            border = BorderStroke(1.5.dp, BrassGold)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "WAR OFFICE ARCHIVES",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrassGold
                )
                Text(
                    text = "SPADE & WIRE",
                    style = MaterialTheme.typography.displayLarge,
                    color = ParchmentLight,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Sign in with Google to save ongoing trench campaigns to the cloud and resume battles from any device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ParchmentMid,
                    textAlign = TextAlign.Center
                )

                if (errorMessage != null) {
                    Surface(
                        color = CrimsonAlert.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CrimsonAlert)
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = ParchmentLight,
                            modifier = Modifier.padding(10.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = {
                        errorMessage = null
                        isSigningIn = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isSigningIn = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isSigningIn = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isSigningIn = false
                            }
                        )
                    },
                    enabled = !isSigningIn && !isCheckingAuto,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrassGold,
                        contentColor = SepiaInk
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 15.dp, horizontal = 20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("google_sign_in_button")
                ) {
                    if (isSigningIn || isCheckingAuto) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = SepiaInk,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isCheckingAuto) "VERIFYING ORDERS..." else "SIGNING IN...",
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Text(
                            text = "SIGN IN WITH GOOGLE",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                OutlinedButton(
                    onClick = onContinuePlaytest,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, BrassGold.copy(alpha = 0.85f)),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playtest_offline_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = BrassBright)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ENTER TEST MODE (NO SIGN-IN)",
                        style = MaterialTheme.typography.labelLarge,
                        color = BrassBright
                    )
                }

                Text(
                    text = "Test Mode runs locally without Google Sign-In — ideal for previewing and playtesting.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ParchmentMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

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
                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = BrassGold)
                Text(if (isPlaytestMode) "SAVE OPERATION (LOCAL)" else "SAVE OPERATION")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isPlaytestMode) {
                        "Playtest Mode: saves this battle locally for your current session. Sign in with Google on a device for cloud sync."
                    } else {
                        "Store the full 271-hex battlefield, squad dice, trenches, flares, and cycle clock in your cloud War Office archive."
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
    val formatter = remember { SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()) }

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
                                    val dateText = (slot.updatedAt ?: slot.createdAt)
                                        ?.toDate()
                                        ?.let { formatter.format(it) }
                                        ?: formatter.format(Date())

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
