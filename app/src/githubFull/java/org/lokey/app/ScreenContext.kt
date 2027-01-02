package org.lokey.app

import android.content.Context
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout

internal val Prefs.screenStore get()=context.getSharedPreferences("lokey",Context.MODE_PRIVATE)
internal val Prefs.screenContext get()=screenStore.getBoolean("screen_consent_v1",false)
internal var Prefs.screenApps:Set<String>
    get()=screenStore.getStringSet("screen_apps",null).orEmpty().toSet()
    set(value) { screenStore.edit().putStringSet("screen_apps",value).apply() }

internal fun MainActivity.screenSettings(prefs:Prefs,parent:LinearLayout) {
    val title=getString(R.string.ui_screen_context)
    // Keep the last list only for this visit to Typing features.
    var recent=emptyList<ScreenApp>()
    fun pick()=chooseScreenApps(prefs,recent) { recent=it }
    val choose=button(getString(R.string.ui_screen_apps)) { pick() }
    choose.visibility=if(prefs.screenContext) View.VISIBLE else View.GONE
    val toggle=typingFeature(parent,title,prefs.screenContext,FeelIcon.Kind.Screen,
        getString(R.string.ui_screen_context_description),choose) {}
    toggle.setOnCheckedChangeListener { _,enabled ->
        if(enabled==prefs.screenContext) return@setOnCheckedChangeListener
        if(!enabled) {
            recent=emptyList()
            prefs.screenStore.edit().remove("screen_consent_v1").remove("screen_apps").apply()
            ScreenContext.service?.disableSelf()
            choose.visibility=View.GONE
        } else {
            // Dismissing the disclosure by any route leaves access off.
            toggle.isChecked=false
            val sheet=EditorSheet(this,prefs,title)
            sheet.body.addView(sheet.text(getString(R.string.ui_screen_context_description)+"\n\n"+getString(R.string.screen_disclosure)))
            sheet.confirm(getString(R.string.screen_agree)) {
                prefs.screenStore.edit().remove("screen_apps").putBoolean("screen_consent_v1",true).apply()
                toggle.isChecked=true
                choose.visibility=View.VISIBLE
                pick()
            }
        }
    }
}

internal object ScreenContext {
    var service:ScreenContextService?=null
    var watching:String?=null
        private set
    private var listener:((String,String?)->Unit)?=null

    fun watch(prefs:Prefs,editor:EditorInfo?,update:(String,String?)->Unit) {
        val app=editor?.packageName?.takeIf {
            prefs.screenContext && it!=prefs.context.packageName && it in prefs.screenApps &&
                UsageLearning.allowed(editor.inputType,editor.imeOptions) &&
                Models.text.any { model -> Models.ready(prefs.context,model) }
        }
        if(watching==null && app==null) return
        watching=app
        listener=if(app==null) null else update
        if(app==null || service==null) update("",null)
        service?.watch(app)
    }

    fun changed(text:String?) {
        val label=service?.getString(R.string.ui_screen_context).orEmpty()
        listener?.invoke(label,text)
    }
}
