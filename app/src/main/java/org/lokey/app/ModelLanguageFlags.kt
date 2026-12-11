package org.lokey.app

import android.content.Context
import android.icu.util.ULocale
import android.view.Gravity
import android.view.View
import android.widget.TextView

// Approximate total speakers, including second-language speakers.
private val speakerOrder="en zh hi es ar fr pt ru id de ja vi tr fil yue fa ko th it pl uk ms nl ro el sv cs hu bg sk hr da fi lt sl lv mk et mt"
    .split(' ').withIndex().associate { it.value to it.index }

internal fun Context.modelLanguageFlags(languages:List<ModelLanguages.Language>,centered:Boolean=false)=TextView(this).apply {
    val ordered=languages.sortedBy { speakerOrder[it.base] ?: Int.MAX_VALUE }
    text=ordered.joinToString(" ") { language ->
        val region=ULocale.addLikelySubtags(ULocale.forLanguageTag(language.code)).country
        regionFlag(region)
    }
    contentDescription=tr("Supported languages")+" · "+ordered.joinToString(", ") { tr(it.name) }
    textSize=12f
    textDirection=View.TEXT_DIRECTION_LTR
    gravity=if(centered) Gravity.CENTER_HORIZONTAL else Gravity.START
    includeFontPadding=false
    setLineSpacing(2*resources.displayMetrics.density,1f)
    isScreenReaderFocusable=true
}
