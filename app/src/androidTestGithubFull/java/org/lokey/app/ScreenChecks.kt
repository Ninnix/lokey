package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityEvent.*
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object ScreenChecks {
    fun live(test:Instrumentation,context:Context,model:String)=ScreenLive.run(test,context,model)
    private const val APP="test.messaging"
    private fun personalRanking() {
        var day=100
        val model=UsageModel { day }
        val scope="qwerty:it"
        val words=listOf("bar","banco","biblioteca")
        fun pick(gap:Float,typed:Int=1,layout:String=scope,limit:Int=3)=model.preferred(layout,words,
            mapOf("bar" to -2f,"banco" to -2.05f,"biblioteca" to -2f-gap),limit,typed)
        repeat(2) { model.learn(scope,"biblioteca") }
        check(pick(.01f)==0)
        repeat(8) { model.learn(scope,"biblioteca") }
        val before=model.snapshot()
        check(pick(.6f)==2 && pick(.6f,0)==0 && pick(.6f,2)==0 && pick(.1f,0)==2)
        check(pick(1.1f)==0 && pick(.1f,limit=2)==0 && pick(.1f,layout="qwerty:en")==0)
        check(model.preferred(scope,words,mapOf("bar" to -2f),3,1)==0)
        check(model.preferred(scope,listOf("?","biblioteca"),mapOf("?" to -2f,"biblioteca" to -2.1f),3,1)==0)
        check(model.snapshot()==before)
        day+=91
        check(pick(.05f)==0)
    }

    private fun appFilters() {
        fun app(id:String,name:String,system:Boolean=false)=ScreenApp(id,name,screenGroup(id,name,-1,false,false),system)
        val bank=app("com.example.finance","Banca locale")
        val gmail=app("com.google.android.gm","Gmail",true)
        val unknown=app("com.example.timer","Timer")
        val apps=listOf(bank,unknown,app("com.facebook.orca","Messenger"),gmail,
            app("org.telegram.messenger","Telegram"),app("com.whatsapp","WhatsApp"))
        check(bank.group==ScreenGroup.Bank && gmail.group==ScreenGroup.Mail && unknown.group==ScreenGroup.Other)
        check(screenGroup("x","Chat",-1,true,false)==ScreenGroup.Chat)
        check(screenGroup("x","Mail",-1,false,true)==ScreenGroup.Mail)
        check(screenGroup("x","Forum",ApplicationInfo.CATEGORY_SOCIAL,false,false)==ScreenGroup.Social)
        check(screenGroup("com.revolut.revolut","Revolut",ApplicationInfo.CATEGORY_PRODUCTIVITY,false,false)==ScreenGroup.Bank)
        val order=ScreenGroup.entries.associateWith { it.initial }.toMutableMap()
        fun visible(system:Boolean=false,query:String="",chosen:Set<String> = emptySet())=apps.visibleApps(chosen,order,system,query)
        check(visible().map { it.name }==listOf("WhatsApp","Gmail","Telegram","Messenger"))
        check(gmail !in visible(system=true))
        check(visible(query="TELE").single().name=="Telegram")
        check(visible(chosen=setOf(bank.id)).first()==bank)
        order[ScreenGroup.Chat]=2
        order[ScreenGroup.Other]=0
        order[ScreenGroup.Mail]=1
        check(visible()==listOf(unknown,gmail))
    }

    @Suppress("DEPRECATION")
    private fun extraction() {
        val screen=ScreenText(APP)
        fun add(top:Int,text:String,change:AccessibilityNodeInfo.()->Unit={}) {
            val node=AccessibilityNodeInfo.obtain().apply {
                packageName=APP;className="android.widget.TextView"
                isEnabled=true;isVisibleToUser=true;this.text=text
                setBoundsInScreen(Rect(20,top,400,top+24))
                change()
            }
            screen.add(node);node.release()
        }
        val a="Are we meeting tonight for pizza?"
        val b="I was thinking around eight"
        add(400,b);add(200,"18:32");add(20,"Marco");add(60,"online");add(130,"Today")
        add(270,a);add(300,"18:33");add(450,"18:34");add(220," $a ");add(500,"Type a message");add(430,"9 PM")
        add(511,"Other app") { packageName="foreign" }
        add(512,"Not a message") { className="android.widget.Button" }
        add(513,"Toolbar") { className="android.widget.Toolbar" }
        add(514,"Navigation") { isClickable=true }
        add(515,"Invisible") { isVisibleToUser=false }
        add(516,"Secret") { isPassword=true }
        add(517,"Other field") { isEditable=true }
        add(518,"Secondary pane") { setBoundsInScreen(Rect(700,300,800,400)) }
        add(519,"Private") { viewIdResourceName="test:id/password_hint" }
        if(Build.VERSION.SDK_INT>=34) add(520,"Protected") { isAccessibilityDataSensitive=true }
        add(521,"Call +39 123 4567");add(522,"OTP 321098");add(523,"alice@example.org")
        add(524,"Password is daisy");add(525,"https://example.org");add(526,"Secure ١٢٣٤٥٦")
        add(700,"Below the editor")
        check(screen.result().isEmpty())
        add(600,"My draft") { isEditable=true;isFocused=true }
        check(screen.result()=="$a\n$b")
        for(i in 0..15) add(550+i,"Another message "+('a'+i))
        val recent=screen.result().lines()
        check(recent.size==10 && recent.first().endsWith("g") && recent.last().endsWith("p"))
    }

    @Suppress("DEPRECATION")
    fun run(test:Instrumentation,context:Context,ui:Boolean):JSONObject {
        extraction()
        appFilters()
        personalRanking()
        val sandbox=object:ContextWrapper(context) {
            override fun getApplicationContext():Context=this
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("screen-check-$name",mode)
        }
        val prefs=Prefs(sandbox)
        val store=sandbox.getSharedPreferences("lokey",0)
        store.edit().clear().commit()
        val editor=EditorInfo().apply { packageName=APP;inputType=InputType.TYPE_CLASS_TEXT }
        val service=ScreenContextService()
        // Exercise the real event path without registering a system service or reading a device window.
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext",Context::class.java).apply {
            isAccessible=true;invoke(service,context)
        }
        fun event(type:Int,cls:String="TextView",pkg:String=APP) {
            val event=AccessibilityEvent.obtain(type).apply { packageName=pkg;className=cls }
            service.onAccessibilityEvent(event);event.recycle()
        }
        var snapshot:String?=null
        var updates=0
        fun watch(info:EditorInfo?)=ScreenContext.watch(prefs,info) { _,text -> updates++;snapshot=text }
        check(ScreenContext.service==null)
        val hasModel=Models.ready(context,Models.text.first())
        try {
            if(ui) return disclosure(test,context,prefs)
            test.runOnMainSync {
                check(!prefs.screenContext && prefs.screenApps.isEmpty())
                prefs.screenApps=setOf(APP)
                watch(editor);check(ScreenContext.watching==null)
                store.edit().putBoolean("screen_consent_v2",true).apply()
                prefs.screenApps=emptySet()
                watch(editor);check(ScreenContext.watching==null)
                prefs.screenApps=setOf(APP)
                for(type in listOf(InputType.TYPE_NULL,InputType.TYPE_CLASS_NUMBER,InputType.TYPE_CLASS_PHONE,
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)) {
                    editor.inputType=type;watch(editor);check(ScreenContext.watching==null)
                }
                editor.inputType=InputType.TYPE_CLASS_TEXT;editor.imeOptions=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                watch(editor);check(ScreenContext.watching==null)
                editor.imeOptions=0
                watch(editor)
                if(!hasModel) return@runOnMainSync
                check(ScreenContext.watching==APP)
                val before=updates
                watch(editor);check(updates>before)
                ScreenContext.service=service
                val first=service.generation
                service.publish(first,APP,"first")
                check(snapshot=="first")
                repeat(100) {
                    event(TYPE_VIEW_TEXT_CHANGED,"EditText")
                    event(TYPE_VIEW_TEXT_SELECTION_CHANGED,"EditText")
                    event(TYPE_WINDOW_CONTENT_CHANGED,"EditText")
                }
                check(service.generation==first && snapshot=="first")
                event(TYPE_VIEW_CLICKED)
                check(snapshot==null)
                event(TYPE_WINDOW_CONTENT_CHANGED)
                event(TYPE_VIEW_SCROLLED)
                val second=service.generation
                check(second>first)
                service.publish(second,APP,"second")
                service.publish(first,APP,"first")
                check(snapshot=="second")
                watch(editor)
                service.publish(second,APP,"second")
                check(snapshot==null)
                service.publish(service.generation,APP,"third")
                check(snapshot=="third")
                event(TYPE_WINDOW_STATE_CHANGED,pkg="other")
                check(snapshot==null)
                val pending=service.generation
                watch(null)
                service.publish(pending,APP,"third")
                check(snapshot==null)
                service.onInterrupt()
                service.onDestroy()
                watch(null);check(ScreenContext.watching==null)
            }
            if(hasModel) inference(test,sandbox,prefs)
            return JSONObject().put("extraction",true).put("app_filters",true).put("consent",true).put("personal_ranking",true)
                .put("incoming_translation",incoming(test,sandbox,prefs)).put("same_app_switch",hasModel).put("inference",hasModel)
        } finally {
            test.runOnMainSync { if(ScreenContext.service===service) service.onDestroy();watch(null) }
            store.edit().clear().commit()
        }
    }

    private fun disclosure(test:Instrumentation,context:Context,prefs:Prefs):JSONObject {
        check(Build.VERSION.SDK_INT>=29 && Prefs(context).setupComplete)
        val activity=test.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        fun button(id:Int,close:Boolean=false):TextView {
            val text=activity.getString(id)
            val description=activity.tr("Close %1\$s",text)
            fun find(view:View):TextView? {
                if(view is TextView && (if(close) view.contentDescription==description else view.text.toString()==text)) return view
                if(view is ViewGroup) for(i in 0 until view.childCount) find(view.getChildAt(i))?.let { return it }
                return null
            }
            return WindowInspector.getGlobalWindowViews().firstNotNullOf { find(it) }
        }
        try {
            val a="Are we meeting tonight for pizza?"
            val b="I was thinking around eight"
            lateinit var toggle:Switch
            test.runOnMainSync {
                val panel=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
                activity.setContentView(panel)
                activity.screenSettings(prefs,panel)
                toggle=panel.getChildAt(0) as Switch
                check((toggle.compoundDrawablesRelative[0] as FeelIcon).kind==FeelIcon.Kind.Screen)
                check(!toggle.isChecked)
                toggle.performClick()
                check(!toggle.isChecked && !prefs.screenContext)
                button(R.string.ui_cancel).performClick()
            }
            test.waitForIdleSync()
            var start=0L
            test.runOnMainSync {
                check(!prefs.screenContext)
                toggle.performClick()
                start=SystemClock.uptimeMillis()
                button(R.string.screen_agree).performClick()
                check(toggle.isChecked && prefs.screenContext && prefs.screenApps.isEmpty())
                check(!button(R.string.screen_permission).isEnabled)
            }
            fun picker(view:View):ListView? {
                if(view is ListView) return view
                if(view is ViewGroup) for(i in 0 until view.childCount) picker(view.getChildAt(i))?.let { return it }
                return null
            }
            fun measure():JSONObject {
                var first=-1L
                var icon=-1L
                var usable=-1L
                var complete=-1L
                val deadline=start+10000
                while((usable<0 || icon<0 || complete<0) && SystemClock.uptimeMillis()<deadline) {
                    SystemClock.sleep(8)
                    test.runOnMainSync {
                        val list=picker(button(R.string.ui_screen_apps,true).rootView) ?: return@runOnMainSync
                        val elapsed=SystemClock.uptimeMillis()-start
                        if(complete<0 && (list.emptyView as TextView).text==activity.tr("No matches")) {
                            complete=elapsed
                            if(list.count==0) {
                                button(R.string.screen_filters).performClick()
                                button(R.string.screen_all).performClick()
                            }
                        }
                        val row=list.getChildAt(0) as? Switch ?: return@runOnMainSync
                        val item=row.tag as ScreenApp
                        check(row.text.toString()==item.name+"\n"+activity.getString(item.group.label))
                        if(first<0) first=elapsed
                        val drawable=row.compoundDrawablesRelative[0] ?: return@runOnMainSync
                        if(drawable !is android.graphics.drawable.ColorDrawable && icon<0) icon=elapsed
                        if(!row.isEnabled || usable>=0) return@runOnMainSync
                        usable=elapsed
                        check(!row.isChecked && drawable.bounds.width()>0)
                        row.performClick()
                        check(prefs.screenApps==setOf(item.id) && button(R.string.screen_permission).isEnabled)
                        row.performClick()
                        check(prefs.screenApps.isEmpty())
                    }
                }
                check(usable>=0 && icon>=0 && complete>=0) { "App picker did not finish loading a labeled icon and list" }
                return JSONObject().put("first_ms",first).put("icon_ms",icon).put("usable_ms",usable).put("complete_ms",complete)
            }
            val cold=measure()
            test.runOnMainSync { button(R.string.ui_screen_apps,true).performClick() }
            test.waitForIdleSync()
            test.runOnMainSync {
                start=SystemClock.uptimeMillis()
                check(button(R.string.ui_screen_apps).performClick())
            }
            val warm=measure()
            test.runOnMainSync {
                button(R.string.screen_filters).performClick()
                button(R.string.screen_all).performClick()
                check(prefs.screenApps.isEmpty())
                button(R.string.screen_filters).performClick()
                button(R.string.ui_suggested).performClick()
                button(R.string.ui_screen_apps,true).performClick()
            }
            test.waitForIdleSync()
            test.runOnMainSync {
                // Inspect a cached app before the launcher can publish a fresh result.
                val old=ScreenApp(APP,"Previous chat",ScreenGroup.Chat,false)
                activity.chooseScreenApps(prefs,listOf(old)) { error("Dismissed picker published a result") }
                val list=checkNotNull(picker(button(R.string.ui_screen_apps,true).rootView))
                val row=list.adapter.getView(0,null,list) as Switch
                check(!row.isEnabled && !row.isChecked)
                row.isChecked=true
                check(!row.isChecked && prefs.screenApps.isEmpty())
                prefs.screenApps=setOf(APP)
                val granted=list.adapter.getView(0,row,list) as Switch
                check(granted.isEnabled && granted.isChecked)
                granted.performClick()
                check(!granted.isEnabled && prefs.screenApps.isEmpty())
                button(R.string.ui_screen_apps,true).performClick()
                prefs.screenApps=setOf(APP)
                toggle.performClick()
                check(!prefs.screenContext && prefs.screenApps.isEmpty())
                val chat=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
                for(line in listOf("Marco","online","Today","18:32",a,"18:33",b,"18:34"))
                    chat.addView(TextView(activity).apply { text=line })
                val edit=EditText(activity).apply {
                    inputType=InputType.TYPE_CLASS_TEXT;setText("My private draft");showSoftInputOnFocus=false
                }
                chat.addView(edit)
                activity.setContentView(chat)
                edit.requestFocus()
            }
            test.waitForIdleSync()
            SystemClock.sleep(350)
            check(activity.hasWindowFocus())
            val root=checkNotNull(test.uiAutomation.rootInActiveWindow)
            try {
                check(root.packageName==context.packageName)
                check(ScreenText(context.packageName).collect(root) { true }=="$a\n$b")
            } finally { root.release() }
            return JSONObject().put("cancel_and_consent",true).put("app_picker",true).put("empty_allowlist",true).put("revocation",true).put("android_nodes",true)
                .put("first_open",cold).put("reopen",warm)
        } finally { test.runOnMainSync { activity.finish() } }
    }

    private fun incoming(test:Instrumentation,context:Context,prefs:Prefs):Boolean {
        prefs.setupLanguage="English";prefs.translationTarget="Italian"
        if(TinyTranslate.files(context,Translation.initial(context,prefs).swapped())==null) return false
        lateinit var strip:ScreenTranslation
        lateinit var engine:Translation
        lateinit var output:TextView
        test.runOnMainSync {
            engine=Translation(context)
            strip=ScreenTranslation(context,prefs,engine)
            output=(strip.getChildAt(1) as ViewGroup).getChildAt(0) as TextView
            strip.update("Ciao")
            check(output.text.isEmpty())
            prefs.screenStore.edit().putBoolean("screen_translation",true).apply()
            strip.update("Old message")
            strip.update("Earlier text\nTi va un caffè?")
        }
        try {
            val until=SystemClock.uptimeMillis()+15000
            var translated=false
            while(!translated && SystemClock.uptimeMillis()<until) {
                test.runOnMainSync { translated=output.text.contains("coffee",true) }
                SystemClock.sleep(40)
            }
            check(translated)
            test.runOnMainSync {
                strip.update("Ti va un caffè?")
                strip.update(null)
                check(output.text.isEmpty())
            }
            SystemClock.sleep(850)
            test.runOnMainSync { check(output.text.isEmpty()) }
            return true
        } finally { test.runOnMainSync { engine.close() } }
    }

    private fun inference(test:Instrumentation,context:Context,prefs:Prefs) {
        prefs.model="gemma"
        check(Native.loadText(Models.file(context,Models.text.first()).path,1))
        val long="🍕明日会いましょう ".repeat(48)
        val suffix=Native.tokenSuffix(long,32)
        check(suffix.isNotEmpty() && long.endsWith(suffix) && '\ufffd' !in suffix)
        check(Native.promptTokens(suffix,"English")<=Native.promptTokens("","English")+33)
        check(Native.tokenSuffix(long,0).isEmpty())
        val choices=arrayOf("pizza","guitar")
        val chat="Can you bring the guitar?"
        val stem="I will bring the "
        check(Native.prefill("$chat\n","English"))
        Native.cancelText()
        // Even an exact cached prompt must be inaccessible until the session resets.
        check(!Native.prefill("$chat\n","English"))
        check(Native.rank("$chat\n","English",choices,cachedOnly=true).isEmpty())
        check(Native.complete("$chat\n","English","").isEmpty())
        Native.resetText()
        check(Native.prefill("$chat\n","English"))
        Native.rank("$chat\nI will","English",choices)
        val warm=Native.rank("$chat\n$stem","English",choices)
        check(Native.rank("$chat\n$stem","English",choices,cachedOnly=true).contentEquals(warm))
        check(Native.rank("Other conversation\n$stem","English",choices,cachedOnly=true).isEmpty())
        Native.resetText()
        check(Native.rank("$chat\n$stem","English",choices,cachedOnly=true).isEmpty())
        val fresh=Native.rank("$chat\n$stem","English",choices)
        check(warm.size==2 && fresh.size==2 && warm.indices.all { kotlin.math.abs(warm[it]-fresh[it])<.001 })
        val engine=Prediction(context,prefs)
        var stale=false
        val stats=TypingStats.shared(context)
        val enabled=stats.enabled
        stats.enabled=true
        val old=stats.snapshot()
        try {
            fun awaitResult(message:String):Prediction.Result {
                val done=CountDownLatch(1)
                test.runOnMainSync {
                    engine.clear(message)
                    check(engine.latest==null)
                    engine.request(stem,stable=true,trackTiming=true) { if(it.neural) done.countDown() }
                    check(engine.latest==null)
                }
                check(done.await(15,TimeUnit.SECONDS))
                return checkNotNull(engine.latest)
            }
            prefs.adaptive=true
            val first=awaitResult(chat)
            check(first.letters.any { it>0 })
            val prior=AdaptiveKeys.contextual("ca",listOf("car" to 0.0,"cat" to 0.0),mapOf("car" to -1f,"cat" to -6f))
            check(prior['r'-'a']>prior['t'-'a'] && kotlin.math.abs(prior.sum()-1)<.001f)
            check(AdaptiveKeys.boundary("r","t",prior,100f) in 0f..12f)
            test.runOnMainSync {
                var cached=false
                engine.request(stem,stable=true) { if(it.neural) cached=true }
                check(cached)
                engine.request("Will you bring ",stable=true) { if(it.neural) stale=true }
            }
            SystemClock.sleep(40)
            val second=awaitResult("Can you bring the pizza?")
            check(!stale && first.before==second.before && first.words!=second.words)
            check(!first.letters.contentEquals(second.letters))
            fun corrected(message:String,word:String):String? {
                val done=CountDownLatch(1)
                var fixed:String?=null
                test.runOnMainSync {
                    engine.clear(message)
                    engine.correct(stem+word) { fixed=it?.correction;done.countDown() }
                }
                check(done.await(10,TimeUnit.SECONDS))
                return fixed
            }
            val meal="Can you bring the soup?"
            val wash="Can you bring the soap?"
            val pair=listOf(corrected(meal,"sowp"),corrected(wash,"sowp"))
            check(pair==listOf("soup","soap")) { "Ambiguous typo after two different requests: $pair" }
            check(corrected(meal,"soap")==null)
            // A phrase queued after a settled result belongs to that conversation too.
            prefs.multiWord=true
            test.runOnMainSync {
                engine.request(stem,stable=true) { if(it.words.any { word -> ' ' in word }) stale=true }
                engine.clear(chat)
            }
            awaitResult(chat)
            check(!stale)
            ScreenMatrix.checkSwipe(test,engine)
            check(stats.snapshot()==old)
            test.runOnMainSync { engine.clear() }
            SystemClock.sleep(150)
            check(engine.latest==null && !stale)
        } finally { test.runOnMainSync { engine.close() };stats.enabled=enabled }
    }
}
