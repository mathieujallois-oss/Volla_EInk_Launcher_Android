package com.volla.einklauncher

import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Layout
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class EpubParagraphAdapter(
    private var config: ReaderLayoutConfig,
    private val onTapParagraph: (Int) -> Unit
) : RecyclerView.Adapter<EpubParagraphAdapter.VH>() {

    private var blocks: List<EpubBlock> = emptyList()
    private var activeIndex: Int = -1

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tv: TextView = v.findViewById(R.id.tvParagraph)
    }

    fun update(newBlocks: List<EpubBlock>, newActiveIndex: Int, newConfig: ReaderLayoutConfig) {
        blocks = newBlocks
        activeIndex = newActiveIndex
        config = newConfig
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = blocks.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_epub_paragraph, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val tv = holder.tv
        val block = blocks[position]
        val isActive = position == activeIndex
        val density = tv.resources.displayMetrics.density
        val indentPx = (22f * density).toInt()
        val useIndent = config.paraMode == PrefsManager.EPUB_PARA_INDENT || config.paraMode == PrefsManager.EPUB_PARA_BOTH
        val useExtraGap = config.paraMode == PrefsManager.EPUB_PARA_SPACED || config.paraMode == PrefsManager.EPUB_PARA_BOTH
        val prevWasHeading = position > 0 && blocks[position - 1].isHeading
        val applyIndent = useIndent && !block.isHeading && !block.isQuote && !prevWasHeading

        tv.text = EpubPaginator.buildBlockSpanned(block, indentPx, applyIndent)
        tv.typeface = if (isActive) config.typefaceBold else config.typeface
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, config.textSizeSp)
        tv.letterSpacing = 0f
        tv.setLineSpacing(0f, config.lineSpacingMult)
        tv.breakStrategy = Layout.BREAK_STRATEGY_HIGH_QUALITY
        tv.hyphenationFrequency = if (config.hyphenation) Layout.HYPHENATION_FREQUENCY_FULL else Layout.HYPHENATION_FREQUENCY_NONE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tv.justificationMode = if (config.justified && !block.isHeading) Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE
        }

        val padH = (config.marginDp * density).toInt()
        val padTop = if (block.isHeading) (10 * density).toInt() else (1 * density).toInt()
        val padBot = when {
            block.isHeading -> (10 * density).toInt()
            useExtraGap -> (10 * density).toInt()
            else -> (2 * density).toInt()
        }
        tv.setPadding(padH, padTop, padH, padBot)

        if (isActive) {
            tv.setTextColor(config.accentTextColor)
            tv.background = GradientDrawable().apply {
                cornerRadius = 8f * density
                setColor(config.accentColor)
            }
        } else {
            tv.setTextColor(config.textColor)
            tv.background = null
        }
        tv.setOnClickListener { onTapParagraph(position) }
    }
}
