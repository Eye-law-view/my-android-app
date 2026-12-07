package com.sagarparajuli.nephophileadmin

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

class MainActivity : AppCompatActivity() {

    private val adminUrl = "https://sagarparajuli.com/admin/index.php"
    private val allowedHost = "sagarparajuli.com"
    private val tag = "NephophileAdmin"

    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var progressBar: ProgressBar

    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = filePathCallback
            filePathCallback = null
            if (callback == null) return@registerForActivityResult

            val uris: Array<Uri>? = if (result.resultCode == Activity.RESULT_OK) {
                WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            } else {
                null
            }
            callback.onReceiveValue(uris)
        }

    private fun showDiagnosticPage(
        view: WebView?,
        title: String,
        detail: String,
        url: String
    ) {
        Log.e(tag, "$title ($url): $detail")
        val safeTitle = title.replace("<", "&lt;").replace(">", "&gt;")
        val safeDetail = detail.replace("<", "&lt;").replace(">", "&gt;")
        val safeUrl = url.replace("<", "&lt;").replace(">", "&gt;")
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <style>
                body {
                  background: #171614;
                  color: #f3efe6;
                  font-family: sans-serif;
                  padding: 24px;
                  line-height: 1.5;
                }
                h2 { color: #c99c5b; margin-top: 0; }
                .box {
                  background: #23211e;
                  border: 1px solid #3a3630;
                  border-radius: 8px;
                  padding: 14px;
                  margin-top: 14px;
                  word-break: break-word;
                  font-size: 14px;
                }
                .label { color: #a89f91; font-size: 12px; margin-bottom: 4px; }
                a.btn {
                  display: inline-block;
                  margin-top: 20px;
                  padding: 12px 18px;
                  background: #c99c5b;
                  color: #171614;
                  text-decoration: none;
                  font-weight: bold;
                  border-radius: 6px;
                }
              </style>
            </head>
            <body>
              <h2>$safeTitle</h2>
              <div class="box">
                <div class="label">Details</div>
                <div>$safeDetail</div>
              </div>
              <div class="box">
                <div class="label">URL</div>
                <div>$safeUrl</div>
              </div>
              <a class="btn" href="$adminUrl">Reload Login</a>
            </body>
            </html>
        """.trimIndent()
        view?.loadDataWithBaseURL(adminUrl, html, "text/html", "UTF-8", null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        progressBar = findViewById(R.id.progressBar)

        webView.setBackgroundColor(Color.parseColor("#171614"))

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val targetUri = request?.url ?: return false
                val host = targetUri.host ?: return false

                return if (host == allowedHost || host.endsWith(".$allowedHost")) {
                    false
                } else {
                    startActivity(Intent(Intent.ACTION_VIEW, targetUri))
                    true
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                Log.d(tag, "onPageStarted: $url")
                progressBar.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                Log.d(tag, "onPageFinished: $url")
                progressBar.visibility = View.GONE
                swipeRefresh.isRefreshing = false
                cookieManager.flush()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    progressBar.visibility = View.GONE
                    swipeRefresh.isRefreshing = false
                    val desc = error?.description?.toString() ?: "Unknown WebView error"
                    val code = error?.errorCode ?: -1
                    showDiagnosticPage(
                        view,
                        "Load Error ($code)",
                        desc,
                        request.url?.toString() ?: adminUrl
                    )
                }
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                if (request?.isForMainFrame == true) {
                    val code = errorResponse?.statusCode ?: -1
                    val reason = errorResponse?.reasonPhrase ?: "HTTP Error"
                    if (code >= 400) {
                        progressBar.visibility = View.GONE
                        swipeRefresh.isRefreshing = false
                        showDiagnosticPage(
                            view,
                            "HTTP $code",
                            reason,
                            request.url?.toString() ?: adminUrl
                        )
                    }
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                if (newProgress >= 100) {
                    progressBar.visibility = View.GONE
                }
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                consoleMessage?.let {
                    Log.d(
                        tag,
                        "JS [${it.messageLevel()}] ${it.sourceId()}:${it.lineNumber()} -> ${it.message()}"
                    )
                }
                return super.onConsoleMessage(consoleMessage)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback

                return try {
                    val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                        type = "*/*"
                        addCategory(Intent.CATEGORY_OPENABLE)
                    }
                    fileChooserLauncher.launch(intent)
                    true
                } catch (_: Exception) {
                    this@MainActivity.filePathCallback = null
                    false
                }
            }
        }

        swipeRefresh.setOnRefreshListener {
            webView.reload()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        webView.loadUrl(adminUrl)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onStop() {
        super.onStop()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        webView.destroy()
        super.onDestroy()
    }
}
