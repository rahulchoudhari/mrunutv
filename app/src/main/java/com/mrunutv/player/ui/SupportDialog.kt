package com.mrunutv.player.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.mrunutv.player.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PAYPAL_LINK = "paypal.me/rahulchoudhari85"
private const val VENMO_URL = "https://venmo.com/u/rchoudhari"
private const val VENMO_LINK = "venmo.com/u/rchoudhari"

/**
 * Settings > Support MrunuTV: optional tips for the app's developer, as QR codes to scan with
 * a phone. Opened only from Settings; nothing here appears on its own.
 */
@Composable
internal fun SupportDialog(onDismiss: () -> Unit) {
    val look = LocalLook.current
    val closeRequester = remember { FocusRequester() }
    var venmoQr by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) { venmoQr = withContext(Dispatchers.Default) { qrBitmap(VENMO_URL, 480) } }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .width(780.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(look.skin.card)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Enjoying MrunuTV? Buy me a coffee ☕", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "MrunuTV is free. If you'd like to say thanks, scan a code with your phone. " +
                    "Tips are for the app only, not for channels or your IPTV subscription.",
                color = TextMuted,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                QrPanel("PayPal", PAYPAL_LINK) {
                    Image(
                        painter = painterResource(R.drawable.support_paypal_qr),
                        contentDescription = "PayPal QR code",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                QrPanel("Venmo", VENMO_LINK) {
                    val qr = venmoQr
                    if (qr != null) {
                        Image(bitmap = qr, contentDescription = "Venmo QR code", modifier = Modifier.fillMaxSize().padding(14.dp))
                    } else {
                        CircularProgressIndicator(color = look.accent, modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            TvButton(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = look.accent, contentColor = look.onAccent),
                modifier = Modifier.focusRequester(closeRequester)
            ) { Text("Close", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
    LaunchedEffect(Unit) { closeRequester.requestFocusSafely() }
}

@Composable
private fun QrPanel(name: String, link: String, code: @Composable BoxScope.() -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        // QR codes need a light background to scan reliably on a dark screen.
        Box(
            Modifier
                .size(230.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White),
            content = code
        )
        Spacer(Modifier.height(8.dp))
        Text(link, color = Color.White, fontSize = 16.sp)
    }
}

private fun qrBitmap(text: String, size: Int): ImageBitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(size * size) { i -> if (matrix[i % size, i / size]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}
