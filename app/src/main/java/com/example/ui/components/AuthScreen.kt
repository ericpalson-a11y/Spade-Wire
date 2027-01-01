package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.attemptAutoSignIn
import com.example.data.onGoogleSignInClicked
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMid
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.WalnutDeep
import com.example.ui.theme.WalnutSurface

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
