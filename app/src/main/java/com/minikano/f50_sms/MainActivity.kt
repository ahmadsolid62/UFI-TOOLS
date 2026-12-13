package com.minikano.f50_sms

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.ComponentActivity
import java.net.InetAddress
import java.net.UnknownHostException
import kotlin.system.exitProcess

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        WebView.setWebContentsDebuggingEnabled(true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            javaScriptCanOpenWindowsAutomatically = true
            allowFileAccessFromFileURLs = true
            allowUniversalAccessFromFileURLs = true
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url ?: return false
                val host = url.host ?: return false

                return if (host.contains("github.com")) {
                    // Open GitHub links in the external browser.
                    val intent = Intent(Intent.ACTION_VIEW, url)
                    view?.context?.startActivity(intent)
                    true
                } else {
                    // Keep all other links inside the WebView.
                    view?.loadUrl(url.toString())
                    true
                }
            }
        }

        webView.addJavascriptInterface(JSInterface(this), "KANO_INTERFACE_API")
        showLoadingDialog()
        // Resolve the gateway IP asynchronously.
        Thread {
            var gatewayIp = IPManager.getWifiGatewayIp(this)
            val ipAddr = resolveDomainToIpSync("ufi.ztedevice.com")

            if (gatewayIp != null && ipAddr != null) {
                if (ipAddr != gatewayIp) {
                    gatewayIp = ipAddr
                }

                // Update the UI on the main thread.
                runOnUiThread {
                    Toast.makeText(this, "نشانی دروازه فعلی: $gatewayIp", Toast.LENGTH_SHORT).show()
                    start(gatewayIp)
                }
            } else {
                runOnUiThread {
                    showAddressInputDialog(this) { inputAddress ->
                        if (isValidIPv4(inputAddress)) {
                            start(inputAddress)
                        } else {
                            Toast.makeText(this, "لطفاً یک نشانی IP وارد کنید!", Toast.LENGTH_SHORT).show()
                        }
                    }
                    Toast.makeText(this, "نشانی دروازه پیدا نشد", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private lateinit var loadingDialog: AlertDialog

    private fun showLoadingDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setCancelable(false)

        val progressBar = ProgressBar(this)
        val padding = 100
        progressBar.setPadding(padding, padding, padding, padding)
        builder.setView(progressBar)

        loadingDialog = builder.create()
        loadingDialog.show()
    }

    private fun dismissLoadingDialog() {
        if (::loadingDialog.isInitialized && loadingDialog.isShowing) {
            loadingDialog.dismiss()
        }
    }

    fun resolveDomainToIpSync(domain: String): String? {
        return try {
            val inetAddress = InetAddress.getByName(domain)
            inetAddress.hostAddress
        } catch (e: UnknownHostException) {
            e.printStackTrace()
            null
        }
    }

    private fun start(gatewayIp: String){
        // Start the web server.
        startWebServer(gatewayIp)
        Handler(Looper.getMainLooper()).postDelayed({
            // Load the local HTML page.
            webView.loadUrl("http://localhost:8090")
            dismissLoadingDialog()
        },500)
    }

    private fun isValidIPv4(ip: String): Boolean {
        val regex = "^((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)(:([0-9]{1,5}))?\$"
        return ip.matches(regex.toRegex())
    }

    private fun showAddressInputDialog(context: Context, onAddressEntered: (String) -> Unit) {
        val editText = EditText(context).apply {
            hint = "نشانی IP"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }

        // Add horizontal padding around the input field.
        val container = FrameLayout(context).apply {
            setPadding(24, 0, 24, 0)
            addView(editText)
        }

        val dialog = AlertDialog.Builder(context)
            .setTitle("وارد کردن نشانی IP")
            .setView(container)
            .setPositiveButton("تأیید", null)
            .setNegativeButton("خروج") { _, _ ->
                exitProcess(0)
            }
            .create().apply {
                setCanceledOnTouchOutside(false)
            }

        dialog.show()

        val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        positiveButton.setOnClickListener {
            val input = editText.text.toString().trim()
            if (!isValidIPv4(input)) {
                Toast.makeText(context, "نشانی IP واردشده معتبر نیست!", Toast.LENGTH_SHORT).show()
            } else {
                onAddressEntered(input)
                dialog.dismiss()
            }
        }
    }

    private fun startWebServer(gatewayIp:String) {
        // Start WebServer on a background thread.
        Thread {
            try {
                val webServer = WebServer(applicationContext, 8090, gatewayIp)
                webServer.start()
                Log.d("WebServer", "Server started successfully")
            } catch (e: Exception) {
                Log.e("WebServer", "Error starting server", e)
            }
        }.start()
    }
}
