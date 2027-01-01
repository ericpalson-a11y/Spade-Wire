package com.example

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.SavedGameRepository
import com.example.game.EntrenchedViewModel
import com.example.platform.BackNavigation
import com.example.platform.loadFonts
import com.example.ui.EntrenchedApp
import com.example.ui.theme.EntrenchedTheme
import kotlinx.browser.document
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    MainScope().launch {
        loadFonts()
        document.getElementById("loading")?.remove()
        BackNavigation.install()
        val saves = SavedGameRepository()
        ComposeViewport(document.getElementById("game")!!) {
            EntrenchedTheme {
                EntrenchedApp(
                    viewModel = viewModel { EntrenchedViewModel(saves, currentUserId = "browser") },
                    isPlaytestMode = false,
                    commanderName = "",
                    onCheckForUpdates = {},
                    onSignOutOrSignIn = {}
                )
            }
        }
    }
}
