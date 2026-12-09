package com.nb.downloader

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nb.downloader.ui.navigation.NBDownloaderNavRoot
import com.nb.downloader.ui.theme.NBDownloaderTheme
import com.nb.downloader.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory(NBDownloaderApp.from(this))
    }

    private val isInPiPModeFlow = MutableStateFlow(false)
    private val openPlayerTriggerFlow = MutableStateFlow(0)
    private val openHomeTriggerFlow = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        handleIncomingIntent(intent)

        setContent {
            NBDownloaderTheme {
                val isInPiP by isInPiPModeFlow.collectAsStateWithLifecycle()
                val openPlayerTrigger by openPlayerTriggerFlow.collectAsStateWithLifecycle()
                val openHomeTrigger by openHomeTriggerFlow.collectAsStateWithLifecycle()

                NBDownloaderNavRoot(
                    viewModel = viewModel,
                    isInPiPMode = isInPiP,
                    openPlayerTrigger = openPlayerTrigger,
                    openHomeTrigger = openHomeTrigger
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPiPModeFlow.value = isInPictureInPictureMode
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        viewModel.handleIncomingShareText(sharedText)
                        openHomeTriggerFlow.value += 1
                    }
                }
            }
            Intent.ACTION_VIEW -> {
                val dataUri = intent.data
                if (dataUri != null) {
                    viewModel.openExternalUriInPlayer(dataUri)
                    openPlayerTriggerFlow.value += 1
                }
            }
        }
    }
}
