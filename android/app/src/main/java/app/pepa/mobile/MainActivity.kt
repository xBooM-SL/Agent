package app.pepa.mobile

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Agent Pepa: a thin shell around the Control Room.
 * Pepa runs inside Termux on this same phone (127.0.0.1:8790). While she is not running the app shows a glass
 * welcome page (assets/welcome.html) with a Start button; the button asks Termux to run termux/start.sh,
 * and the Control Room opens as soon as the server answers.
 */
class MainActivity : Activity() {
    private val base = "http://127.0.0.1:8790"
    private val welcome = "file:///android_asset/welcome.html"
    private val startScript = "/data/data/com.termux/files/home/pepa/termux/start.sh"
    private val termuxPerm = "com.termux.permission.RUN_COMMAND"
    private val ui = Handler(Looper.getMainLooper())

    private lateinit var web: WebView
    private var onServer = false      // true while the Control Room (not the welcome page) is shown
    private var waiting = false
    private var filePicker: ValueCallback<Array<Uri>>? = null

    /** Called by welcome.html (the Start button). */
    inner class Bridge {
        @JavascriptInterface fun start() { ui.post { startPepa() } }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#050B10")) }
        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#050B10"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.mediaPlaybackRequiresUserGesture = false
            settings.userAgentString = settings.userAgentString + " PepaApp/1.0"
            addJavascriptInterface(Bridge(), "PepaBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val h = r.url.host
                    if (r.url.scheme == "file" || h == "127.0.0.1" || h == "localhost") return false
                    startActivity(Intent(Intent.ACTION_VIEW, r.url)); return true
                }
                override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                    if (r.isForMainFrame && onServer) { onServer = false; web.loadUrl(welcome) }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                    filePicker?.onReceiveValue(null); filePicker = cb
                    return try { startActivityForResult(p.createIntent(), 7); true } catch (e: Exception) { filePicker = null; false }
                }
            }
        }
        root.addView(web, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setContentView(root)
        web.loadUrl(welcome)
    }

    override fun onResume() {
        super.onResume()
        if (!onServer && !waiting) thread { if (alive()) openPage() }
    }

    private fun status(text: String, busy: Boolean, err: Boolean = false) = ui.post {
        if (!onServer) web.evaluateJavascript("setStatus(${JSONObject.quote(text)},$busy,$err)", null)
    }

    private fun alive(): Boolean = try {
        val c = URL("$base/api/status").openConnection() as HttpURLConnection
        c.connectTimeout = 1200; c.readTimeout = 1500
        val ok = c.responseCode == 200; c.disconnect(); ok
    } catch (e: Exception) { false }

    private fun openPage() = ui.post { if (!onServer) { onServer = true; web.loadUrl(base) } }

    private fun startPepa() {
        if (checkSelfPermission(termuxPerm) != PackageManager.PERMISSION_GRANTED) {
            status("Allow \"Run commands in Termux\" on the next screen.", false)
            requestPermissions(arrayOf(termuxPerm), 1); return
        }
        try {
            val i = Intent().apply {
                component = ComponentName("com.termux", "com.termux.app.RunCommandService")
                action = "com.termux.RUN_COMMAND"
                putExtra("com.termux.RUN_COMMAND_PATH", startScript)
                putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            }
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        } catch (e: Exception) {
            status("Could not reach Termux (${e.javaClass.simpleName}).\nInstall Termux from F-Droid and run termux/setup.sh once.", false, true); return
        }
        status("Starting Pepa…", true)
        waitForServer(System.currentTimeMillis() + 90_000)
    }

    private fun waitForServer(deadline: Long) {
        if (waiting) return
        waiting = true
        thread {
            while (System.currentTimeMillis() < deadline) {
                if (alive()) { waiting = false; openPage(); return@thread }
                Thread.sleep(1500)
            }
            waiting = false
            status("Pepa did not start.\nIn Termux run: bash ~/pepa/termux/start.sh\nthen check ~/pepa/state/server.log", false, true)
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) startPepa()
        else status("Permission refused.\nAllow it in Android Settings > Apps > Agent Pepa > Permissions.", false, true)
    }

    @Deprecated("fine for a plain Activity")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 7) {
            filePicker?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data)); filePicker = null
        } else super.onActivityResult(req, res, data)
    }

    @Deprecated("fine for a plain Activity")
    override fun onBackPressed() {
        if (onServer && web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
