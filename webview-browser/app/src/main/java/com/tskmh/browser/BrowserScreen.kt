package com.tskmh.browser

import android.app.Activity
import android.content.SharedPreferences
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class TabState(val id: String, val url: String, val title: String)
data class Bookmark(val title: String, val url: String)
data class HistoryEntry(val title: String, val url: String, val time: Long)

private fun normalizeUrl(input: String): String {
    val t = input.trim()
    if (t.isEmpty() || t == "about:home") return "about:home"
    val looksLikeUrl = t.startsWith("http://") || t.startsWith("https://") ||
        (!t.contains(" ") && t.contains(".") && !t.endsWith("."))
    return if (looksLikeUrl) {
        if (t.startsWith("http")) t else "https://$t"
    } else {
        "https://duckduckgo.com/?q=" + android.net.Uri.encode(t)
    }
}

private fun hostOf(url: String): String {
    return runCatching { android.net.Uri.parse(url).host ?: url }.getOrDefault(url)
}

private fun loadBookmarks(prefs: SharedPreferences): List<Bookmark> {
    val raw = prefs.getString("bookmarks", null) ?: return emptyList()
    return runCatching {
        val a = JSONArray(raw)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Bookmark(o.getString("title"), o.getString("url"))
        }
    }.getOrDefault(emptyList())
}

private fun saveBookmarks(prefs: SharedPreferences, items: List<Bookmark>) {
    val a = JSONArray()
    items.forEach { a.put(JSONObject().put("title", it.title).put("url", it.url)) }
    prefs.edit().putString("bookmarks", a.toString()).apply()
}

private fun loadHistory(prefs: SharedPreferences): List<HistoryEntry> {
    val raw = prefs.getString("history", null) ?: return emptyList()
    return runCatching {
        val a = JSONArray(raw)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            HistoryEntry(o.getString("title"), o.getString("url"), o.getLong("time"))
        }
    }.getOrDefault(emptyList())
}

private fun saveHistory(prefs: SharedPreferences, items: List<HistoryEntry>) {
    val a = JSONArray()
    items.takeLast(200).forEach {
        a.put(JSONObject().put("title", it.title).put("url", it.url).put("time", it.time))
    }
    prefs.edit().putString("history", a.toString()).apply()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(prefs: SharedPreferences) {
    val context = LocalContext.current
    val webViews = remember { mutableMapOf<String, WebView>() }
    val tabs = remember { mutableStateListOf<TabState>() }
    var currentTabId by remember { mutableStateOf("") }
    var urlField by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(1f) }
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var showTabs by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val bookmarks = remember {
        mutableStateListOf<Bookmark>().apply { addAll(loadBookmarks(prefs)) }
    }
    val history = remember {
        mutableStateListOf<HistoryEntry>().apply { addAll(loadHistory(prefs)) }
    }

    fun currentTab(): TabState? = tabs.firstOrNull { it.id == currentTabId }

    fun updateTab(id: String, transform: (TabState) -> TabState) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index >= 0) tabs[index] = transform(tabs[index])
    }

    fun newTab(url: String = "about:home") {
        val tab = TabState(UUID.randomUUID().toString(), url, "Accueil")
        tabs.add(tab)
        currentTabId = tab.id
    }

    fun closeTab(id: String) {
        webViews.remove(id)?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        val index = tabs.indexOfFirst { it.id == id }
        if (index >= 0) tabs.removeAt(index)
        if (currentTabId == id) {
            currentTabId = tabs.lastOrNull()?.id ?: ""
            if (currentTabId.isEmpty() && tabs.isEmpty()) newTab()
        }
    }

    fun exitFullscreen() {
        fullscreenCallback?.onCustomViewHidden()
        fullscreenView = null
        fullscreenCallback = null
    }

    fun navigate(input: String) {
        val target = normalizeUrl(input)
        val tab = currentTab() ?: return
        if (target == "about:home") {
            updateTab(tab.id) { it.copy(url = "about:home", title = "Accueil") }
        } else {
            updateTab(tab.id) { it.copy(url = target, title = hostOf(target)) }
            webViews[tab.id]?.loadUrl(target)
        }
    }

    fun toggleBookmark() {
        val tab = currentTab() ?: return
        if (tab.url == "about:home") return
        val existing = bookmarks.firstOrNull { it.url == tab.url }
        if (existing != null) {
            bookmarks.removeAll { it.url == tab.url }
        } else {
            bookmarks.add(Bookmark(tab.title.ifBlank { hostOf(tab.url) }, tab.url))
        }
        saveBookmarks(prefs, bookmarks.toList())
    }

    fun recordVisit(url: String, title: String) {
        if (url.startsWith("data:") || url == "about:home") return
        history.removeAll { it.url == url }
        history.add(HistoryEntry(title.ifBlank { hostOf(url) }, url, System.currentTimeMillis()))
        if (history.size > 200) history.removeAt(0)
        saveHistory(prefs, history.toList())
    }

    fun isBookmarked(url: String) = bookmarks.any { it.url == url }

    LaunchedEffect(Unit) {
        if (tabs.isEmpty()) newTab()
    }

    val activeTab = currentTab()
    LaunchedEffect(currentTabId, activeTab?.url) {
        urlField = if (activeTab?.url == "about:home") "" else activeTab?.url ?: ""
    }

    BackHandler {
        if (fullscreenView != null) {
            exitFullscreen()
            return@BackHandler
        }
        val wv = webViews[currentTabId]
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else if (tabs.size > 1) {
            closeTab(currentTabId)
        } else {
            (context as? Activity)?.finish()
        }
    }

    LaunchedEffect(fullscreenView) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        if (fullscreenView != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= 30) {
                window.insetsController?.let { controller ->
                    controller.systemBarsBehavior =
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsets.Type.systemBars())
                }
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= 30) {
                window.insetsController?.show(WindowInsets.Type.systemBars())
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
        }
    }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = urlField,
                        onValueChange = { urlField = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Rechercher ou saisir une URL") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { navigate(urlField) }),
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    )
                    IconButton(onClick = {
                        webViews[currentTabId]?.reload()
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Recharger")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            val tab = currentTab()
                            if (tab != null && tab.url != "about:home") {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (isBookmarked(tab.url)) "Retirer des favoris"
                                            else "Ajouter aux favoris"
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Star,
                                            contentDescription = null,
                                            tint = if (isBookmarked(tab.url)) Color(0xFFFFB300)
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        toggleBookmark()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Favoris") },
                                leadingIcon = { Icon(Icons.Default.Star, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    showBookmarks = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Historique") },
                                leadingIcon = { Icon(Icons.Default.List, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    showHistory = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Nouvel onglet") },
                                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    newTab()
                                }
                            )
                        }
                    }
                }
                if (progress < 1f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(onClick = { webViews[currentTabId]?.goBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Précédent")
                    }
                    IconButton(onClick = { webViews[currentTabId]?.goForward() }) {
                        Icon(Icons.Default.ArrowForward, contentDescription = "Suivant")
                    }
                    IconButton(onClick = { navigate("about:home") }) {
                        Icon(Icons.Default.Home, contentDescription = "Accueil")
                    }
                    IconButton(onClick = { showTabs = true }) {
                        BadgedBox(
                            badge = {
                                if (tabs.size > 1) {
                                    Badge { Text("${tabs.size}") }
                                }
                            }
                        ) {
                            Icon(Icons.Default.List, contentDescription = "Onglets")
                        }
                    }
                    IconButton(onClick = { showBookmarks = true }) {
                        Icon(Icons.Default.Star, contentDescription = "Favoris")
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (activeTab != null) {
                key(activeTab.id) {
                    if (activeTab.url == "about:home") {
                        HomeContent(
                            onNavigate = { navigate(it) },
                            bookmarkedSites = bookmarks.toList()
                        )
                    } else {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                webViews[activeTab.id] ?: WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    settings.loadWithOverviewMode = true
                                    settings.useWideViewPort = true
                                    webViewClient = object : WebViewClient() {
                                        override fun doUpdateVisitedHistory(
                                            view: WebView,
                                            url: String?,
                                            isReload: Boolean
                                        ) {
                                            url ?: return
                                            if (url.startsWith("data:")) return
                                            updateTab(activeTab.id) {
                                                it.copy(url = url, title = view.title ?: hostOf(url))
                                            }
                                            recordVisit(url, view.title ?: "")
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(
                                            view: WebView?,
                                            newProgress: Int
                                        ) {
                                            progress = newProgress / 100f
                                        }

                                        override fun onShowCustomView(
                                            view: View,
                                            callback: CustomViewCallback
                                        ) {
                                            if (fullscreenView != null) {
                                                callback.onCustomViewHidden()
                                                return
                                            }
                                            fullscreenCallback = callback
                                            fullscreenView = view
                                        }

                                        override fun onHideCustomView() {
                                            fullscreenCallback = null
                                            fullscreenView = null
                                        }
                                    }
                                    loadUrl(activeTab.url)
                                    webViews[activeTab.id] = this
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (fullscreenView != null) {
        key(fullscreenView) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                fullscreenView?.let { fv ->
                    AndroidView(
                        factory = { fv },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (showTabs) {
        ModalBottomSheet(onDismissRequest = { showTabs = false }) {
            Text(
                "Onglets",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                items(tabs, key = { it.id }) { tab ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                currentTabId = tab.id
                                showTabs = false
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                tab.title,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (tab.url == "about:home") "Page d'accueil" else hostOf(tab.url),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { closeTab(tab.id) }) {
                            Icon(Icons.Default.Close, contentDescription = "Fermer l'onglet")
                        }
                    }
                }
            }
            TextButton(
                onClick = {
                    newTab()
                    showTabs = false
                },
                modifier = Modifier.padding(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Nouvel onglet")
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showBookmarks) {
        ModalBottomSheet(onDismissRequest = { showBookmarks = false }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Favoris",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (bookmarks.isNotEmpty()) {
                    TextButton(onClick = {
                        bookmarks.clear()
                        saveBookmarks(prefs, emptyList())
                    }) {
                        Text("Tout effacer")
                    }
                }
            }
            if (bookmarks.isEmpty()) {
                Text(
                    "Aucun favori.\nUtilise le menu ⋮ pour en ajouter.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(bookmarks, key = { it.url }) { bm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    navigate(bm.url)
                                    showBookmarks = false
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFB300)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bm.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    hostOf(bm.url),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = {
                                bookmarks.removeAll { it.url == bm.url }
                                saveBookmarks(prefs, bookmarks.toList())
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Supprimer")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showHistory) {
        ModalBottomSheet(onDismissRequest = { showHistory = false }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Historique",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (history.isNotEmpty()) {
                    TextButton(onClick = {
                        history.clear()
                        saveHistory(prefs, emptyList())
                    }) {
                        Text("Tout effacer")
                    }
                }
            }
            if (history.isEmpty()) {
                Text(
                    "Historique vide.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(history.asReversed(), key = { it.url + it.time }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    navigate(entry.url)
                                    showHistory = false
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.List,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    hostOf(entry.url),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun HomeContent(
    onNavigate: (String) -> Unit,
    bookmarkedSites: List<Bookmark>
) {
    var search by remember { mutableStateOf("") }
    val quickLinks = listOf(
        "Google" to "https://www.google.com",
        "YouTube" to "https://www.youtube.com",
        "GitHub" to "https://github.com",
        "Wikipédia" to "https://fr.wikipedia.org",
        "Reddit" to "https://www.reddit.com"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            "Nova",
            fontSize = 48.sp,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "Navigateur",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(32.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Rechercher avec DuckDuckGo…") },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (search.isNotBlank()) onNavigate(search)
            }),
            trailingIcon = {
                IconButton(onClick = { if (search.isNotBlank()) onNavigate(search) }) {
                    Icon(Icons.Default.Search, contentDescription = "Rechercher")
                }
            }
        )
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            quickLinks.take(3).forEach { (name, url) ->
                QuickLinkChip(name) { onNavigate(url) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            quickLinks.drop(3).forEach { (name, url) ->
                QuickLinkChip(name) { onNavigate(url) }
            }
        }
        if (bookmarkedSites.isNotEmpty()) {
            Spacer(Modifier.height(32.dp))
            Text(
                "Tes favoris",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            bookmarkedSites.take(6).forEach { bm ->
                Text(
                    "★ ${bm.title}",
                    modifier = Modifier
                        .clickable { onNavigate(bm.url) }
                        .padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
fun QuickLinkChip(name: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(
                MaterialTheme.colorScheme.primaryContainer,
                RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            name,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Medium
        )
    }
}
