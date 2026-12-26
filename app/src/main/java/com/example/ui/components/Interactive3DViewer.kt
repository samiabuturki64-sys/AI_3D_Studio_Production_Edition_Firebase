package com.example.ui.components

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.webkit.WebViewAssetLoader
import coil.compose.AsyncImage
import java.io.File

/** Real glTF/GLB viewer using Google's model-viewer web component. */
@Composable
fun Interactive3DViewer(
    imagePath: String?,
    modifier: Modifier = Modifier,
    modelPath: String? = null
) {
    val context = LocalContext.current
    val modelFile = modelPath?.let(::File)?.takeIf { it.isFile && it.length() > 16 }
    Box(
        modifier = modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(Color(0xFF101116))
    ) {
        if (modelFile != null) {
            val assetLoader = WebViewAssetLoader.Builder()
                .addPathHandler(
                    "/models/",
                    WebViewAssetLoader.InternalStoragePathHandler(context, File(context.filesDir, "models"))
                ).build()
            val modelUrl = "https://appassets.androidplatform.net/models/${modelFile.name}"
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView?, url: String?) =
                                url?.let { assetLoader.shouldInterceptRequest(android.net.Uri.parse(it)) }
                                    ?: super.shouldInterceptRequest(view, url)
                        }
                        loadDataWithBaseURL(
                            "https://appassets.androidplatform.net/",
                            viewerHtml(modelUrl),
                            "text/html", "UTF-8", null
                        )
                    }
                }
            )
        } else if (!imagePath.isNullOrBlank() && File(imagePath).isFile) {
            AsyncImage(
                model = File(imagePath),
                contentDescription = "صورة مفهوم ثنائية الأبعاد وليست مجسماً ثلاثي الأبعاد",
                modifier = Modifier.fillMaxSize()
            )
            Text(
                "معاينة صورة 2D فقط",
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .background(Color(0xAA000000), RoundedCornerShape(8))
            )
        } else {
            Text("أنشئ مجسماً لعرض ملف GLB هنا", color = Color(0xFFB8B9C8),
                modifier = Modifier.align(Alignment.Center))
        }
    }
}

private fun viewerHtml(modelUrl: String): String = """
<!doctype html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
<style>
html,body{margin:0;width:100%;height:100%;background:#101116;overflow:hidden}
model-viewer{width:100%;height:100%;--poster-color:transparent;background:radial-gradient(circle at 50% 42%,#272b3a,#101116 72%)}
</style>
<script type="module" src="https://ajax.googleapis.com/ajax/libs/model-viewer/4.0.0/model-viewer.min.js"></script>
</head>
<body>
<model-viewer src="$modelUrl" camera-controls touch-action="pan-y" auto-rotate
 rotation-per-second="18deg" shadow-intensity="1.1" exposure="1.0"
 environment-image="neutral" tone-mapping="aces" interaction-prompt="none"
 loading="eager" reveal="auto"></model-viewer>
</body>
</html>
""".trimIndent()
