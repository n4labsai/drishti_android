package ai.n4labs.drishti.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import ai.n4labs.drishti.engine.DrishtiBinaryDecoder
import ai.n4labs.drishti.ui.theme.DrishtiColors

/**
 * Sandboxed offline read-only HTML page renderer.
 * Scripts, file access, content URIs, and network loads are disabled to match Drishti's
 * read-only, privacy-preserving design while rendering HTML + CSS responsively.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlViewerPane(
    rawHtml: String,
    modifier: Modifier = Modifier
) {
    val responsiveHtml = remember(rawHtml) {
        DrishtiBinaryDecoder.ensureResponsiveHtmlViewport(rawHtml)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DrishtiColors.Bg)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(Color.WHITE)
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.blockNetworkLoads = true
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            // Keep offline/read-only: allow in-page anchors, block external navigation.
                            val url = request?.url?.toString().orEmpty()
                            return !url.startsWith("about:blank#")
                        }
                    }
                    tag = responsiveHtml
                    loadDataWithBaseURL("about:blank", responsiveHtml, "text/html", "UTF-8", null)
                }
            },
            update = { webView ->
                if (webView.tag != responsiveHtml) {
                    webView.tag = responsiveHtml
                    webView.loadDataWithBaseURL("about:blank", responsiveHtml, "text/html", "UTF-8", null)
                }
            }
        )
    }
}
