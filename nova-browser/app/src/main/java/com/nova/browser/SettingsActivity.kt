package com.nova.browser

import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebViewDatabase
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider

class SettingsActivity : AppCompatActivity() {

    private lateinit var tvTextSize: android.widget.TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        val switchAdblock = findViewById<MaterialSwitch>(R.id.switch_adblock)
        val switchDesktop = findViewById<MaterialSwitch>(R.id.switch_desktop)
        val switchJs = findViewById<MaterialSwitch>(R.id.switch_js)
        val switchCookies = findViewById<MaterialSwitch>(R.id.switch_cookies)
        val sliderTextSize = findViewById<Slider>(R.id.slider_text_size)
        tvTextSize = findViewById(R.id.tv_text_size)
        val radioDdg = findViewById<android.widget.RadioButton>(R.id.radio_ddg)
        val radioGoogle = findViewById<android.widget.RadioButton>(R.id.radio_google)
        val radioBing = findViewById<android.widget.RadioButton>(R.id.radio_bing)
        val radioBrave = findViewById<android.widget.RadioButton>(R.id.radio_brave)
        val radioStartpage = findViewById<android.widget.RadioButton>(R.id.radio_startpage)

        switchAdblock.isChecked = Prefs.adblock
        switchDesktop.isChecked = Prefs.desktop
        switchJs.isChecked = Prefs.javascript
        switchCookies.isChecked = Prefs.cookies
        sliderTextSize.value = Prefs.textSize.toFloat().coerceIn(50f, 200f)
        updateTextSizeLabel()
        when (Prefs.engine) {
            "google" -> radioGoogle.isChecked = true
            "bing" -> radioBing.isChecked = true
            "brave" -> radioBrave.isChecked = true
            "startpage" -> radioStartpage.isChecked = true
            else -> radioDdg.isChecked = true
        }

        switchAdblock.setOnCheckedChangeListener { _, checked ->
            Prefs.adblock = checked
            Prefs.save(this)
        }
        switchDesktop.setOnCheckedChangeListener { _, checked ->
            Prefs.desktop = checked
            Prefs.save(this)
        }
        switchJs.setOnCheckedChangeListener { _, checked ->
            Prefs.javascript = checked
            Prefs.save(this)
        }
        switchCookies.setOnCheckedChangeListener { _, checked ->
            Prefs.cookies = checked
            Prefs.save(this)
            try {
                CookieManager.getInstance().setAcceptCookie(checked)
            } catch (_: Exception) {
            }
        }
        sliderTextSize.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                Prefs.textSize = value.toInt()
                Prefs.save(this)
                updateTextSizeLabel()
            }
        }
        findViewById<android.widget.RadioGroup>(R.id.radio_engines)
            .setOnCheckedChangeListener { _, checkedId ->
                Prefs.engine = when (checkedId) {
                    R.id.radio_google -> "google"
                    R.id.radio_bing -> "bing"
                    R.id.radio_brave -> "brave"
                    R.id.radio_startpage -> "startpage"
                    else -> "ddg"
                }
                Prefs.save(this)
            }

        findViewById<android.widget.Button?>(R.id.btn_clear_data)?.let { btn ->
            btn.setOnClickListener {
                MaterialAlertDialogBuilder(this)
                    .setTitle("Effacer les données")
                    .setMessage(
                        "Cookies, cache, stockage Web, historique de navigation et données de formulaire seront supprimés."
                    )
                    .setPositiveButton(R.string.ok) { _, _ -> clearBrowsingData() }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun updateTextSizeLabel() {
        tvTextSize.text = "Taille du texte : ${Prefs.textSize} %"
    }

    private fun clearBrowsingData() {
        try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
            WebViewDatabase.getInstance(this).clearFormData()
            WebViewDatabase.getInstance(this).clearHttpAuthUsernamePassword()
            BrowserDb(this).clearTable("history")
            Toast.makeText(this, "Données effacées", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, e.message ?: "Erreur", Toast.LENGTH_SHORT).show()
        }
    }
}
