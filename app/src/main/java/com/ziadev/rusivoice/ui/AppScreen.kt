package com.ziadev.rusivoice.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ziadev.rusivoice.Phase
import com.ziadev.rusivoice.TtsState
import com.ziadev.rusivoice.UiState
import com.ziadev.rusivoice.ui.theme.Bg
import com.ziadev.rusivoice.ui.theme.Danger
import com.ziadev.rusivoice.ui.theme.Surface1
import com.ziadev.rusivoice.ui.theme.Surface2
import com.ziadev.rusivoice.ui.theme.TextMain
import com.ziadev.rusivoice.ui.theme.TextMuted
import com.ziadev.rusivoice.ui.theme.Yellow
import com.ziadev.rusivoice.ui.theme.YellowDim
import kotlinx.coroutines.launch

@Composable
fun AppScreen(
    state: UiState,
    hasMicPermission: Boolean,
    onMicClick: () -> Unit,
    onArabicEdit: (String) -> Unit,
    onTranslateClick: () -> Unit,
    onClear: () -> Unit,
    onSpeak: () -> Unit,
    onStopSpeak: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onOpenTtsInstall: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onDismissError: () -> Unit
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val copyRussian: () -> Unit = {
        if (state.russian.isNotBlank()) {
            clipboard.setText(AnnotatedString(state.russian))
            scope.launch { snackbar.showSnackbar("اتنسخ النص الروسي") }
        }
    }

    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Header()

            Spacer(Modifier.height(18.dp))
            ArabicCard(
                text = state.arabic.ifBlank { state.partial },
                listening = state.phase == Phase.LISTENING,
                onClear = onClear
            )

            Spacer(Modifier.height(14.dp))
            MicButton(listening = state.phase == Phase.LISTENING, onClick = onMicClick)

            Spacer(Modifier.height(8.dp))
            Text(
                text = statusText(state, hasMicPermission),
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.phase == Phase.ERROR) Danger else TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            state.error?.let { message ->
                Spacer(Modifier.height(10.dp))
                ErrorBanner(message = message, onDismiss = onDismissError)
            }

            Spacer(Modifier.height(16.dp))
            RussianCard(
                text = state.russian,
                translating = state.phase == Phase.TRANSLATING,
                downloadingModel = state.downloadingModel,
                onCopy = copyRussian
            )

            Spacer(Modifier.height(14.dp))
            ActionRow(
                state = state,
                onSpeak = onSpeak,
                onStopSpeak = onStopSpeak,
                onSave = onSave,
                onShare = onShare
            )

            state.savedPath?.let { path ->
                Spacer(Modifier.height(10.dp))
                SavedLine(path)
            }

            if (state.ttsState == TtsState.MISSING_VOICE || state.ttsState == TtsState.UNAVAILABLE) {
                Spacer(Modifier.height(14.dp))
                TtsBanner(onInstall = onOpenTtsInstall, onSettings = onOpenTtsSettings)
            }

            if (!state.speechAvailable) {
                Spacer(Modifier.height(14.dp))
                SpeechFallbackBanner()
            }

            Spacer(Modifier.height(10.dp))
            FallbackInput(
                value = state.arabic,
                onValueChange = onArabicEdit,
                onTranslate = onTranslateClick
            )
        }
    }
}

@Composable
private fun Header() {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Yellow),
                contentAlignment = Alignment.Center
            ) {
                MicIcon(iconSize = 23.dp, color = Color.Black)
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "قولها روسي",
                style = MaterialTheme.typography.headlineMedium,
                color = TextMain
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "اتكلم عربي… واسمعه روسي",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted
        )
    }
}

@Composable
private fun ArabicCard(text: String, listening: Boolean, onClear: () -> Unit) {
    Surface(
        color = Surface1,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (listening) Yellow.copy(alpha = 0.55f) else Color(0xFF262626)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "عربي",
                    style = MaterialTheme.typography.titleMedium,
                    color = Yellow
                )
                Spacer(Modifier.weight(1f))
                if (text.isNotBlank()) {
                    Text(
                        text = "مسح",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        modifier = Modifier.clickable(onClick = onClear)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = text.ifBlank { if (listening) "بسمعك…" else "لسه مفيش كلام" },
                style = MaterialTheme.typography.bodyLarge,
                color = if (text.isBlank()) TextMuted else TextMain,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
            )
        }
    }
}

@Composable
private fun RussianCard(
    text: String,
    translating: Boolean,
    downloadingModel: Boolean,
    onCopy: () -> Unit
) {
    Surface(
        color = Surface1,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color(0xFF262626)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "روسي",
                    style = MaterialTheme.typography.titleMedium,
                    color = Yellow
                )
                Spacer(Modifier.weight(1f))
                if (text.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onCopy)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        CopyIcon(iconSize = 16.dp, color = Yellow)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "نسخ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Yellow
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (translating) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = Yellow,
                    trackColor = Surface2
                )
                if (downloadingModel) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "بينزّل موديل الترجمة أول مرة (محتاج نت)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            SelectionContainer {
                Text(
                    text = text.ifBlank { "هيظهر هنا بعد الترجمة" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (text.isBlank()) TextMuted else TextMain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                )
            }
        }
    }
}

@Composable
private fun MicButton(listening: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "mic")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Restart
        ),
        label = "micPulse"
    )

    Box(modifier = Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        if (listening) {
            Box(
                modifier = Modifier
                    .size(118.dp)
                    .scale(pulse)
                    .alpha(0.22f)
                    .clip(CircleShape)
                    .background(Yellow)
            )
        }
        Box(
            modifier = Modifier
                .size(112.dp)
                .clip(CircleShape)
                .background(if (listening) YellowDim else Yellow)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            MicIcon(iconSize = 46.dp, color = Color.Black)
        }
    }
}

@Composable
private fun ActionRow(
    state: UiState,
    onSpeak: () -> Unit,
    onStopSpeak: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    val enabled = state.canSpeak && state.ttsState == TtsState.READY
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (state.phase == Phase.SPEAKING) {
            Button(
                onClick = onStopSpeak,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Yellow,
                    contentColor = Color.Black
                )
            ) {
                StopIcon(iconSize = 16.dp, color = Color.Black)
                Spacer(Modifier.width(6.dp))
                Text("وقف", style = MaterialTheme.typography.labelLarge)
            }
        } else {
            Button(
                onClick = onSpeak,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Yellow,
                    contentColor = Color.Black
                )
            ) {
                PlayIcon(iconSize = 16.dp, color = Color.Black)
                Spacer(Modifier.width(6.dp))
                Text("اسمع", style = MaterialTheme.typography.labelLarge)
            }
        }

        OutlinedButton(
            onClick = onSave,
            enabled = enabled && state.phase != Phase.SAVING,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            border = BorderStroke(1.dp, if (enabled) Yellow.copy(alpha = 0.6f) else Color(0xFF3A3A3A)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Yellow)
        ) {
            DownloadIcon(iconSize = 16.dp, color = if (enabled) Yellow else Color(0xFF6B6B6B))
            Spacer(Modifier.width(6.dp))
            Text("احفظ", style = MaterialTheme.typography.labelLarge)
        }

        OutlinedButton(
            onClick = onShare,
            enabled = enabled && state.phase != Phase.SAVING,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            border = BorderStroke(1.dp, if (enabled) Yellow.copy(alpha = 0.6f) else Color(0xFF3A3A3A)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Yellow)
        ) {
            ShareIcon(iconSize = 16.dp, color = if (enabled) Yellow else Color(0xFF6B6B6B))
            Spacer(Modifier.width(6.dp))
            Text("شارك", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SavedLine(path: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "اتحفظ في $path",
            style = MaterialTheme.typography.bodyMedium,
            color = Yellow
        )
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        color = Color(0xFF2A1414),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFFFB4B4),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "تمام",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFFFB4B4),
                modifier = Modifier.clickable(onClick = onDismiss)
            )
        }
    }
}

@Composable
private fun TtsBanner(onInstall: () -> Unit, onSettings: () -> Unit) {
    Surface(
        color = Color(0xFF241E00),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Yellow.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = "صوت روسي مش متثبت على الجهاز",
                style = MaterialTheme.typography.titleMedium,
                color = Yellow
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "التطبيق محتاج بيانات صوت روسي عشان ينطق ويحفظ ملف. دوس ثبّت، ولو مفيش حاجة نزّل Google TTS.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onInstall,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Yellow,
                        contentColor = Color.Black
                    )
                ) {
                    Text("ثبّت", style = MaterialTheme.typography.labelLarge)
                }
                TextButton(onClick = onSettings) {
                    Text("إعدادات الصوت", color = Yellow)
                }
            }
        }
    }
}

@Composable
private fun SpeechFallbackBanner() {
    Surface(
        color = Surface1,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF262626)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "الجهاز مفيهوش خدمة تعرّف على الكلام. اكتب العربي من الخانة اللي تحت، والترجمة والنطق هيشتغلوا عادي.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun FallbackInput(
    value: String,
    onValueChange: (String) -> Unit,
    onTranslate: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (expanded) "إخفاء الكتابة" else "المايك مش شغال؟ اكتب العربي",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
        }
        if (expanded) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp),
                placeholder = { Text("اكتب أو الزق العربي هنا", color = TextMuted) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Yellow,
                    unfocusedBorderColor = Color(0xFF333333),
                    focusedTextColor = TextMain,
                    unfocusedTextColor = TextMain,
                    cursorColor = Yellow
                )
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onTranslate,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Yellow,
                    contentColor = Color.Black
                )
            ) {
                Text("ترجم", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun statusText(state: UiState, hasMicPermission: Boolean): String = when {
    state.phase == Phase.LISTENING -> "بسمعك… اتكلم عادي"
    state.phase == Phase.TRANSLATING && state.downloadingModel -> "بينزّل موديل الترجمة أول مرة…"
    state.phase == Phase.TRANSLATING -> "بيترجم…"
    state.phase == Phase.SAVING -> "بيجهّز الملف…"
    state.phase == Phase.SPEAKING -> "بيتكلم روسي…"
    state.phase == Phase.ERROR -> "حصلت مشكلة"
    state.russian.isNotBlank() -> "جاهز — دوس اسمع"
    !hasMicPermission -> "دوس المايك ووافق على إذن التسجيل"
    else -> "دوس المايك واتكلم عربي"
}
