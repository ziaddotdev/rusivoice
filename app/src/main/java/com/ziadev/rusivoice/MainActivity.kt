package com.ziadev.rusivoice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ziadev.rusivoice.ui.AppScreen
import com.ziadev.rusivoice.ui.theme.RusiVoiceTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RusiVoiceTheme {
                val context = LocalContext.current
                val vm: MainViewModel = viewModel()
                val state by vm.state.collectAsState()

                var hasMicPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    hasMicPermission = granted
                    if (granted) vm.toggleListening() else vm.onMicDenied()
                }

                AppScreen(
                    state = state,
                    hasMicPermission = hasMicPermission,
                    onMicClick = {
                        if (hasMicPermission) {
                            vm.toggleListening()
                        } else {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onArabicEdit = vm::onArabicEdited,
                    onTranslateClick = vm::translateNow,
                    onClear = vm::clearArabic,
                    onSpeak = vm::speak,
                    onStopSpeak = vm::stopSpeaking,
                    onSave = vm::saveAudio,
                    onShare = vm::shareAudio,
                    onOpenTtsInstall = vm::openTtsInstall,
                    onOpenTtsSettings = vm::openTtsSettings,
                    onDismissError = vm::dismissError,
                    onModeChange = vm::setMode,
                    onPivotChange = vm::setPivot,
                    onSaveApiKey = vm::saveApiKey,
                    onSelectVoice = vm::selectVoice,
                    onRateChange = vm::setSpeechRate,
                    onPitchChange = vm::setPitch
                )
            }
        }
    }
}
