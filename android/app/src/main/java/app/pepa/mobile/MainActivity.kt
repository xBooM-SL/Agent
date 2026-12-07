package app.pepa.mobile

import android.Manifest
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
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Agent Pepa: a thin shell around the Control Room.
 * Pepa runs inside Termux on this same phone (127.0.0.1:8790). If it is not running, this screen asks
 * Termux to start it (termux/start.sh) and opens the page as soon as it answers.
 */
class MainActivity : Activity() {
    private val base = "http://127.0.0.1:8790"
    private val startScript = "/data/data/com.termux/files/home/pepa/termux/start.sh"
    private val termuxPerm = "com.termux.permission.RUN_COMMAND"
    private val ui = Handler(Looper.getMainLooper())

    private lateinit var web: WebView
    private lateinit var gate: LinearLayout
    private lateinit var gateText: TextView
    private lateinit var startBtn: Button
    private var loaded = false
    private var waiting = false
    private var filePicker: ValueCallback<Array<Uri>>? = null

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
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (r.url.host == "127.0.0.1" || r.url.host == "localhost") return false
                    startActivity(Intent(Intent.ACTION_VIEW, r.url)); return true
                }
                override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                    if (r.isForMainFrame) { loaded = false; showGate("Pepa is not answering.") }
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

        gateText = TextView(this).apply { setTextColor(Color.WHITE); textSize = 16f; gravity = Gravity.CENTER }
        startBtn = Button(this).apply { text = "Start Pepa in Termux"; setOnClickListener { startPepa() } }
        gate = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#050B10")); setPadding(48, 48, 48, 48)
            addView(gateText); addView(startBtn)
        }
        root.addView(gate, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (!loaded) probeOnce()
    }

    private fun showGate(msg: String) {
        ui.post { gateText.text = msg; startBtn.isEnabled = true; gate.visibility = View.VISIBLE }
    }

    /** Is the server up right now? If yes open the page, if not show the start screen. */
    private fun probeOnce() {
        thread {
            if (alive()) openPage() else showGate("Pepa is not running.\nTap the button to start her in Termux.")
        }
    }

    private fun alive(): Boolean = try {
        val c = URL("$base/api/status").openConnection() as HttpURLConnection
        c.connectTimeout = 1200; c.readTimeout = 1500
        val ok = c.responseCode == 200; c.disconnect(); ok
    } catch (e: Exception) { false }

    private fun openPage() = ui.post {
        gate.visibility = View.GONE
        if (!loaded) { loaded = true; web.loadUrl(base) }
    }

    private fun startPepa() {
        if (checkSelfPermission(termuxPerm) != PackageManager.PERMISSION_GRANTED) {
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
            showGate("Could not reach Termux (${e.javaClass.simpleName}).\nInstall Termux from F-Droid and run termux/setup.sh once."); return
        }
        gateText.text = "Starting Pepa… (the first start can take about 20 seconds)"
        startBtn.isEnabled = false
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
            showGate("Pepa did not start.\nOpen Termux and run: bash ~/pepa/termux/start.sh\nthen check ~/pepa/state/server.log")
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) startPepa()
        else showGate("Permission to run Termux commands was refused.\nAllow it in Android Settings > Apps > Agent Pepa > Permissions.")
    }

    @Deprecated("fine for a plain Activity")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 7) {
            filePicker?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data)); filePicker = null
        } else super.onActivityResult(req, res, data)
    }

    @Deprecated("fine for a plain Activity")
    override fun onBackPressed() {
        if (gate.visibility != View.VISIBLE && web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
