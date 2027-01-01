package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.SavedGameRepository
import com.example.data.authStateFlow
import com.example.data.signOutCommander
import com.example.game.EntrenchedViewModel
import com.example.ui.EntrenchedApp
import com.example.ui.components.AuthScreen
import com.example.ui.components.LaunchUpdateDialog
import com.example.ui.components.rememberAppUpdateCoordinator
import com.example.ui.theme.EntrenchedTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            EntrenchedTheme {
                EntrenchedRoot()
            }
        }
    }
}

@Composable
fun EntrenchedRoot() {
    val rootContext = LocalContext.current
    val auth = remember(rootContext) {
        if (FirebaseApp.getApps(rootContext).isNotEmpty()) Firebase.auth else null
    }
    val currentUser by remember(auth) {
        auth?.authStateFlow() ?: flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    var isPlaytestGuest by rememberSaveable { mutableStateOf(true) }
    val updateCoordinator = rememberAppUpdateCoordinator()

    val user = currentUser
    if (user == null && !isPlaytestGuest) {
        AuthScreen(
            onAuthSuccess = { /* authStateFlow emits the signed-in FirebaseUser */ },
            onContinuePlaytest = { isPlaytestGuest = true }
        )
    } else {
        val sessionKey = user?.uid ?: "playtest_guest"
        key(sessionKey) {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val credentialManager = remember(context) { CredentialManager.create(context) }

            val vmFactory = remember(sessionKey) {
                viewModelFactory {
                    initializer {
                        if (user != null) {
                            val app = this[APPLICATION_KEY] as Application
                            val dbId = app.getString(R.string.firestore_database_id)
                            val firestore = FirebaseFirestore.getInstance(dbId)
                            EntrenchedViewModel(
                                savedGameRepository = SavedGameRepository(firestore),
                                currentUserId = user.uid
                            )
                        } else {
                            // Offline playtest mode: zero Firestore reads or writes
                            EntrenchedViewModel(
                                savedGameRepository = null,
                                currentUserId = null
                            )
                        }
                    }
                }
            }
            val vm: EntrenchedViewModel = viewModel(key = sessionKey, factory = vmFactory)
            EntrenchedApp(
                viewModel = vm,
                isPlaytestMode = user == null,
                commanderName = user?.displayName ?: user?.email.orEmpty(),
                onCheckForUpdates = updateCoordinator.onOpenPromptAndRecheck,
                onSignOutOrSignIn = {
                    if (user != null) {
                        isPlaytestGuest = false
                        signOutCommander(credentialManager, scope)
                    } else {
                        isPlaytestGuest = false
                    }
                }
            )
        }
    }

    // Launch update prompt (and flexible download ready-to-install prompt)
    LaunchUpdateDialog(coordinator = updateCoordinator)
}
