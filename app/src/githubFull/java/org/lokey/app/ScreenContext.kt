package org.lokey.app

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout

private val Prefs.screenStore get()=context.getSharedPreferences("lokey",Context.MODE_PRIVATE)
internal val Prefs.screenContext get()=screenStore.getBoolean("screen_consent_v1",false)
internal var Prefs.screenApps:Set<String>
    get()=screenStore.getStringSet("screen_apps",null).orEmpty().toSet()
    set(value) { screenStore.edit().putStringSet("screen_apps",value).apply() }

internal fun MainActivity.screenSettings(prefs:Prefs,parent:LinearLayout) {
    fun chooseScreenApps() {
        val launcher=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val chosen=prefs.screenApps
        val apps=packageManager.queryIntentActivities(launcher,0).map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .filter { it.first!=packageName }.distinctBy { it.first }.sortedWith(compareBy({ it.first !in chosen },{ Languages.fold(it.second) }))
        val sheet=EditorSheet(this,prefs,getString(R.string.ui_screen_apps))
        sheet.body.addView(sheet.text(getString(R.string.ui_screen_apps_help)))
        val permission=Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        val open=ScreenContext.service==null && permission.resolveActivity(packageManager)!=null
        val done=sheet.action(if(open) getString(R.string.screen_permission) else tr("Done"),true) {
            sheet.dismiss()
            if(open) startActivity(permission)
        }
        done.isEnabled=chosen.isNotEmpty()
        for((id,name) in apps) sheet.body.addView(setting("$name\n$id",id in chosen) { enabled ->
            prefs.screenApps=if(enabled) prefs.screenApps+id else prefs.screenApps-id
            done.isEnabled=prefs.screenApps.isNotEmpty()
        })
        sheet.show()
    }
    val title=getString(R.string.ui_screen_context)
    val choose=button(getString(R.string.ui_screen_apps)) { chooseScreenApps() }
    choose.visibility=if(prefs.screenContext) View.VISIBLE else View.GONE
    val toggle=setting(title,prefs.screenContext,FeelIcon.Kind.Suggestion) {}
    toggle.setOnCheckedChangeListener { _,enabled ->
        if(enabled==prefs.screenContext) return@setOnCheckedChangeListener
        if(!enabled) {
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
                chooseScreenApps()
            }
        }
    }
    parent.addView(toggle)
    parent.addView(choose)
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
