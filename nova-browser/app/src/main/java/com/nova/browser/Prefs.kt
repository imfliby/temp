package com.nova.browser

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private const val NAME = "nova_prefs"

    private fun sp(context: Context): SharedPreferences =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var adblock: Boolean = true
    var javascript: Boolean = true
    var cookies: Boolean = true
    var desktop: Boolean = false
    var textSize: Int = 100
    var engine: String = "ddg"

    fun load(context: Context) {
        val s = sp(context)
        adblock = s.getBoolean("adblock", true)
        javascript = s.getBoolean("javascript", true)
        cookies = s.getBoolean("cookies", true)
        desktop = s.getBoolean("desktop", false)
        textSize = s.getInt("text_size", 100)
        engine = s.getString("engine", "ddg") ?: "ddg"
    }

    fun save(context: Context) {
        sp(context).edit()
            .putBoolean("adblock", adblock)
            .putBoolean("javascript", javascript)
            .putBoolean("cookies", cookies)
            .putBoolean("desktop", desktop)
            .putInt("text_size", textSize)
            .putString("engine", engine)
            .apply()
    }

    fun searchUrl(query: String): String {
        val enc = android.net.Uri.encode(query)
        return when (engine) {
            "google" -> "https://www.google.com/search?q=$enc"
            "bing" -> "https://www.bing.com/search?q=$enc"
            "brave" -> "https://search.brave.com/search?q=$enc"
            "startpage" -> "https://www.startpage.com/sp/search?query=$enc"
            else -> "https://duckduckgo.com/?q=$enc"
        }
    }
}
