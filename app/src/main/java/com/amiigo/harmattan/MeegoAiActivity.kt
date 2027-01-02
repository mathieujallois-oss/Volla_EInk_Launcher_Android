package com.amiigo.harmattan

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout

/**
 * Meego IA comme application indépendante : sa propre icône dans la grille,
 * sa propre tâche dans les Active Frames, on la ferme et on y revient quand
 * on veut. La conversation est celle de la recherche, retrouvée telle quelle.
 */
class MeegoAiActivity : Activity() {
    private lateinit var search: SearchOverlay

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        N9.init(this)
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        search = SearchOverlay(this)
        root.addView(search, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        search.openAi()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::search.isInitialized && !search.isOpen) search.openAi()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (::search.isInitialized) search.onAttachResult(requestCode, resultCode, data)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Fermer l'application Meego IA ; la conversation reste, on y revient par l'icône.
        finish()
    }
}
