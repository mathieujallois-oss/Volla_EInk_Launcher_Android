package com.amiigo.harmattan

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Sport intégré au feed : 12 sports, ligues et compétitions, scores et
 * actualités, comme dans les autres lanceurs de Mathieu.
 */
class SportActivity : Activity() {

    private val prefs get() = getSharedPreferences("sport", Context.MODE_PRIVATE)
    private lateinit var categoryRow: LinearLayout
    private lateinit var leagueRow: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private var categoryId: String
        get() = prefs.getString("category", "foot") ?: "foot"
        set(v) { prefs.edit().putString("category", v).apply() }
    private var leagueCode: String
        get() = prefs.getString("league_" + categoryId, null)
            ?: SportsRepository.defaultLeagueFor(categoryId)
        set(v) { prefs.edit().putString("league_" + categoryId, v).apply() }
    private var loading = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(14), dp(14), dp(14), dp(10))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Sport"
            textSize = 30f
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
            setOnClickListener { load() }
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

        categoryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(categoryRow)
        }, LinearLayout.LayoutParams(-1, -2))
        leagueRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(leagueRow)
        }, LinearLayout.LayoutParams(-1, -2))

        status = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#9A9A9A"))
            setPadding(0, dp(8), 0, dp(4))
        }
        root.addView(status)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(content) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        buildChips()
        load()
    }

    private fun chip(label: String, selected: Boolean, action: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 15f
        isAllCaps = false
        setTextColor(if (selected) Color.BLACK else Color.WHITE)
        background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(if (selected) Color.WHITE else Color.parseColor("#232323"))
        }
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(14), dp(6), dp(14), dp(6))
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
            setMargins(0, dp(6), dp(8), dp(2))
        }
        setOnClickListener { action() }
    }

    private fun buildChips() {
        categoryRow.removeAllViews()
        for (cat in SportsRepository.CATEGORIES) {
            categoryRow.addView(chip(cat.glyph + " " + cat.label, cat.id == categoryId) {
                categoryId = cat.id
                buildChips()
                load()
            })
        }
        leagueRow.removeAllViews()
        val cat = SportsRepository.categoryOf(categoryId)
        for (league in cat.leagues) {
            leagueRow.addView(chip(league.label, league.code == leagueCode) {
                leagueCode = league.code
                buildChips()
                load()
            })
        }
    }

    private fun load() {
        if (loading) return
        loading = true
        val cat = SportsRepository.categoryOf(categoryId)
        val league = leagueCode
        status.text = cat.label + " · chargement…"
        Thread {
            val matches = runCatching { SportsRepository.fetchSport(cat.id, league) }
                .getOrDefault(emptyList())
            runOnUiThread {
                loading = false
                if (cat.id != categoryId || league != leagueCode) return@runOnUiThread
                showMatches(cat, matches)
            }
        }.start()
    }

    private fun showMatches(cat: SportsRepository.SportCategory, matches: List<SportMatch>) {
        content.removeAllViews()
        status.text = cat.label + " · " + if (matches.isEmpty()) {
            "aucun résultat pour le moment, touche ↻ pour réessayer"
        } else {
            matches.size.toString() + " résultat(s) · toucher un match ouvre le détail"
        }
        for (match in matches) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#151515"))
                }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                    setMargins(0, dp(5), 0, dp(5))
                }
                isClickable = match.link.isNotBlank()
                if (match.link.isNotBlank()) {
                    setOnClickListener {
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(match.link)))
                        }.onFailure {
                            Toast.makeText(this@SportActivity, "Lien indisponible", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            card.addView(TextView(this).apply {
                text = match.leagueName + "  ·  " + match.statusText
                textSize = 13f
                setTextColor(
                    if (match.state == "in") Color.parseColor("#4ADE80")
                    else Color.parseColor("#9A9A9A")
                )
            })
            val title = if (match.awayTeam.isBlank()) {
                match.homeTeam
            } else {
                match.homeTeam + "  " + match.homeScore + " – " + match.awayScore + "  " + match.awayTeam
            }
            card.addView(TextView(this).apply {
                text = title
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(0, dp(3), 0, 0)
            })
            content.addView(card)
        }
        if (matches.isEmpty()) {
            content.addView(TextView(this).apply {
                text = "Pas de score ni d'actualité reçus pour cette sélection.\nVérifie la connexion, puis touche ↻."
                textSize = 16f
                setTextColor(Color.parseColor("#CCCCCC"))
                setPadding(0, dp(18), 0, 0)
            })
        }
    }
}
