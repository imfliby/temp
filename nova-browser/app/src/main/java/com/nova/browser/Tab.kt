package com.nova.browser

import android.webkit.WebView

class Tab(val id: Long, val incognito: Boolean) {
    lateinit var webView: WebView
    var title: String = "Nouvel onglet"
    var url: String = ""
    var desktop: Boolean = false
}
