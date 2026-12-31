package com.example.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.BuildConfig
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassContainer
import com.example.ui.theme.BrassGold
import com.example.ui.theme.InfoCyan
import com.example.ui.theme.OliveDrab
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMid
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.WalnutBorder
import com.example.ui.theme.WalnutElevated
import com.example.ui.theme.WalnutSurface
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

sealed interface AppUpdatePromptState {
    data object Checking : AppUpdatePromptState
    data class UpdateAvailable(
        val appUpdateInfo: AppUpdateInfo,
        val availableVersionCode: Int,
        val preferredUpdateType: Int
    ) : AppUpdatePromptState
    data class Downloading(val progress: Float?) : AppUpdatePromptState
    data object ReadyToInstall : AppUpdatePromptState
    data object UpToDate : AppUpdatePromptState
    data class StoreFallback(val detailNote: String) : AppUpdatePromptState
}

/**
 * Coordinates Google Play In-App Updates on game launch and on demand, with a clean Play Store
 * fallback when running outside a Google Play installation (such as preview or sideloaded builds).
 */
class AppUpdateCoordinator(
    val showDialog: Boolean,
    val state: AppUpdatePromptState,
    val onOpenPromptAndRecheck: () -> Unit,
    val onDismiss: () -> Unit,
    val onStartUpdate: () -> Unit,
    val onCompleteUpdate: () -> Unit,
    val onOpenPlayStore: () -> Unit,
    val onRecheck: () -> Unit
)

@Composable
fun rememberAppUpdateCoordinator(): AppUpdateCoordinator {
    val context = LocalContext.current
    val appUpdateManager = remember(context) { AppUpdateManagerFactory.create(context) }

    // Ask the player at game launch if they want to update to the latest version.
    var showDialog by rememberSaveable { mutableStateOf(true) }
    var updateState by remember { mutableStateOf<AppUpdatePromptState>(AppUpdatePromptState.Checking) }

    val updateFlowLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_CANCELED) {
            // Player backed out of the Google Play update sheet; keep the game playable.
            showDialog = false
        } else if (result.resultCode != Activity.RESULT_OK) {
            updateState = AppUpdatePromptState.StoreFallback(
                detailNote = "The in-app update could not finish. You can update directly on Google Play."
            )
            showDialog = true
        }
    }

    fun checkForUpdates(resumeStalledOnly: Boolean = false) {
        if (!resumeStalledOnly) {
            updateState = AppUpdatePromptState.Checking
        }
        try {
            appUpdateManager.appUpdateInfo
                .addOnSuccessListener { info ->
                    when {
                        info.installStatus() == InstallStatus.DOWNLOADED -> {
                            updateState = AppUpdatePromptState.ReadyToInstall
                            showDialog = true
                        }
                        info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                            val type = if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                                AppUpdateType.IMMEDIATE
                            } else {
                                AppUpdateType.FLEXIBLE
                            }
                            startPlayUpdateFlow(
                                appUpdateManager = appUpdateManager,
                                info = info,
                                updateType = type,
                                launcher = updateFlowLauncher,
                                onFallback = {
                                    updateState = AppUpdatePromptState.StoreFallback(
                                        detailNote = "Open Google Play to complete updating to the latest version."
                                    )
                                    showDialog = true
                                }
                            )
                        }
                        !resumeStalledOnly && info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE -> {
                            val preferredType = when {
                                info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
                                info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
                                else -> -1
                            }
                            if (preferredType != -1) {
                                updateState = AppUpdatePromptState.UpdateAvailable(
                                    appUpdateInfo = info,
                                    availableVersionCode = info.availableVersionCode(),
                                    preferredUpdateType = preferredType
                                )
                            } else {
                                updateState = AppUpdatePromptState.StoreFallback(
                                    detailNote = "Build #${info.availableVersionCode()} is available on Google Play."
                                )
                            }
                        }
                        !resumeStalledOnly -> {
                            updateState = AppUpdatePromptState.UpToDate
                        }
                    }
                }
                .addOnFailureListener {
                    if (!resumeStalledOnly) {
                        updateState = AppUpdatePromptState.StoreFallback(
                            detailNote = "Tap below to open Google Play and get the latest release of Spade & Wire."
                        )
                    }
                }
        } catch (_: Throwable) {
            if (!resumeStalledOnly) {
                updateState = AppUpdatePromptState.StoreFallback(
                    detailNote = "Tap below to open Google Play and get the latest release of Spade & Wire."
                )
            }
        }
    }

    // Check automatically at launch
    LaunchedEffect(Unit) {
        checkForUpdates(resumeStalledOnly = false)
    }

    // Monitor flexible download progress & completion
    DisposableEffect(appUpdateManager) {
        val listener = InstallStateUpdatedListener { state ->
            when (state.installStatus()) {
                InstallStatus.DOWNLOADING -> {
                    val total = state.totalBytesToDownload()
                    val downloaded = state.bytesDownloaded()
                    val fraction = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                    updateState = AppUpdatePromptState.Downloading(fraction)
                }
                InstallStatus.DOWNLOADED -> {
                    updateState = AppUpdatePromptState.ReadyToInstall
                    showDialog = true
                }
                InstallStatus.FAILED -> {
                    updateState = AppUpdatePromptState.StoreFallback(
                        detailNote = "Download did not complete. Tap below to update directly from Google Play."
                    )
                    showDialog = true
                }
                else -> Unit
            }
        }
        try {
            appUpdateManager.registerListener(listener)
        } catch (_: Throwable) {
            // Safe no-op on environments without Play Core service
        }
        onDispose {
            try {
                appUpdateManager.unregisterListener(listener)
            } catch (_: Throwable) {
                // Safe no-op
            }
        }
    }

    // Resume stalled immediate updates or prompt to finish downloaded flexible updates on resume
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        checkForUpdates(resumeStalledOnly = true)
    }

    val openStore: () -> Unit = {
        openGooglePlayListing(context)
    }

    val startUpdate: () -> Unit = {
        val current = updateState
        if (current is AppUpdatePromptState.UpdateAvailable) {
            startPlayUpdateFlow(
                appUpdateManager = appUpdateManager,
                info = current.appUpdateInfo,
                updateType = current.preferredUpdateType,
                launcher = updateFlowLauncher,
                onFallback = openStore
            )
        } else {
            openStore()
        }
    }

    val completeUpdate: () -> Unit = {
        try {
            appUpdateManager.completeUpdate()
        } catch (_: Throwable) {
            openStore()
        }
    }

    return AppUpdateCoordinator(
        showDialog = showDialog,
        state = updateState,
        onOpenPromptAndRecheck = {
            showDialog = true
            checkForUpdates(resumeStalledOnly = false)
        },
        onDismiss = { showDialog = false },
        onStartUpdate = startUpdate,
        onCompleteUpdate = completeUpdate,
        onOpenPlayStore = openStore,
        onRecheck = { checkForUpdates(resumeStalledOnly = false) }
    )
}

private fun startPlayUpdateFlow(
    appUpdateManager: AppUpdateManager,
    info: AppUpdateInfo,
    updateType: Int,
    launcher: androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>,
    onFallback: () -> Unit
) {
    try {
        val started = appUpdateManager.startUpdateFlowForResult(
            info,
            launcher,
            AppUpdateOptions.newBuilder(updateType).build()
        )
        if (!started) {
            onFallback()
        }
    } catch (_: Throwable) {
        onFallback()
    }
}

fun openGooglePlayListing(context: Context) {
    val packageId = BuildConfig.APPLICATION_ID
    val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageId")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val webIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://play.google.com/store/apps/details?id=$packageId")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(marketIntent)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(webIntent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                "Open Google Play and search for Spade & Wire to install the latest version.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

@Composable
fun LaunchUpdateDialog(
    coordinator: AppUpdateCoordinator
) {
    if (!coordinator.showDialog) return

    val state = coordinator.state
    val currentVersionLabel = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"

    Dialog(onDismissRequest = coordinator.onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = WalnutSurface,
            border = BorderStroke(1.5.dp, BrassGold),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("launch_update_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header badge icon
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrassContainer,
                    border = BorderStroke(1.dp, BrassGold.copy(alpha = 0.7f))
                ) {
                    Icon(
                        imageVector = when (state) {
                            is AppUpdatePromptState.UpToDate -> Icons.Default.CheckCircle
                            is AppUpdatePromptState.ReadyToInstall -> Icons.Default.Download
                            else -> Icons.Default.SystemUpdate
                        },
                        contentDescription = null,
                        tint = when (state) {
                            is AppUpdatePromptState.UpToDate -> OliveDrab
                            is AppUpdatePromptState.ReadyToInstall -> InfoCyan
                            else -> BrassBright
                        },
                        modifier = Modifier
                            .padding(10.dp)
                            .size(28.dp)
                    )
                }

                Text(
                    text = when (state) {
                        is AppUpdatePromptState.Checking -> "CHECKING FOR UPDATES"
                        is AppUpdatePromptState.UpdateAvailable -> "UPDATE AVAILABLE"
                        is AppUpdatePromptState.Downloading -> "DOWNLOADING UPDATE"
                        is AppUpdatePromptState.ReadyToInstall -> "UPDATE READY TO INSTALL"
                        is AppUpdatePromptState.UpToDate -> "UPDATE TO LATEST VERSION?"
                        is AppUpdatePromptState.StoreFallback -> "UPDATE TO LATEST VERSION?"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = BrassBright,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WalnutElevated,
                    border = BorderStroke(1.dp, WalnutBorder)
                ) {
                    Text(
                        text = "Installed: $currentVersionLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = ParchmentMid,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                when (state) {
                    is AppUpdatePromptState.Checking -> {
                        Text(
                            text = "Checking Google Play for a newer version of Spade & Wire...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ParchmentMid,
                            textAlign = TextAlign.Center
                        )
                        CircularProgressIndicator(
                            color = BrassBright,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        OutlinedButton(
                            onClick = coordinator.onDismiss,
                            border = BorderStroke(1.dp, WalnutBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_skip_button")
                        ) {
                            Text("CONTINUE TO GAME", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                        }
                    }

                    is AppUpdatePromptState.UpdateAvailable -> {
                        Text(
                            text = "A newer release (Build #${state.availableVersionCode}) is ready on Google Play. Would you like to update now before starting your battle?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ParchmentLight,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = coordinator.onStartUpdate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrassGold,
                                contentColor = SepiaInk
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_now_button")
                        ) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("UPDATE NOW", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = coordinator.onDismiss,
                            border = BorderStroke(1.dp, WalnutBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_later_button")
                        ) {
                            Text("NOT NOW · PLAY CURRENT", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                        }
                    }

                    is AppUpdatePromptState.Downloading -> {
                        val pctText = state.progress?.let { "${(it * 100).toInt()}%" } ?: "Downloading..."
                        Text(
                            text = "Downloading the latest version from Google Play ($pctText). You can keep playing while it downloads.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ParchmentMid,
                            textAlign = TextAlign.Center
                        )
                        if (state.progress != null) {
                            LinearProgressIndicator(
                                progress = { state.progress },
                                color = BrassGold,
                                trackColor = WalnutElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        } else {
                            LinearProgressIndicator(
                                color = BrassGold,
                                trackColor = WalnutElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = coordinator.onDismiss,
                            border = BorderStroke(1.dp, WalnutBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_continue_downloading_button")
                        ) {
                            Text("PLAY WHILE DOWNLOADING", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                        }
                    }

                    is AppUpdatePromptState.ReadyToInstall -> {
                        Text(
                            text = "The latest version of Spade & Wire has downloaded and is ready to install. Restart now to apply the update?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ParchmentLight,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = coordinator.onCompleteUpdate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrassGold,
                                contentColor = SepiaInk
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_restart_install_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("RESTART & INSTALL", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = coordinator.onDismiss,
                            border = BorderStroke(1.dp, WalnutBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_later_button")
                        ) {
                            Text("LATER", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                        }
                    }

                    is AppUpdatePromptState.UpToDate -> {
                        Text(
                            text = "You appear to have the latest version installed. Would you like to open Google Play to check for any new releases or continue straight to the battlefield?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ParchmentMid,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = coordinator.onOpenPlayStore,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrassGold,
                                contentColor = SepiaInk
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_open_play_button")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("UPDATE VIA GOOGLE PLAY", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = coordinator.onDismiss,
                            border = BorderStroke(1.dp, WalnutBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_play_now_button")
                        ) {
                            Text("PLAY NOW", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                        }
                    }

                    is AppUpdatePromptState.StoreFallback -> {
                        Text(
                            text = "Would you like to update Spade & Wire to the latest version before playing?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ParchmentLight,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = state.detailNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = ParchmentMuted,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = coordinator.onOpenPlayStore,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrassGold,
                                contentColor = SepiaInk
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_open_play_button")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("UPDATE ON GOOGLE PLAY", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = coordinator.onRecheck,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_recheck_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = BrassBright, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("RECHECK", style = MaterialTheme.typography.labelMedium, color = BrassBright)
                            }
                            OutlinedButton(
                                onClick = coordinator.onDismiss,
                                border = BorderStroke(1.dp, WalnutBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_later_button")
                            ) {
                                Text("NOT NOW", style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                            }
                        }
                    }
                }
            }
        }
    }
}
