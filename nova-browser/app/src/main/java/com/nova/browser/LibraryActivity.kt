package com.nova.browser

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.os.Bundle
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText

class LibraryActivity : AppCompatActivity() {

    private lateinit var db: BrowserDb
    private lateinit var adapter: EntriesAdapter
    private lateinit var recycler: RecyclerView
    private lateinit var emptyView: View
    private lateinit var emptyText: TextView
    private lateinit var searchLayout: View
    private lateinit var etSearch: TextInputEditText
    private lateinit var toolbar: MaterialToolbar
    private var mode = 0
    private var currentEntries: List<Entry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_library)
        db = BrowserDb(this)
        mode = intent.getIntExtra("tab", 0)

        toolbar = findViewById(R.id.toolbar)
        recycler = findViewById(R.id.recycler)
        emptyView = findViewById(R.id.empty_view)
        emptyText = findViewById(R.id.tv_empty)
        searchLayout = findViewById(R.id.search_layout)
        etSearch = findViewById(R.id.et_search)

        toolbar.setNavigationOnClickListener { finish() }
        val tabLayout = findViewById<TabLayout>(R.id.tab_layout)
        tabLayout.addTab(tabLayout.newTab().setText(R.string.bookmarks))
        tabLayout.addTab(tabLayout.newTab().setText(R.string.history))
        tabLayout.addTab(tabLayout.newTab().setText(R.string.downloads))
        tabLayout.getTabAt(mode)?.select()
        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                mode = tab.position
                reload()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        adapter = EntriesAdapter(
            iconFor(mode),
            onOpen = { entry ->
                val data = Intent()
                data.putExtra("open_url", entry.url)
                setResult(RESULT_OK, data)
                finish()
            },
            onDelete = { entry ->
                when (mode) {
                    0 -> db.deleteEntry("bookmarks", entry.id)
                    1 -> db.deleteEntry("history", entry.id)
                    else -> downloadManager().remove(entry.id)
                }
                reload()
            }
        )
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        etSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                if (mode == 1) reload()
            }
        })

        toolbar.menu.clear()
        toolbar.inflateMenu(R.menu.menu_library)
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_clear) {
                com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.clear_all)
                    .setMessage(
                        getString(
                            if (mode == 0) R.string.empty_bookmarks else R.string.empty_history
                        )
                    )
                    .setPositiveButton(R.string.ok) { _, _ ->
                        when (mode) {
                            0 -> db.clearTable("bookmarks")
                            1 -> db.clearTable("history")
                            else -> currentEntries.forEach { downloadManager().remove(it.id) }
                        }
                        reload()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
                true
            } else false
        }

        reload()
    }

    private fun downloadManager(): DownloadManager =
        getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private fun iconFor(mode: Int): Int = when (mode) {
        0 -> R.drawable.ic_star
        1 -> R.drawable.ic_history
        else -> R.drawable.ic_download
    }

    private fun reload() {
        searchLayout.visibility = if (mode == 1) View.VISIBLE else View.GONE
        val entries: List<Entry> = when (mode) {
            0 -> db.bookmarks()
            1 -> db.history(etSearch.text?.toString() ?: "")
            else -> loadDownloads()
        }
        currentEntries = entries
        adapter.submit(entries)
        emptyText.setText(
            when (mode) {
                0 -> R.string.empty_bookmarks
                1 -> R.string.empty_history
                else -> R.string.empty_downloads
            }
        )
        emptyView.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        toolbar.title = when (mode) {
            0 -> getString(R.string.bookmarks)
            1 -> getString(R.string.history)
            else -> getString(R.string.downloads)
        }
    }

    private fun loadDownloads(): List<Entry> {
        val dm = downloadManager()
        val query = DownloadManager.Query()
            .setFilterByStatus(
                DownloadManager.STATUS_SUCCESSFUL or DownloadManager.STATUS_RUNNING or
                    DownloadManager.STATUS_PENDING or DownloadManager.STATUS_PAUSED
            )
        var cursor: Cursor? = null
        return try {
            cursor = dm.query(query)
            buildList {
                while (cursor!!.moveToNext()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID))
                    val title = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)) ?: "?"
                    val url = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_URI)) ?: ""
                    val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val statusText = when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> getString(R.string.download_done)
                        DownloadManager.STATUS_RUNNING -> getString(R.string.download_running)
                        DownloadManager.STATUS_PENDING -> getString(R.string.download_pending)
                        else -> getString(R.string.download_paused)
                    }
                    add(Entry(id, title, url, 0).copySubtitle(statusText))
                }
            }
        } catch (_: Exception) {
            emptyList()
        } finally {
            cursor?.close()
        }
    }
}

private fun Entry.copySubtitle(subtitle: String): Entry = Entry(id, title, url, time, subtitle)

class EntriesAdapter(
    private val iconRes: Int,
    private val onOpen: (Entry) -> Unit,
    private val onDelete: (Entry) -> Unit
) : RecyclerView.Adapter<EntriesAdapter.VH>() {

    private val items = mutableListOf<Entry>()

    fun submit(newItems: List<Entry>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.iv_icon)
        val title: TextView = view.findViewById(R.id.tv_title)
        val subtitle: TextView = view.findViewById(R.id.tv_subtitle)
        val action: ImageButton = view.findViewById(R.id.btn_action)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_entry, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val entry = items[position]
        holder.icon.setImageResource(iconRes)
        holder.icon.setColorFilter(ContextCompat.getColor(holder.itemView.context, R.color.purple_primary))
        holder.title.text = entry.title
        holder.subtitle.text = if (entry.subtitle.isNotEmpty()) {
            entry.subtitle
        } else {
            if (entry.time > 0) {
                DateUtils.getRelativeTimeSpanString(entry.time).toString() + " · " + entry.url
            } else {
                entry.url
            }
        }
        holder.itemView.setOnClickListener { onOpen(entry) }
        holder.action.setOnClickListener { onDelete(entry) }
    }
}
