package me.rerere.rikkahub.ui.components.ai

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.pages.chat.CompanionArt
import me.rerere.rikkahub.ui.pages.chat.VoicePhase
import me.rerere.rikkahub.ui.pages.chat.VoiceSessionState

internal fun VoiceSessionState.statusLabel(): Int = when (phase) {
    VoicePhase.Off -> R.string.chat_page_voice_title
    VoicePhase.Connecting -> R.string.chat_page_voice_connecting
    VoicePhase.Listening -> if (pendingReplies > 0) R.string.chat_page_voice_listening_queued
        else R.string.chat_page_voice_listening
    VoicePhase.Transcribing -> R.string.chat_page_voice_transcribing
    VoicePhase.Speaking -> R.string.chat_page_voice_speaking
    VoicePhase.Error -> R.string.chat_page_voice_paused
}

/** Visibility belongs to this surface; the controller owns capture and playback.
 * Removing the row on Off resets expanded for the next session. */
@Composable
internal fun VoiceModeRow(state: VoiceSessionState, onStop: () -> Unit, onRetry: () -> Unit) {
    if (state.phase == VoicePhase.Off) return
    var expanded by rememberSaveable { mutableStateOf(true) }
    if (expanded) {
        Dialog(
            onDismissRequest = { expanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            VoiceStage(state, onMinimize = { expanded = false }, onStop = onStop, onRetry = onRetry)
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.weight(1f)
                .clickable(onClickLabel = stringResource(R.string.maginx_expand)) { expanded = true }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(painterResource(R.drawable.maginx_orb), null, Modifier.size(40.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.chat_page_voice_title), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
                Text(stringResource(state.statusLabel()), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.transcript.isNotBlank()) {
                    Text(state.transcript, style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        TextButton(onClick = onStop) { Text(stringResource(R.string.chat_page_voice_end)) }
    }
}

@Composable
private fun VoiceStage(
    state: VoiceSessionState,
    onMinimize: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val diameter = minOf(maxWidth * 0.44f, maxHeight * 0.3f, 208.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(painterResource(R.drawable.maginx_mark), null, Modifier.size(30.dp))
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onMinimize) { Text(stringResource(R.string.maginx_minimize)) }
                }
                Column(
                    Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CompanionArt(diameter, state.phase)
                    Text(stringResource(R.string.chat_page_voice_title), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        stringResource(state.statusLabel()),
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.phase == VoicePhase.Error) colors.error else colors.primary,
                    )
                    if (state.phase == VoicePhase.Error && !state.error.isNullOrBlank()) {
                        Text(state.error, Modifier.padding(horizontal = 24.dp), textAlign = TextAlign.Center,
                            color = colors.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (state.transcript.isNotBlank()) {
                        val transcriptScroll = rememberScrollState()
                        LaunchedEffect(transcriptScroll.maxValue) {
                            if (state.phase == VoicePhase.Listening) transcriptScroll.scrollTo(transcriptScroll.maxValue)
                        }
                        Text(
                            state.transcript,
                            Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                                .heightIn(max = 160.dp).verticalScroll(transcriptScroll),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                FlowRow(
                    Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    if (state.phase == VoicePhase.Error) {
                        FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.chat_page_voice_retry)) }
                    }
                    Button(onClick = onStop, modifier = Modifier.widthIn(min = 144.dp).heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.chat_page_voice_end))
                    }
                }
            }
        }
    }
}
