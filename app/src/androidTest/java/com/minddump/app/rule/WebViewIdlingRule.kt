package com.minddump.app.rule

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.espresso.IdlingResource

class WebViewIdlingRule(private val webView: WebView) : IdlingResource {
    private var isIdle = false
    private var callback: IdlingResource.ResourceCallback? = null

    override fun isIdleNow(): Boolean = isIdle

    override fun registerIdleTransitionCallback(callback: IdlingResource.ResourceCallback) {
        this.callback = callback
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                isIdle = true
                callback.onTransitionToIdle()
            }
        }
    }

    override fun getName(): String = "WebViewIdlingRule"
}
