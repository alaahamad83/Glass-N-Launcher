package com.example.glasslauncher

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

data class App(val label: String, val pkg: String, val intent: Intent, val icon: Drawable)

@Suppress("DEPRECATION")
class MainActivity : Activity() {
    private var all: List<App> = emptyList()
    private val favs = mutableListOf<String>()
    private lateinit var favAdapter: AppAdapter
    private lateinit var allAdapter: AppAdapter
    private lateinit var drawer: View
    private lateinit var allList: RecyclerView
    private val prefs by lazy { getSharedPreferences("glass", MODE_PRIVATE) }
    private val letters = ('A'..'Z').map { it.toString() } + "#"

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContentView(R.layout.activity_main)

        val root = findViewById<View>(R.id.root)
        root.setOnApplyWindowInsetsListener { v, i ->
            v.setPadding(0, i.systemWindowInsetTop, 0, i.systemWindowInsetBottom); i
        }
        drawer = findViewById(R.id.drawer)
        allList = findViewById(R.id.allList)

        favAdapter = AppAdapter(true, ::launch) { toggleFav(it) }
        allAdapter = AppAdapter(false, ::launch) { toggleFav(it) }
        findViewById<RecyclerView>(R.id.favList).apply {
            layoutManager = LinearLayoutManager(context); adapter = favAdapter
        }
        allList.apply { layoutManager = LinearLayoutManager(context); adapter = allAdapter }
        findViewById<View>(R.id.allBtn).setOnClickListener { openDrawer() }
        buildAlphaBar()
        loadApps()

        val gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                if (abs(dy) < 150 || abs(vy) < 800) return false
                if (dy < 0 && drawer.visibility != View.VISIBLE) openDrawer()
                else if (dy > 0 && drawer.visibility == View.VISIBLE && !allList.canScrollVertically(-1)) closeDrawer()
                return true
            }
        })
        root.setOnTouchListener { _, e -> gd.onTouchEvent(e) }
        allList.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                gd.onTouchEvent(e); return false
            }
        })
    }

    private fun loadApps() {
        val pm = packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        all = pm.queryIntentActivities(q, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map {
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(it.activityInfo.packageName, it.activityInfo.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                App(it.loadLabel(pm).toString(), it.activityInfo.packageName, i, it.loadIcon(pm))
            }.sortedBy { it.label.lowercase() }
        favs.clear()
        val saved = prefs.getString("favs", null)
        if (saved == null) favs.addAll(all.take(5).map { it.pkg })
        else favs.addAll(saved.split(",").filter { it.isNotEmpty() })
        allAdapter.submit(all)
        refreshFavs()
    }

    private fun refreshFavs() {
        favAdapter.submit(favs.mapNotNull { p -> all.find { it.pkg == p } })
        prefs.edit().putString("favs", favs.joinToString(",")).apply()
    }

    private fun toggleFav(a: App) {
        if (favs.remove(a.pkg)) Toast.makeText(this, "أُزيل من المفضلة", Toast.LENGTH_SHORT).show()
        else { favs.add(a.pkg); Toast.makeText(this, "أُضيف إلى المفضلة", Toast.LENGTH_SHORT).show() }
        refreshFavs()
    }

    private fun launch(a: App) {
        closeDrawer(); startActivity(a.intent)
    }

    private fun buildAlphaBar() {
        val bar = findViewById<LinearLayout>(R.id.alphaBar)
        letters.forEach { l ->
            bar.addView(TextView(this).apply {
                text = l; textSize = 11f; gravity = Gravity.CENTER
                setTextColor(0xE6FFFFFF.toInt())
                layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            })
        }
        bar.setOnTouchListener { v, e ->
            val idx = ((e.y / v.height) * letters.size).toInt().coerceIn(0, letters.size - 1)
            jumpTo(letters[idx]); true
        }
    }

    private fun jumpTo(letter: String) {
        fun key(a: App): String {
            val c = a.label.firstOrNull()?.uppercaseChar() ?: '#'
            return if (c in 'A'..'Z') c.toString() else "#"
        }
        val pos = all.indexOfFirst { key(it) == letter }
            .takeIf { it >= 0 } ?: all.indexOfFirst { key(it) > letter }.takeIf { it >= 0 } ?: return
        (allList.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(pos, 0)
    }

    private fun openDrawer() {
        drawer.alpha = 0f; drawer.visibility = View.VISIBLE
        drawer.animate().alpha(1f).setDuration(220).start()
        if (Build.VERSION.SDK_INT >= 31) window.setBackgroundBlurRadius(90)
    }

    private fun closeDrawer() {
        if (drawer.visibility != View.VISIBLE) return
        drawer.animate().alpha(0f).setDuration(180).withEndAction { drawer.visibility = View.GONE }.start()
        if (Build.VERSION.SDK_INT >= 31) window.setBackgroundBlurRadius(0)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); closeDrawer() }
    override fun onBackPressed() { closeDrawer() }
}

class AppAdapter(
    private val big: Boolean,
    private val onClick: (App) -> Unit,
    private val onLong: (App) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {
    private var items: List<App> = emptyList()
    fun submit(l: List<App>) { items = l; notifyDataSetChanged() }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.icon)
        val name: TextView = v.findViewById(R.id.name)
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_app, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, i: Int) {
        val a = items[i]
        h.name.text = a.label
        h.name.textSize = if (big) 26f else 18f
        h.icon.setImageDrawable(a.icon)
        h.icon.visibility = if (big) View.GONE else View.VISIBLE
        (h.itemView as LinearLayout).gravity =
            if (big) Gravity.END or Gravity.CENTER_VERTICAL else Gravity.START or Gravity.CENTER_VERTICAL
        h.itemView.setOnClickListener { onClick(a) }
        h.itemView.setOnLongClickListener { onLong(a); true }
    }
}
