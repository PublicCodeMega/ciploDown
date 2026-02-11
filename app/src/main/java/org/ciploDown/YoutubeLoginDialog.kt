package org.ciploDown

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import android.view.Window
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

class YoutubeLoginDialog(
    context: Context,
    private val onLoginComplete: (String) -> Unit
) : Dialog(context) {

    private lateinit var webView: WebView
    private var backPressedCallback: OnBackPressedCallback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestWindowFeature(Window.FEATURE_NO_TITLE)

        webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                userAgentString = Constants.USER_AGENT
            }

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val cookies = CookieManager.getInstance().getCookie(url)
                    if (cookies != null && (cookies.contains("LOGIN_INFO") || cookies.contains("SID"))) {
                        onLoginComplete(cookies)
                        dismiss()
                    }
                }
            }
        }
        setContentView(webView)
        window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setupBackNavigation()
        webView.loadUrl(Constants.URL_ACCOUNT_YOUTUBE)
    }

    private fun setupBackNavigation() {
        val activity = context as? ComponentActivity
        if (activity != null) {
            backPressedCallback = object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        isEnabled = false
                        dismiss()
                    }
                }
            }
            activity.onBackPressedDispatcher.addCallback(activity, backPressedCallback!!)
        }
    }

    override fun onStop() {
        super.onStop()
        backPressedCallback?.remove()
    }
}