package com.nova.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.ValueCallback
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity() {

    companion object {
        const val HOME_URL = "file:///android_asset/home.html"
        const val DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64; rv:121.0) Gecko/20100101 Firefox/121.0"
    }

    private lateinit var db: BrowserDb
    private val tabs = mutableListOf<Tab>()
    private var current = -1
    private var nextTabId = 1L

    private lateinit var container: FrameLayout
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var etUrl: EditText
    private lateinit var progress: LinearProgressIndicator
    private lateinit var btnBack: ImageButton
    private lateinit var btnForward: ImageButton
    private lateinit var ivShield: ImageView

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var fileCallback: android.webkit.ValueCallback<Array<Uri>>? = null

    private val libraryLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val url = result.data?.getStringExtra("open_url")
            if (!url.isNullOrEmpty()) newTab(incognito = false, url = url)
        }

    private val settingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            applyPrefsToTabs()
            tabs.forEach { it.webView.clearCache(true) }
            val t = currentTab()
            if (t != null && t.url.isNotEmpty() && t.url != HOME_URL) t.webView.reload()
            updateUi()
        }

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val cb = fileCallback
            fileCallback = null
            cb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.load(this)
        db = BrowserDb(this)
        setContentView(R.layout.activity_main)

        container = findViewById(R.id.container_tabs)
        fullscreenContainer = findViewById(R.id.container_fullscreen)
        swipe = findViewById(R.id.swipe)
        etUrl = findViewById(R.id.et_url)
        progress = findViewById(R.id.progress)
        btnBack = findViewById(R.id.btn_back)
        btnForward = findViewById(R.id.btn_forward)
        ivShield = findViewById(R.id.iv_shield)

        try {
            CookieManager.getInstance().setAcceptCookie(Prefs.cookies)
        } catch (_: Exception) {
        }

        etUrl.setOnEditorActionListener { _, actionId, event ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                loadFromBar()
                true
            } else false
        }

        etUrl.setOnFocusChangeListener { _, focused ->
            if (focused) {
                etUrl.setText(currentTab()?.url ?: "")
                etUrl.selectAll()
            } else {
                updateUrlBar()
            }
        }

        swipe.setOnRefreshListener { currentTab()?.webView?.reload() }
        swipe.setColorSchemeColors(ContextCompat.getColor(this, R.color.purple_primary))

        btnBack.setOnClickListener { currentTab()?.webView?.goBack() }
        btnForward.setOnClickListener { currentTab()?.webView?.goForward() }
        findViewById<ImageButton>(R.id.btn_home).setOnClickListener {
            currentTab()?.let { loadIn(it, HOME_URL) }
        }
        findViewById<ImageButton>(R.id.btn_reload_small).setOnClickListener {
            currentTab()?.webView?.reload()
        }
        findViewById<ImageButton>(R.id.btn_tabs).setOnClickListener { showTabSwitcher() }
        findViewById<ImageButton>(R.id.btn_menu).setOnClickListener { showMenu(it) }

        val started = intent?.dataString
        if (savedInstanceState == null) {
            newTab(incognito = false, url = started)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = intent.dataString
        if (!url.isNullOrEmpty()) newTab(incognito = false, url = url)
    }

    private fun currentTab(): Tab? = tabs.getOrNull(current)

    private fun newTab(incognito: Boolean, url: String? = HOME_URL, switch: Boolean = true): Tab {
        val tab = Tab(nextTabId++, incognito)
        tab.webView = createWebView(tab)
        container.addView(
            tab.webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        tab.webView.visibility = View.GONE
        tabs.add(tab)
        if (switch) {
            switchTo(tabs.size - 1)
        }
        if (url != null && url.isNotEmpty()) {
            loadIn(tab, url)
        }
        return tab
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun createWebView(tab: Tab): WebView {
        val web = WebView(this)
        tab.desktop = Prefs.desktop
        with(web.settings) {
            javaScriptEnabled = Prefs.javascript
            domStorageEnabled = true
            databaseEnabled = true
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            textZoom = Prefs.textSize
            userAgentString = if (tab.desktop) DESKTOP_UA
            else WebSettings.getDefaultUserAgent(this@MainActivity)
            if (tab.incognito) {
                cacheMode = WebSettings.LOAD_NO_CACHE
                saveFormData = false
            }
        }
        try {
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, Prefs.cookies && !tab.incognito)
        } catch (_: Exception) {
        }
        val bgAttr = obtainStyledAttributes(intArrayOf(android.R.attr.colorBackground))
        web.setBackgroundColor(bgAttr.getColor(0, ContextCompat.getColor(this, R.color.white)))
        bgAttr.recycle()
        web.addJavascriptInterface(HomeBridge(), "Nova")

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                return handleExternalUrl(url)
            }

            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                if (Prefs.adblock && !tab.incognito && AdBlocker.isBlocked(request.url.toString())) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                tab.url = url
                if (currentTab() === tab) {
                    updateUrlBar()
                    progress.visibility = View.VISIBLE
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                tab.url = url
                tab.title = view.title ?: tab.title
                if (!tab.incognito) db.addHistory(url, view.title ?: url)
                if (currentTab() === tab) {
                    updateUi()
                    swipe.isRefreshing = false
                }
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (currentTab() === tab) {
                    if (newProgress < 100) {
                        progress.visibility = View.VISIBLE
                        progress.setProgressCompat(newProgress, true)
                    } else {
                        progress.visibility = View.GONE
                        swipe.isRefreshing = false
                    }
                }
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                super.onReceivedTitle(view, title)
                tab.title = title ?: tab.title
                if (currentTab() === tab) updateUi()
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) {
                    callback.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                fullscreenContainer.addView(view)
                fullscreenContainer.visibility = View.VISIBLE
                hideSystemBars()
            }

            override fun onHideCustomView() {
                exitFullscreen()
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message
            ): Boolean {
                val t = newTab(incognito = tab.incognito, url = null, switch = true)
                (resultMsg.obj as WebView.WebViewTransport).webView = t.webView
                resultMsg.sendToTarget()
                return true
            }

            override fun onShowFileChooser(
                webView: WebView,
                callback: android.webkit.ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                val intent = params.createIntent()
                return try {
                    fileChooserLauncher.launch(intent)
                    true
                } catch (_: Exception) {
                    fileCallback = null
                    false
                }
            }
        }

        web.setOnScrollChangeListener { v, _, _, _, _ ->
            swipe.isEnabled = !(v as View).canScrollVertically(-1)
        }

        web.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            download(url, userAgent, contentDisposition, mimeType)
        }

        web.setOnLongClickListener {
            val hit = web.hitTestResult
            val link = hit.extra
            if ((hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                    hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) && link != null
            ) {
                showLinkMenu(link)
                true
            } else false
        }

        return web
    }

    private fun handleExternalUrl(url: String): Boolean {
        val scheme = Uri.parse(url).scheme ?: return false
        return when (scheme) {
            "http", "https", "file", "about", "data" -> false
            "mailto", "tel", "sms" -> {
                openExternal(url)
                true
            }
            "intent" -> {
                openExternal(url)
                true
            }
            else -> {
                openExternal(url)
                true
            }
        }
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "Aucune application pour ce lien", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadIn(tab: Tab, url: String) {
        tab.url = url
        if (currentTab() === tab) {
            progress.visibility = View.VISIBLE
        }
        tab.webView.loadUrl(url)
    }

    private fun switchTo(index: Int) {
        current = index
        tabs.forEachIndexed { i, t ->
            t.webView.visibility = if (i == index) View.VISIBLE else View.GONE
        }
        updateUi()
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val tab = tabs[index]
        container.removeView(tab.webView)
        tab.webView.destroy()
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            current = -1
            newTab(incognito = false, url = HOME_URL)
        } else {
            switchTo(if (index >= tabs.size) tabs.size - 1 else index)
        }
    }

    private fun updateUrlBar() {
        val tab = currentTab() ?: return
        if (etUrl.hasFocus()) return
        etUrl.setText(if (tab.url == HOME_URL) "" else tab.url)
    }

    private fun updateUi() {
        updateUrlBar()
        val tab = currentTab()
        val canBack = tab?.webView?.canGoBack() == true
        val canFwd = tab?.webView?.canGoForward() == true
        btnBack.isEnabled = canBack
        btnBack.alpha = if (canBack) 1f else 0.35f
        btnForward.isEnabled = canFwd
        btnForward.alpha = if (canFwd) 1f else 0.35f
        ivShield.setColorFilter(
            ContextCompat.getColor(
                this,
                if (Prefs.adblock) R.color.purple_primary else android.R.color.darker_gray
            )
        )
        title = tab?.title
    }

    private fun loadFromBar() {
        val q = etUrl.text.toString().trim()
        if (q.isEmpty()) return
        etUrl.clearFocus()
        hideKeyboard()
        val url = when {
            q.startsWith("http://") || q.startsWith("https://") ||
                q.startsWith("file://") || q.startsWith("about:") -> q
            q.contains(" ") -> Prefs.searchUrl(q)
            q.contains(".") -> "https://$q"
            q.startsWith("localhost") -> "http://$q"
            else -> Prefs.searchUrl(q)
        }
        currentTab()?.let { loadIn(it, url) }
    }

    private fun hideKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
            ?.hideSoftInputFromWindow(etUrl.windowToken, 0)
    }

    private fun showMenu(anchor: View) {
        val popup = androidx.appcompat.widget.PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.menu_main, popup.menu)
        val tab = currentTab()
        val bookmarked = tab?.url?.let { db.isBookmarked(it) } == true
        popup.menu.findItem(R.id.action_bookmark).setTitle(
            if (bookmarked) R.string.remove_bookmark else R.string.add_bookmark
        )
        popup.menu.findItem(R.id.action_desktop).setTitle(
            if (tab?.desktop == true) R.string.mobile_mode else R.string.desktop_mode
        )
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_new_tab -> {
                    newTab(incognito = false, url = HOME_URL)
                    true
                }
                R.id.action_incognito -> {
                    newTab(incognito = true, url = HOME_URL)
                    true
                }
                R.id.action_bookmark -> {
                    toggleBookmark(bookmarked)
                    true
                }
                R.id.action_find -> {
                    showFindDialog()
                    true
                }
                R.id.action_desktop -> {
                    toggleDesktop()
                    true
                }
                R.id.action_share -> {
                    tab?.url?.takeIf { it.isNotEmpty() }?.let {
                        startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, it)
                                },
                                getString(R.string.share)
                            )
                        )
                    }
                    true
                }
                R.id.action_copy -> {
                    tab?.url?.takeIf { it.isNotEmpty() }?.let {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("url", it))
                        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
                    }
                    true
                }
                R.id.action_open_ext -> {
                    tab?.url?.takeIf { it.isNotEmpty() && !it.startsWith("file:") }?.let { openExternal(it) }
                    true
                }
                R.id.action_bookmarks -> { openLibrary(0); true }
                R.id.action_history -> { openLibrary(1); true }
                R.id.action_downloads -> { openLibrary(2); true }
                R.id.action_settings -> {
                    settingsLauncher.launch(Intent(this, SettingsActivity::class.java))
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun openLibrary(tabIndex: Int) {
        val i = Intent(this, LibraryActivity::class.java)
        i.putExtra("tab", tabIndex)
        libraryLauncher.launch(i)
    }

    private fun toggleBookmark(bookmarked: Boolean) {
        val tab = currentTab() ?: return
        if (tab.url.isEmpty() || tab.url == HOME_URL) return
        if (bookmarked) {
            db.removeBookmark(tab.url)
            Toast.makeText(this, R.string.bookmark_removed, Toast.LENGTH_SHORT).show()
        } else {
            db.addBookmark(tab.url, tab.title.ifEmpty { tab.url })
            Toast.makeText(this, R.string.bookmark_added, Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleDesktop() {
        val tab = currentTab() ?: return
        tab.desktop = !tab.desktop
        tab.webView.settings.userAgentString =
            if (tab.desktop) DESKTOP_UA
            else WebSettings.getDefaultUserAgent(this)
        tab.webView.reload()
    }

    private fun showLinkMenu(url: String) {
        val items = arrayOf(
            getString(R.string.open_in_new_tab),
            getString(R.string.copy_link),
            getString(R.string.share),
            getString(R.string.open_external)
        )
        MaterialAlertDialogBuilder(this)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> newTab(incognito = currentTab()?.incognito == true, url = url)
                    1 -> {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("url", url))
                        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
                    }
                    2 -> startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, url)
                            },
                            getString(R.string.share)
                        )
                    )
                    3 -> openExternal(url)
                }
            }
            .show()
    }

    private fun showTabSwitcher() {
        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 24, 0, 24)
        }
        val header = TextView(this).apply {
            text = getString(R.string.tabs) + " (${tabs.size})"
            textSize = 18f
            setPadding(48, 0, 48, 16)
        }
        root.addView(header)

        val recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = TabsAdapter(dialog)
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        root.addView(recycler)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(24, 8, 24, 8)
        }
        fun newTabButton(label: String, incognito: Boolean): TextView {
            return TextView(this@MainActivity).apply {
                text = label
                textSize = 15f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.purple_primary))
                setPadding(24, 24, 24, 24)
                setOnClickListener {
                    dialog.dismiss()
                    newTab(incognito = incognito, url = HOME_URL)
                }
            }
        }
        val b1 = newTabButton(getString(R.string.new_tab), false)
        val b2 = newTabButton(getString(R.string.incognito), true)
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).let {
            b1.layoutParams = it
            b2.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(b1)
        row.addView(b2)
        root.addView(row)
        dialog.setContentView(root)
        dialog.show()
    }

    private fun showFindDialog() {
        val tab = currentTab() ?: return
        val inputLayout = TextInputLayout(this).apply {
            val pad = (resources.displayMetrics.density * 20).toInt()
            setPadding(pad, pad / 2, pad, 0)
            hint = getString(R.string.find_in_page)
        }
        val input = TextInputEditText(inputLayout.context)
        inputLayout.addView(input)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.find_in_page)
            .setView(inputLayout)
            .setPositiveButton("Suivant", null)
            .setNeutralButton("Precedent", null)
            .setNegativeButton(R.string.cancel, null)
            .show()

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                s?.toString()?.takeIf { it.length > 1 }?.let { tab.webView.findAllAsync(it) }
            }
        })
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
            tab.webView.findNext(true)
        }
        dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
            tab.webView.findNext(false)
        }
        dialog.setOnDismissListener { tab.webView.clearMatches() }
    }

    private fun download(
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?
    ) {
        try {
            val name = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(name)
                .setDescription("Nova Browser")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            if (!mimeType.isNullOrEmpty()) request.setMimeType(mimeType)
            if (userAgent.isNotBlank()) request.addRequestHeader("User-Agent", userAgent)
            CookieManager.getInstance().getCookie(url)?.let {
                request.addRequestHeader("Cookie", it)
            }
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(this, R.string.download_started, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, e.message ?: "Erreur de téléchargement", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun showSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.systemBars())
    }

    private fun exitFullscreen() {
        fullscreenContainer.removeAllViews()
        fullscreenContainer.visibility = View.GONE
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        showSystemBars()
    }

    private fun applyPrefsToTabs() {
        try {
            CookieManager.getInstance().setAcceptCookie(Prefs.cookies)
        } catch (_: Exception) {
        }
        tabs.forEach { tab ->
            tab.webView.settings.javaScriptEnabled = Prefs.javascript
            tab.webView.settings.textZoom = Prefs.textSize
            try {
                CookieManager.getInstance()
                    .setAcceptThirdPartyCookies(tab.webView, Prefs.cookies && !tab.incognito)
            } catch (_: Exception) {
            }
        }
    }

    override fun onPause() {
        super.onPause()
        tabs.forEach { it.webView.onPause() }
    }

    override fun onResume() {
        super.onResume()
        tabs.forEach { it.webView.onResume() }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (customView != null) {
            exitFullscreen()
            return
        }
        val tab = currentTab() ?: run { finish(); return }
        if (tab.webView.canGoBack()) {
            tab.webView.goBack()
        } else if (tabs.size == 1) {
            finish()
        } else {
            closeTab(current)
        }
    }

    override fun onDestroy() {
        tabs.forEach { it.webView.destroy() }
        tabs.clear()
        super.onDestroy()
    }

    private inner class TabsAdapter(private val dialog: BottomSheetDialog) :
        RecyclerView.Adapter<TabsAdapter.VH>() {

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val title: TextView = view.findViewById(R.id.tv_tab_title)
            val url: TextView = view.findViewById(R.id.tv_tab_url)
            val close: ImageButton = view.findViewById(R.id.btn_close_tab)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = layoutInflater.inflate(R.layout.item_tab, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = tabs.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val tab = tabs[position]
            holder.title.text = tab.title
            holder.url.text = tab.url.ifEmpty { "Nouvel onglet" }
            holder.itemView.setOnClickListener {
                dialog.dismiss()
                switchTo(position)
            }
            holder.close.setOnClickListener {
                val wasCurrent = position == current
                closeTab(position)
                dialog.dismiss()
                if (!wasCurrent) showTabSwitcher()
            }
        }
    }

    inner class HomeBridge {
        @android.webkit.JavascriptInterface
        fun search(query: String) {
            val url = Prefs.searchUrl(query)
            runOnUiThread {
                val tab = currentTab() ?: return@runOnUiThread
                if (tab.url.startsWith(HOME_URL)) loadIn(tab, url)
            }
        }

        @android.webkit.JavascriptInterface
        fun open(url: String) {
            runOnUiThread {
                val tab = currentTab() ?: return@runOnUiThread
                if (tab.url.startsWith(HOME_URL) && (url.startsWith("http://") || url.startsWith("https://"))) {
                    loadIn(tab, url)
                }
            }
        }
    }
}
