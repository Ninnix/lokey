package org.lokey.app

import android.content.Context
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout

internal val Prefs.screenStore get()=context.getSharedPreferences("lokey",Context.MODE_PRIVATE)
internal val Prefs.screenContext get()=screenStore.getBoolean("screen_consent_v2",false)
internal val Prefs.screenTranslation get()=screenContext && screenStore.getBoolean("screen_translation",false)
internal var Prefs.screenApps:Set<String>
    get()=screenStore.getStringSet("screen_apps",null).orEmpty().toSet()
    set(value) { screenStore.edit().putStringSet("screen_apps",value).apply() }

internal fun MainActivity.screenSettings(prefs:Prefs,parent:LinearLayout) {
    val title=getString(R.string.ui_screen_context)
    // Keep the last list only for this visit to Typing features.
    var recent=emptyList<ScreenApp>()
    fun pick()=chooseScreenApps(prefs,recent) { recent=it }
    val choose=button(getString(R.string.ui_screen_apps)) { pick() }
    val options=LinearLayout(this).apply {
        orientation=LinearLayout.VERTICAL
        addView(choose)
        visibility=if(prefs.screenContext) View.VISIBLE else View.GONE
    }
    val incoming=typingFeature(options,tr("Translate")+" · "+title,prefs.screenTranslation,FeelIcon.Kind.Globe,
        "TinyTranslate · "+Translation.initial(this,prefs).swapped().let { tr(it.from)+" → "+tr(it.target) }) {
        prefs.screenStore.edit().putBoolean("screen_translation",it).apply()
    }
    val use=listOf(tr("Adaptive letter sizes"),tr("Autocorrect"),tr("Translate")).joinToString(" · ")
    val description=getString(R.string.ui_screen_context_description)+"\n"+use
    val toggle=typingFeature(parent,title,prefs.screenContext,FeelIcon.Kind.Screen,
        description,options) {}
    toggle.setOnCheckedChangeListener { _,enabled ->
        if(enabled==prefs.screenContext) return@setOnCheckedChangeListener
        if(!enabled) {
            recent=emptyList()
            incoming.isChecked=false
            prefs.screenStore.edit().remove("screen_consent_v1").remove("screen_consent_v2").remove("screen_translation").remove("screen_apps").apply()
            ScreenContext.service?.disableSelf()
            options.visibility=View.GONE
        } else {
            // Dismissing the disclosure by any route leaves access off.
            toggle.isChecked=false
            val sheet=EditorSheet(this,prefs,title)
            sheet.body.addView(sheet.text(description+"\n\n"+getString(R.string.screen_disclosure)))
            sheet.confirm(getString(R.string.screen_agree)) {
                prefs.screenStore.edit().remove("screen_consent_v1").remove("screen_apps").putBoolean("screen_consent_v2",true).apply()
                toggle.isChecked=true
                options.visibility=View.VISIBLE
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
                (Models.text.any { model -> Models.ready(prefs.context,model) } ||
                    prefs.screenTranslation && TinyTranslate.files(prefs.context,Translation.initial(prefs.context,prefs).swapped())!=null)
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

// A read-only incoming message. This view has no connection to the host editor.
@android.annotation.SuppressLint("ViewConstructor")
internal class ScreenTranslation(context:Context,private val prefs:Prefs,private val engine:Translation):LinearLayout(context) {
    private val style=ToolStyle(context,prefs)
    private var pair=Translation.initial(context,prefs).swapped()
    private var source=""
    private val direction=style.action("") { pair=pair.swapped();update(source) }
    private val output=style.text("").apply {
        isSaveEnabled=false
        textDirection=View.TEXT_DIRECTION_FIRST_STRONG
        setOnClickListener {
            if(TinyTranslate.files(context,pair)==null) context.startActivity(MainActivity.modelSetup(context,"translate"))
        }
    }
    private val scroll=android.widget.ScrollView(context).apply { addView(output) }
    init {
        gravity=android.view.Gravity.CENTER_VERTICAL
        setBackgroundColor(style.colors.background)
        direction.contentDescription=context.tr("Swap languages")
        addView(direction)
        addView(scroll,LayoutParams(0,-1,1f))
    }
    fun update(text:String?) {
        engine.forget()
        source=text.orEmpty().substringAfterLast('\n').trim()
        direction.text=ModelLanguages.code(pair.from).uppercase()+" ⇄ "+ModelLanguages.code(pair.target).uppercase()
        output.text=""
        scroll.scrollTo(0,0)
        if(source.isEmpty() || !prefs.screenTranslation) return
        if(TinyTranslate.files(context,pair)==null) {
            output.text=context.tr("Add %1\$s in Lokey → Models","TinyTranslate")
            return
        }
        engine.request(source,pair.target,pair.from) { result ->
            if(prefs.screenTranslation) output.text=result.error ?: result.text.ifEmpty { if(result.busy) "…" else "" }
        }
    }
}
