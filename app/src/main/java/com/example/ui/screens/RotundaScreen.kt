package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private class StonewebJsBridge(
    private val onStepInside: (String, String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun stepInside(moduleId: String, tabName: String) {
        mainHandler.post {
            onStepInside(moduleId, tabName)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RotundaKernelBootScreen(
    onStepInside: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInspection = LocalInspectionMode.current
    val context = LocalContext.current

    val webViewSupported = remember(isInspection) {
        if (isInspection) {
            false
        } else {
            runCatching { WebSettings.getDefaultUserAgent(context) }.isSuccess
        }
    }

    if (!webViewSupported) {
        RotundaFallbackView(onStepInside = onStepInside, modifier = modifier)
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AndroidColor.parseColor("#06080D"))
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.allowContentAccess = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webChromeClient = WebChromeClient()
                    webViewClient = WebViewClient()
                    addJavascriptInterface(StonewebJsBridge(onStepInside), "AndroidBridge")
                    loadUrl("file:///android_asset/stonewb_rotunda.html")
                }
            },
        )
    }
}

@Composable
private fun RotundaFallbackView(
    onStepInside: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1A2236), ObsidianBg),
                ),
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1A2438).copy(alpha = 0.78f),
                            Color(0xFF0A0F1B).copy(alpha = 0.90f),
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.24f),
                            NeonCyan.copy(alpha = 0.4f),
                        ),
                    ),
                    shape = RoundedCornerShape(20.dp),
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "STONEWEBINFOMIX // KERNEL BOOT",
                style = MaterialTheme.typography.labelMedium,
                color = NeonCyan,
            )
            Text(
                text = "Spatial Three.js Rotunda Ready",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
            )
            Text(
                text = "24 curved screens • 6-Agent Chief of Staff • Agnostic & Heretic LLM Bus.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { onStepInside("STONEWEBINFOMIX", "DESK") },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
            ) {
                Text("Step Inside Trading Desk", fontWeight = FontWeight.Bold)
            }
        }
    }
}
