package org.lokey.app

import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout

internal fun MainActivity.screenSettings(prefs:Prefs,parent:LinearLayout) {}

internal object ScreenContext {
    fun watch(prefs:Prefs,editor:EditorInfo?,update:(String,String?)->Unit) {}
}

internal val Prefs.screenTranslation get()=false
internal class ScreenTranslation(context:android.content.Context,prefs:Prefs,engine:Translation):LinearLayout(context) {
    fun update(text:String?) {}
}
