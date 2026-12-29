package com.amiigo.harmattan

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Rubrique Actualités & Sport : les titres ne sont plus dans le feed, ils
 * vivent ici, avec le module sport complet. Toucher un titre l'ouvre.
 */
class NewsSportActivity : Activity() {

    private lateinit var list: LinearLayout
    private val changed: () -> Unit = { runOnUiThread { build() } }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TodayExtras.init(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(16), dp(16), dp(16), dp(12))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Actualités & Sport"
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        header.addView(Button(this).apply {
            text = "↻"
            textSize = 20f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener {
                Toast.makeText(this@NewsSportActivity, "Actualisation…", Toast.LENGTH_SHORT).show()
                TodayExtras.refresh(force = true)
            }
        })
        header.addView(Button(this).apply {
            text = "✕"
            textSize = 20f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { finish() }
        })
        root.addView(header)
        root.addView(Button(this).apply {
            text = "⚽  Sport complet : scores et 12 sports"
            textSize = 16f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.WHITE)
            }
            setPadding(dp(16), dp(10), dp(16), dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                setMargins(0, dp(10), 0, dp(6))
            }
            setOnClickListener { TodayExtras.openSport(this@NewsSportActivity) }
        })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        build()
        TodayExtras.refresh(force = true)
    }

    override fun onResume() {
        super.onResume()
        TodayExtras.addListener(changed)
        build()
    }

    override fun onPause() {
        TodayExtras.removeListener(changed)
        super.onPause()
    }

    private fun build() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        section("Actualité", TodayExtras.news)
        section("Sport", TodayExtras.sport)
    }

    private fun section(title: String, items: List<EventItem>) {
        list.addView(TextView(this).apply {
            text = title
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#8C8C8C"))
            setPadding(0, dp(18), 0, dp(6))
        })
        if (items.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Chargement des titres…"
                textSize = 16f
                setTextColor(Color.parseColor("#9A9A9A"))
                setPadding(0, dp(4), 0, dp(8))
            })
            return
        }
        for (item in items) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#151515"))
                }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                    setMargins(0, dp(5), 0, dp(5))
                }
                isClickable = true
                setOnClickListener {
                    val link = item.link
                    if (!link.isNullOrEmpty()) {
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                        }.onFailure {
                            Toast.makeText(this@NewsSportActivity, "Lien illisible", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            row.addView(TextView(this).apply {
                text = item.title
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            item.body?.takeIf { it.isNotBlank() }?.let { body ->
                row.addView(TextView(this).apply {
                    text = body
                    textSize = 14f
                    maxLines = 3
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(Color.parseColor("#C8C8C8"))
                    setPadding(0, dp(4), 0, 0)
                })
            }
            row.addView(TextView(this).apply {
                text = item.source ?: title
                textSize = 13f
                setTextColor(Color.parseColor("#8C8C8C"))
                setPadding(0, dp(5), 0, 0)
            })
            list.addView(row)
        }
    }
}
