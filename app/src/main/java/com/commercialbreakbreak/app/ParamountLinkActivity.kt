package com.commercialbreakbreak.app

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Links the app to the user's Paramount+ account once, as a TV is linked (see [ParamountSession]):
 * it asks Paramount+ for an activation code and shows the website's activation page for Android TV
 * (signed in already, from the Paramount+ website in the app) with the code filled in. When the user
 * taps Activate there, the app's check sees it, keeps the sign-in, and the title they opened plays.
 * Back (or Not now) gives up, and the website goes back from the title.
 */
class ParamountLinkActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val background = Executors.newSingleThreadExecutor()
    private lateinit var web: WebView
    private lateinit var codeView: TextView
    private lateinit var statusView: TextView
    private var pending: ParamountSession.Pending? = null
    private var done = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val waiting = ParamountNative.waiting
        if (waiting == null) {
            finish()
            return
        }
        val pad = Look.dp(this, 20)
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Look.BACKGROUND)
            setPadding(pad, pad, pad, pad / 2)
            addView(Look.text(context, "Link this app to Paramount+ (once)", 20f, bold = true))
            addView(Look.text(context, "Paramount+ only plays movies and shows in its own apps, so Commercial Break² links to your " +
                "account the way a TV does. Check the code below is filled in on the page, then tap Activate.", 15f, Look.DIM)
                .apply { setPadding(0, Look.dp(context, 6), 0, 0) })
            codeView = Look.text(context, "Getting a code…", 30f, bold = true).apply {
                typeface = Typeface.MONOSPACE
                letterSpacing = 0.15f
                setPadding(0, Look.dp(context, 10), 0, 0)
            }
            addView(codeView)
            statusView = Look.text(context, "", 14f, Look.DIM)
            addView(statusView)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            row.addView(Look.button(context, "Not now", false, height = 40, size = 15f) { giveUp() })
            addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dp(context, 8) })
        }
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = waiting.userAgent
            webViewClient = object : WebViewClient() {
                // Only Paramount+'s own pages; links elsewhere (app stores, help) are ignored.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.url.host?.endsWith("paramountplus.com") != true

                override fun onPageFinished(view: WebView, url: String) = fillIn()
            }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Look.BACKGROUND)
            fitsSystemWindows = true
            addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        Look.lightBarIcons(window)
        background.execute {
            val code = runCatching { ParamountSession.activationCode(applicationContext) }
            handler.post {
                code.onSuccess { p ->
                    pending = p
                    codeView.text = p.code
                    statusView.text = "Waiting for you to tap Activate…"
                    web.loadUrl(ParamountSession.ACTIVATE_PAGE)
                    handler.postDelayed(check, p.retryMs)
                }.onFailure { e ->
                    Log.w(TAG, "no activation code: $e")
                    codeView.text = "—"
                    statusView.text = "Paramount+ didn't give a code just now. Go back and open the title again in a while."
                }
            }
        }
    }

    /** Types the code into the activation page's field (or its one-letter boxes), as if typed. */
    private fun fillIn() {
        val code = pending?.code ?: return
        val script = """
            (() => {
              const code = ${JSONObject.quote(code)};
              const fields = [...document.querySelectorAll('input')].filter((i) => !['hidden', 'checkbox', 'radio', 'submit', 'password', 'email'].includes(i.type) && i.offsetParent !== null);
              if (!fields.length) return 0;
              const set = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
              const put = (field, text) => { field.focus(); set.call(field, text); field.dispatchEvent(new Event('input', { bubbles: true })); field.dispatchEvent(new Event('change', { bubbles: true })); };
              // One box per letter: each takes its letter from a key press (the page reads keydown).
              const press = (field, key) => {
                field.focus();
                for (const type of ['keydown', 'keyup']) field.dispatchEvent(new KeyboardEvent(type, { key, bubbles: true, cancelable: true }));
              };
              const boxes = fields.slice(0, code.length);
              if (fields.length >= code.length && boxes.every((f) => f.maxLength === 1)) {
                if (boxes.map((f) => f.value).join('').toUpperCase() === code.toUpperCase()) return fields.length;
                boxes.forEach((f, i) => press(f, code[i]));
                if (boxes.map((f) => f.value).join('').toUpperCase() !== code.toUpperCase()) boxes.forEach((f, i) => put(f, code[i]));
              } else {
                put(fields[0], code);
              }
              document.activeElement && document.activeElement.blur();
              return fields.length;
            })()
        """.trimIndent()
        // The page draws its form after loading: tried a few times.
        var tries = 0
        val attempt = object : Runnable {
            override fun run() {
                if (done) return
                web.evaluateJavascript(script) { filled -> if ((filled == null || filled == "0") && ++tries < 10) handler.postDelayed(this, 700) }
            }
        }
        handler.postDelayed(attempt, 500)
    }

    /** Asks Paramount+ now and then whether the code was confirmed. */
    private val check = object : Runnable {
        override fun run() {
            val p = pending ?: return
            if (done) return
            if (System.currentTimeMillis() > p.until) {
                statusView.text = "The code ran out. Go back and open the title again for a new one."
                return
            }
            background.execute {
                val linked = runCatching { ParamountSession.checkActivation(applicationContext, p) }
                    .onFailure { Log.w(TAG, "activation check: $it") }.getOrDefault(false)
                handler.post {
                    if (done) return@post
                    if (linked) {
                        done = true
                        statusView.text = "Linked. Starting your title…"
                        ParamountNative.linked(this@ParamountLinkActivity)
                        finish()
                    } else {
                        handler.postDelayed(this, p.retryMs)
                    }
                }
            }
        }
    }

    private fun giveUp() {
        if (done) return
        done = true
        ParamountNative.notLinked()
        finish()
    }

    @Deprecated("Back gives up linking")
    override fun onBackPressed() {
        if (web.canGoBack() && web.url?.startsWith(ParamountSession.ACTIVATE_PAGE) != true) web.goBack() else giveUp()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        background.shutdownNow()
        if (!done && isFinishing) ParamountNative.notLinked()
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "CB2paramount"
    }
}
