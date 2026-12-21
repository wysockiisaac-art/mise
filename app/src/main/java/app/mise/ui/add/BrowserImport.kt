package app.mise.ui.add

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONTokener

/**
 * Some recipe sites sit behind bot protection that turns away the app's own requests but lets
 * browsers in. This shows the page in a real browser view; each time a page finishes loading,
 * its HTML is handed to [onPage] and read with the usual parsers. If the site asks the cook to
 * confirm they're a person, they do that here themselves.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserImportContent(
    url: String,
    reading: Boolean,
    error: String?,
    onPage: (html: String, userAsked: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnPage by rememberUpdatedState(onPage)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }

    fun readPage(view: WebView, userAsked: Boolean) {
        view.evaluateJavascript("document.documentElement.outerHTML") { raw ->
            // The result comes back JSON-encoded ("\"<html>…\"", or "null").
            val html = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
            if (!html.isNullOrBlank()) currentOnPage(html, userAsked)
        }
    }

    Column(modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
            Text(
                "This site only lets web browsers in, so Simmer opened it here. The recipe is read as soon as the " +
                    "page loads. If the site asks you to confirm you're a person, do that first.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }

        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            loading = true
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            loading = false
                            readPage(view, userAsked = false)
                        }
                    }
                    loadUrl(url)
                    webView = this
                }
            },
            onRelease = { it.stopLoading(); it.destroy() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )

        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            error?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = { webView?.let { readPage(it, userAsked = true) } },
                enabled = !reading && !loading,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (reading || loading) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text("Read recipe", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
