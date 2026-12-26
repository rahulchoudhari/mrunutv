package com.mrunutv.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mrunutv.player.data.AppUpdate

/**
 * "Update available" box. [progress] is null until the download starts; [message] explains a
 * problem (no network, install permission) and leaves Update now to try again.
 */
@Composable
internal fun UpdateDialog(
    update: AppUpdate,
    installedVersion: String,
    progress: Float?,
    message: String?,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit
) {
    val look = LocalLook.current
    val updateRequester = remember { FocusRequester() }
    val downloading = progress != null
    Dialog(onDismissRequest = onLater) {
        Column(
            Modifier
                .width(520.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(look.skin.card)
                .padding(28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = look.accent, modifier = Modifier.size(34.dp))
                Spacer(Modifier.width(12.dp))
                Text("Update available", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "MrunuTV ${update.versionName} is ready. You have $installedVersion.",
                color = Color.White,
                fontSize = 18.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Your provider, favourites and Continue Watching stay as they are. " +
                    "After the download, press Install on the Fire TV screen that opens.",
                color = TextMuted,
                fontSize = 16.sp
            )
            if (downloading) {
                Spacer(Modifier.height(18.dp))
                LinearProgressIndicator(
                    progress = { progress ?: 0f },
                    color = look.accent,
                    trackColor = Color(0x44FFFFFF),
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.height(8.dp))
                Text("Downloading…  ${((progress ?: 0f) * 100).toInt()}%", color = Color.White, fontSize = 16.sp)
            }
            if (!message.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(message, color = Color(0xFFFFB74D), fontSize = 16.sp)
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvButton(
                    onClick = onUpdateNow,
                    enabled = !downloading,
                    colors = ButtonDefaults.buttonColors(containerColor = look.accent, contentColor = look.onAccent),
                    modifier = Modifier.focusRequester(updateRequester)
                ) { Text("Update now", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                TvOutlinedButton(onClick = onLater) {
                    Text(if (downloading) "Cancel" else "Later", color = Color.White, fontSize = 18.sp)
                }
            }
        }
    }
    LaunchedEffect(Unit) { updateRequester.requestFocusSafely() }
}
