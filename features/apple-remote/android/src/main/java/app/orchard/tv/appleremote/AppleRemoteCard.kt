package app.orchard.tv.appleremote

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.orchard.tv.R
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type

@Composable
fun AppleRemoteCard(
    leftTarget: FocusRequester,
    firstFocusRequester: FocusRequester,
    lastFocusRequester: FocusRequester,
    onBoundaryFocus: (Set<AppleRemoteEdge>) -> Unit,
    onBoundaryKey: (KeyEvent, Set<AppleRemoteEdge>) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by AppleRemoteController.state.collectAsState()
    var confirmEnable by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }
    var returnToPrimaryAction by remember { mutableStateOf(false) }
    val paired = state.paired || AppleRemoteController.isPaired(context)

    LaunchedEffect(Unit) {
        if ((AppleRemoteController.isEnabled(context) || AppleRemoteController.isPaired(context)) && state.phase == AppleRemoteController.Phase.Off) {
            AppleRemoteController.startAfterBoot(context)
        }
    }

    // Let the current D-pad event finish before moving focus. An immediate request from the
    // preview handler can be overwritten by Compose's default Left focus search on TV devices.
    LaunchedEffect(returnToPrimaryAction) {
        if (returnToPrimaryAction) {
            withFrameNanos { }
            runCatching { firstFocusRequester.requestFocus() }
            returnToPrimaryAction = false
        }
    }

    Column(
        modifier
            .fillMaxWidth()
            .padding(14.dp),
    ) {
        BasicText(stringResource(R.string.apple_remote_description), style = Type.Caption)
        Spacer(Modifier.height(12.dp))
        when (state.phase) {
            AppleRemoteController.Phase.Off -> BasicText(
                stringResource(if (paired) R.string.apple_remote_off_paired else R.string.apple_remote_off),
                style = Type.Body,
            )
            AppleRemoteController.Phase.Connecting -> BasicText(stringResource(R.string.apple_remote_connecting), style = Type.Body)
            AppleRemoteController.Phase.Ready -> {
                if (paired) {
                    BasicText(stringResource(R.string.apple_remote_paired), style = Type.Body)
                } else {
                    BasicText(stringResource(R.string.apple_remote_pairing_title), style = Type.Callout.copy(color = Palette.SecondaryLabel))
                    Spacer(Modifier.height(8.dp))
                    BasicText(
                        state.pin ?: "----",
                        style = Type.Headline.copy(color = Palette.Label, fontSize = 52.sp),
                    )
                    Spacer(Modifier.height(4.dp))
                    BasicText(stringResource(R.string.apple_remote_pairing_hint), style = Type.Caption)
                }
            }
            AppleRemoteController.Phase.Error -> BasicText(stringResource(R.string.apple_remote_error), style = Type.Caption.copy(color = Palette.Orange))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val enabled = state.phase != AppleRemoteController.Phase.Off && state.phase != AppleRemoteController.Phase.Error
            RemoteAction(
                text = stringResource(if (enabled) R.string.apple_remote_disable else R.string.apple_remote_enable),
                focusRequester = firstFocusRequester,
                lastFocusRequester = lastFocusRequester.takeIf { enabled && !paired },
                leftTarget = leftTarget,
                boundaryEdges = setOf(AppleRemoteEdge.First, AppleRemoteEdge.Last),
                onBoundaryFocus = onBoundaryFocus,
                onBoundaryKey = onBoundaryKey,
                onClick = { if (enabled) AppleRemoteController.stop(context) else confirmEnable = true },
            )
            if (paired) {
                RemoteAction(
                    text = stringResource(R.string.apple_remote_forget_pairing),
                    focusRequester = lastFocusRequester,
                    leftTarget = firstFocusRequester,
                    boundaryEdges = setOf(AppleRemoteEdge.First, AppleRemoteEdge.Last),
                    onBoundaryFocus = onBoundaryFocus,
                    onBoundaryKey = onBoundaryKey,
                    onLeft = { returnToPrimaryAction = true },
                    onClick = { confirmForget = true },
                )
            } else if (state.phase == AppleRemoteController.Phase.Error || state.phase == AppleRemoteController.Phase.Off) {
                RemoteAction(
                    text = stringResource(R.string.apple_remote_developer_settings),
                    focusRequester = lastFocusRequester,
                    leftTarget = firstFocusRequester,
                    boundaryEdges = setOf(AppleRemoteEdge.First, AppleRemoteEdge.Last),
                    onBoundaryFocus = onBoundaryFocus,
                    onBoundaryKey = onBoundaryKey,
                    onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                )
            }
        }
    }

    if (confirmEnable) {
        Dialog(onDismissRequest = { confirmEnable = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.fillMaxWidth(0.82f).background(Color(0xFF202124), RoundedCornerShape(20.dp)).padding(22.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                BasicText(stringResource(R.string.apple_remote_confirm_title), style = Type.Headline)
                Spacer(Modifier.height(10.dp))
                BasicText(stringResource(R.string.apple_remote_confirm_body), style = Type.Body.copy(fontSize = 18.sp))
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    RemoteAction(stringResource(R.string.apple_remote_cancel), onClick = { confirmEnable = false })
                    Spacer(Modifier.width(10.dp))
                    RemoteAction(stringResource(R.string.apple_remote_confirm_enable), onClick = {
                        confirmEnable = false
                        AppleRemoteController.start(context)
                    })
                }
            }
        }
    }

    if (confirmForget) {
        Dialog(onDismissRequest = { confirmForget = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.fillMaxWidth(0.82f).background(Color(0xFF202124), RoundedCornerShape(20.dp)).padding(22.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                BasicText(stringResource(R.string.apple_remote_forget_title), style = Type.Headline)
                Spacer(Modifier.height(10.dp))
                BasicText(stringResource(R.string.apple_remote_forget_body), style = Type.Body.copy(fontSize = 18.sp))
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    RemoteAction(stringResource(R.string.apple_remote_cancel), onClick = { confirmForget = false })
                    Spacer(Modifier.width(10.dp))
                    RemoteAction(stringResource(R.string.apple_remote_confirm_forget), onClick = {
                        confirmForget = false
                        AppleRemoteController.forgetPairing(context)
                    })
                }
            }
        }
    }
}

enum class AppleRemoteEdge { First, Last }

@Composable
private fun RemoteAction(
    text: String,
    focusRequester: FocusRequester? = null,
    lastFocusRequester: FocusRequester? = null,
    leftTarget: FocusRequester? = null,
    boundaryEdges: Set<AppleRemoteEdge> = emptySet(),
    onBoundaryFocus: (Set<AppleRemoteEdge>) -> Unit = {},
    onBoundaryKey: (KeyEvent, Set<AppleRemoteEdge>) -> Boolean = { _, _ -> false },
    onLeft: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Pressable(
        onClick = onClick,
        focusRequester = focusRequester,
        modifier = Modifier.height(40.dp)
            .then(if (lastFocusRequester != null) Modifier.focusRequester(lastFocusRequester) else Modifier)
            .focusProperties { left = leftTarget ?: FocusRequester.Cancel }
            .onPreviewKeyEvent { event ->
                if (onLeft != null && event.key == Key.DirectionLeft) {
                    if (event.type == KeyEventType.KeyDown) onLeft()
                    true
                } else {
                    onBoundaryKey(event, boundaryEdges)
                }
            }
            .onFocusChanged { if (it.isFocused && boundaryEdges.isNotEmpty()) onBoundaryFocus(boundaryEdges) },
    ) { state ->
        val foreground = if (state.focused) Palette.OnFocus else Palette.Label
        Row(
            Modifier.background(if (state.focused) Palette.Focus else Palette.FillStrong, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(text, style = Type.Body.copy(color = foreground, textAlign = TextAlign.Center), maxLines = 1)
        }
    }
}
