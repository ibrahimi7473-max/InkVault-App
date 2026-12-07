package com.inkvault.personal.feature.editor

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.inkvault.personal.core.common.ports.VaultFileCryptoPort
import com.inkvault.personal.core.designsystem.components.InkVaultGoldButton
import com.inkvault.personal.core.designsystem.theme.InkVaultThemeTokens
import com.inkvault.personal.core.designsystem.theme.LocalVaultFileCrypto
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import org.json.JSONObject

private class VaultAttachmentsPathHandler(
  private val attachmentsDir: File,
  private val vaultFileCrypto: VaultFileCryptoPort?,
) :
  WebViewAssetLoader.PathHandler {
  override fun handle(path: String): WebResourceResponse? {
    val fileName = path.substringAfterLast('/').takeIf { it.isNotBlank() } ?: return null
    val target = File(attachmentsDir, fileName)
    if (!target.exists() || !target.isFile) return null
    val mime =
      when {
        fileName.endsWith(".png", ignoreCase = true) -> "image/png"
        fileName.endsWith(".webp", ignoreCase = true) -> "image/webp"
        else -> "image/jpeg"
      }
    return runCatching {
        val stream = vaultFileCrypto?.openDecryptingInputStream(target) ?: FileInputStream(target)
        WebResourceResponse(mime, null, stream)
      }
      .getOrNull()
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TipTapWebViewEditor(
  documentJson: String,
  attachmentsDirectory: File?,
  onDocumentJsonChanged: (String) -> Unit,
  onRendererUnavailableOrCrashed: () -> Unit = {},
  modifier: Modifier = Modifier,
  vaultFileCrypto: VaultFileCryptoPort? = LocalVaultFileCrypto.current,
) {
  val context = LocalContext.current
  val currentCallback by rememberUpdatedState(onDocumentJsonChanged)
  val currentFallbackCallback by rememberUpdatedState(onRendererUnavailableOrCrashed)
  val bgHex = colorToHex(MaterialTheme.colorScheme.background)
  val inkHex = colorToHex(MaterialTheme.colorScheme.onBackground)
  val mutedHex = colorToHex(InkVaultThemeTokens.colors.mutedInk)
  val goldHex = colorToHex(InkVaultThemeTokens.colors.goldAccent)
  val cardHex = colorToHex(InkVaultThemeTokens.colors.elevatedCard)

  val hasWebView =
    remember(context) {
      runCatching { WebView.getCurrentWebViewPackage() != null }.getOrDefault(false)
    }
  var rendererFailed by remember { mutableStateOf(false) }

  if (!hasWebView || rendererFailed) {
    Box(
      modifier = modifier.fillMaxSize().padding(24.dp).testTag("tiptap_webview_unavailable"),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text =
            if (rendererFailed) "Web editor renderer restarted safely. Use Structured Canvas to continue writing."
            else "WebView engine unavailable on this environment. Switch to Structured Canvas.",
          style = MaterialTheme.typography.bodyMedium,
          color = InkVaultThemeTokens.colors.mutedInk,
        )
        InkVaultGoldButton(
          text = "Switch to Structured Canvas",
          onClick = { currentFallbackCallback() },
        )
      }
    }
    return
  }

  var pageReady by remember { mutableStateOf(false) }
  var lastEmittedFromJs by remember { mutableStateOf<String?>(null) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  val assetLoader =
    remember(context, attachmentsDirectory, vaultFileCrypto) {
      val builder =
        WebViewAssetLoader.Builder()
          .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
          .addPathHandler("/res/", WebViewAssetLoader.ResourcesPathHandler(context))
      if (attachmentsDirectory != null) {
        builder.addPathHandler(
          "/attachments/",
          VaultAttachmentsPathHandler(attachmentsDirectory, vaultFileCrypto),
        )
      }
      builder.build()
    }

  LaunchedEffect(pageReady, documentJson) {
    val wv = webViewRef ?: return@LaunchedEffect
    if (!pageReady || rendererFailed) return@LaunchedEffect
    if (documentJson == lastEmittedFromJs) return@LaunchedEffect
    val quotedJson = JSONObject.quote(documentJson)
    wv.evaluateJavascript(
      "window.InkVaultEditor && window.InkVaultEditor.setDocumentJson($quotedJson);",
      null,
    )
  }

  LaunchedEffect(pageReady, bgHex, inkHex, mutedHex, goldHex, cardHex) {
    val wv = webViewRef ?: return@LaunchedEffect
    if (!pageReady || rendererFailed) return@LaunchedEffect
    wv.evaluateJavascript(
      "window.InkVaultEditor && window.InkVaultEditor.applyTheme('$bgHex','$inkHex','$mutedHex','$goldHex','$cardHex');",
      null,
    )
  }

  AndroidView(
    modifier = modifier.fillMaxSize().testTag("tiptap_webview_editor"),
    factory = { ctx ->
      WebView(ctx).apply {
        // Software layer prevents Chromium SwiftShader GPU/Skia renderer crashes on complex Nastaliq text
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

        val bridge =
          object {
            @JavascriptInterface
            fun onDocumentJsonChanged(json: String) {
              post {
                if (!rendererFailed) {
                  lastEmittedFromJs = json
                  currentCallback(json)
                }
              }
            }
          }
        addJavascriptInterface(bridge, "InkVaultEditorBridge")

        webViewClient =
          object : WebViewClient() {
            override fun shouldInterceptRequest(
              view: WebView?,
              request: WebResourceRequest,
            ): WebResourceResponse? {
              val url = request.url
              if (url.scheme == "https" && url.host == "appassets.androidplatform.net") {
                return assetLoader.shouldInterceptRequest(url)
              }
              return WebResourceResponse(
                "text/plain",
                "utf-8",
                403,
                "Offline",
                emptyMap(),
                ByteArrayInputStream(ByteArray(0)),
              )
            }

            override fun shouldOverrideUrlLoading(
              view: WebView?,
              request: WebResourceRequest,
            ): Boolean = true

            override fun onPageFinished(view: WebView?, url: String?) {
              pageReady = true
            }

            override fun onRenderProcessGone(
              view: WebView?,
              detail: RenderProcessGoneDetail?,
            ): Boolean {
              pageReady = false
              rendererFailed = true
              webViewRef = null
              view?.let { deadView ->
                (deadView.parent as? ViewGroup)?.removeView(deadView)
                deadView.stopLoading()
                deadView.removeJavascriptInterface("InkVaultEditorBridge")
                deadView.destroy()
              }
              currentFallbackCallback()
              return true
            }
          }

        loadUrl("https://appassets.androidplatform.net/assets/editor/tiptap_studio.html")
        webViewRef = this
      }
    },
    onRelease = { wv ->
      pageReady = false
      webViewRef = null
      (wv.parent as? ViewGroup)?.removeView(wv)
      wv.stopLoading()
      wv.removeJavascriptInterface("InkVaultEditorBridge")
      wv.destroy()
    },
  )
}

private fun colorToHex(color: Color): String {
  val argb = color.toArgb()
  return String.format("#%06X", 0xFFFFFF and argb)
}
