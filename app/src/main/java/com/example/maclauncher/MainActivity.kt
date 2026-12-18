package com.example.maclauncher

import android.app.Activity
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Launcher estilo tvOS pensado para un TV con la parte superior de la pantalla dañada.
 * Todos los tamaños se miden en "u" = 1 % del alto de la pantalla, así se adapta
 * a cualquier resolución (por ejemplo 1280x720 forzado con "wm size").
 * El margen superior se ajusta desde la fila "Pantalla" con los botones Margen - / Margen +.
 */
class MainActivity : Activity() {

    private val MP = ViewGroup.LayoutParams.MATCH_PARENT
    private val WC = ViewGroup.LayoutParams.WRAP_CONTENT

    private var u = 10f
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var heroTitle: TextView
    private lateinit var heroSub: TextView
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var appsRow: LinearLayout
    private lateinit var toolsRow: LinearLayout
    private var firstTile: View? = null

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("cfg", MODE_PRIVATE) }

    private fun topPct(): Int = prefs.getInt("top", 6)
    private fun setTopPct(v: Int) { prefs.edit().putInt("top", v.coerceIn(0, 35)).apply() }
    private fun px(v: Float): Int = (v * u).toInt()
    private fun TextView.size(v: Float) = setTextSize(TypedValue.COMPLEX_UNIT_PX, v * u)

    private val tick = object : Runnable {
        override fun run() {
            val now = Date()
            clock.text = SimpleDateFormat("H:mm", Locale.getDefault()).format(now)
            date.text = SimpleDateFormat("EEEE d 'de' MMMM", Locale("es")).format(now)
                .replaceFirstChar { it.uppercase() }
            handler.postDelayed(this, 15000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        u = resources.displayMetrics.heightPixels / 100f
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
        if (appsRow.childCount != loadApps().size) fillApps()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        (appsRow.parent as? HorizontalScrollView)?.smoothScrollTo(0, 0)
        firstTile?.requestFocus()
    }

    // Un launcher no debe cerrarse con "Atrás".
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {}

    private fun buildUi() {
        root = FrameLayout(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(px(5f), px(topPct().toFloat()), px(5f), px(2f))
        }

        // Cabecera: hora y fecha
        clock = tv(4f, Typeface.BOLD, Color.WHITE)
        date = tv(2.6f, Typeface.NORMAL, 0xB3FFFFFF.toInt()).apply { setPadding(px(2f), px(1f), 0, 0) }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(clock)
            addView(date)
        }

        // Zona destacada: nombre de lo seleccionado
        heroTitle = tv(8.5f, Typeface.BOLD, Color.WHITE)
        heroSub = tv(3f, Typeface.NORMAL, 0xB3FFFFFF.toInt())
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(1f), 0, 0, 0)
            addView(heroTitle)
            addView(heroSub)
        }

        appsRow = row()
        toolsRow = row()

        content.addView(header, LinearLayout.LayoutParams(MP, WC))
        content.addView(hero, LinearLayout.LayoutParams(MP, 0, 1f))
        content.addView(label("Aplicaciones"))
        content.addView(scroll(appsRow))
        content.addView(label("Pantalla"))
        content.addView(scroll(toolsRow))
        root.addView(content, FrameLayout.LayoutParams(MP, MP))
        tint("inicio")
        setContentView(root)

        fillApps()
        fillTools()
        root.post { firstTile?.requestFocus() }
    }

    private fun loadApps(): List<ResolveInfo> {
        val pm = packageManager
        val tv = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)
        val phone = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        return (tv + phone)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
    }

    private fun fillApps() {
        val pm = packageManager
        appsRow.removeAllViews()
        loadApps().forEach { ri ->
            val pkg = ri.activityInfo.packageName
            val name = ri.loadLabel(pm).toString()
            appsRow.addView(tile(15f, 21f, ri.loadIcon(pm), name, name, { "Pulsa OK para abrir" }) {
                val i = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                }
            })
        }
        firstTile = appsRow.getChildAt(0)
    }

    private fun fillTools() {
        toolsRow.addView(tile(22f, 10f, null, "Ajustes del TV", "Ajustes", { "Wi-Fi, imagen, sonido y más" }) {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        toolsRow.addView(tile(22f, 10f, null, "Margen  −", "Margen superior", { "Ahora: ${topPct()} % de la pantalla" }) {
            adjust(-1)
        })
        toolsRow.addView(tile(22f, 10f, null, "Margen  +", "Margen superior", { "Ahora: ${topPct()} % de la pantalla" }) {
            adjust(1)
        })
    }

    private fun adjust(d: Int) {
        setTopPct(topPct() + d)
        content.setPadding(px(5f), px(topPct().toFloat()), px(5f), px(2f))
        heroTitle.text = "Margen superior"
        heroSub.text = "Ahora: ${topPct()} % de la pantalla"
    }

    // ---------- piezas de interfaz ----------

    private fun tv(sz: Float, style: Int, color: Int) = TextView(this).apply {
        size(sz)
        setTypeface(Typeface.DEFAULT, style)
        setTextColor(color)
        includeFontPadding = false
    }

    private fun label(t: String) = tv(2.8f, Typeface.BOLD, Color.WHITE).apply {
        text = t
        setPadding(px(1f), px(1f), 0, px(0.5f))
    }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        clipChildren = false
        clipToPadding = false
    }

    private fun scroll(r: LinearLayout) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        clipChildren = false
        clipToPadding = false
        setPadding(px(1f), px(2f), px(1f), px(2f))
        addView(r)
    }

    private fun card(focused: Boolean) = GradientDrawable().apply {
        cornerRadius = px(2.2f).toFloat()
        setColor(if (focused) 0x40FFFFFF else 0x24FFFFFF)
        setStroke(if (focused) px(0.35f).coerceAtLeast(2) else 0, Color.WHITE)
    }

    private fun tint(key: String) {
        val hue = ((key.hashCode() and 0x7fffffff) % 360).toFloat()
        val c = Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.42f))
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR, intArrayOf(c, Color.rgb(8, 8, 14)))
    }

    private fun tile(
        w: Float, h: Float, icon: Drawable?, text: String,
        title: String, sub: () -> String, onClick: () -> Unit
    ): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            setPadding(px(1f), px(1f), px(1f), px(1f))
            background = card(false)
            if (icon != null) {
                addView(ImageView(context).apply { setImageDrawable(icon) },
                    LinearLayout.LayoutParams(px(h * 0.5f), px(h * 0.5f)))
            }
            addView(tv(if (icon == null) 3f else 2.2f, Typeface.NORMAL, Color.WHITE).apply {
                this.text = text
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setPadding(0, if (icon == null) 0 else px(1f), 0, 0)
            })
            setOnClickListener { onClick() }
            setOnFocusChangeListener { view, focused ->
                view.animate().scaleX(if (focused) 1.12f else 1f)
                    .scaleY(if (focused) 1.12f else 1f).setDuration(160).start()
                view.background = card(focused)
                view.translationZ = if (focused) 20f else 0f
                if (focused) {
                    heroTitle.text = title
                    heroSub.text = sub()
                    tint(title)
                }
            }
        }
        v.layoutParams = LinearLayout.LayoutParams(px(w), px(h)).apply { rightMargin = px(1.6f) }
        return v
    }
}
