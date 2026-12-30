package com.hassanahmad.velox

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Up to 4.2 Velox was a web page, and its trips sit in that page's storage. This opens the same
 * address once, out of sight, and copies them over. The old copy is left alone.
 */
class WebImport(private val app: App, private val onDone: (moved: Boolean) -> Unit) {
    private val flags = app.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private val timeout = Runnable { finish(false) }

    val needed get() = !flags.getBoolean("web-imported", false) && File(app.dataDir, "app_webview").exists()

    @SuppressLint("SetJavaScriptEnabled")
    fun start(context: Context) {
        val view = try { WebView(context) } catch (e: RuntimeException) { finish(false); return }
        web = view
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.allowFileAccess = false
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) =
                if (r.url.toString() == PAGE) WebResourceResponse("text/html", "UTF-8", ByteArrayInputStream(SCRIPT.toByteArray()))
                else WebResourceResponse("text/plain", "UTF-8", 404, "Missing", null, ByteArrayInputStream(ByteArray(0)))
        }
        view.addJavascriptInterface(Bridge(), "Velox")
        view.loadUrl(PAGE)
        main.postDelayed(timeout, 60000)
    }

    private fun finish(ok: Boolean) {
        main.removeCallbacks(timeout)
        web?.destroy()
        web = null
        onDone(ok)
    }

    // These run on a thread of their own; an exception ends the script, and the next launch tries again
    private inner class Bridge {
        @JavascriptInterface fun trip(meta: String, points: String) {
            val m = TripStore.meta(JSONObject(meta))
            if (!app.store.has(m.id)) app.store.save(m, TripStore.points(JSONArray(points)))
        }
        @JavascriptInterface fun done(settings: String) {
            main.post {
                if (web == null) return@post
                app.prefs.importWeb(JSONObject(settings))
                flags.edit().putBoolean("web-imported", true).apply()
                finish(true)
            }
        }
        @JavascriptInterface fun failed() { main.post { if (web != null) finish(false) } }
    }

    private companion object {
        const val PAGE = "https://velox.local/index.html"
        const val SCRIPT = """<!DOCTYPE html><script>
(async () => {
  const wait = r => new Promise((ok, no) => { r.onsuccess = () => ok(r.result); r.onerror = () => no(r.error); });
  const open = indexedDB.open('velox', 1);
  open.onupgradeneeded = () => { for (const s of ['trips', 'points']) open.result.createObjectStore(s, { keyPath: 'id' }); };
  const db = await wait(open), store = s => db.transaction(s).objectStore(s);
  for (const m of await wait(store('trips').getAll())) {
    const route = await wait(store('points').get(m.id));
    Velox.trip(JSON.stringify(m), JSON.stringify(route ? route.points : []));
  }
  Velox.done(JSON.stringify(localStorage));
})().catch(() => Velox.failed());
</script>"""
    }
}
