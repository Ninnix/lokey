package org.lokey.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inspector.WindowInspector
import org.json.JSONArray
import org.json.JSONObject

object ScreenLive {
    @Suppress("DEPRECATION")
    fun run(test:Instrumentation,context:Context,model:String):JSONObject {
        check(context.packageName.startsWith("org.lokey.app.fasttyping.") && Build.VERSION.SDK_INT>=33)
        val app="org.lokey.benchmark.screencheck"
        val prefs=Prefs(context)
        val store=context.getSharedPreferences("lokey",0)
        check(!prefs.screenContext && prefs.screenApps.isEmpty() && ScreenContext.service==null)
        val oldModel=prefs.model
        val automation=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val main=Handler(Looper.getMainLooper())
        // Only the Android test connection supplies windows. Never enable the real service.
        val service=object:ScreenContextService() {
            init { attachBaseContext(context) }
            override fun getWindows():MutableList<AccessibilityWindowInfo> {
                automation.clearCache()
                return automation.windows
            }
        }
        fun field(owner:Any,name:String)=owner.javaClass.getDeclaredField(name).run {
            isAccessible=true;get(owner)
        }
        fun keyboard(v:View):KeyboardView? {
            if(v is KeyboardView && v.isShown) return v
            if(v is ViewGroup) for(i in 0 until v.childCount) keyboard(v.getChildAt(i))?.let { return it }
            return null
        }
        var view:KeyboardView?=null
        var engine:Prediction?=null
        fun words()=field(checkNotNull(view),"suggestions") as List<*>
        fun chat()=engine?.let { field(it,"conversation") }?.let { field(it,"text") as String }
        var invalidations=0
        var leaks=0
        val delays=JSONArray()
        val switches=JSONArray()
        var pressed=0L
        fun waitFor(condition:String,ready:()->Boolean) {
            val end=SystemClock.uptimeMillis()+15000
            while(SystemClock.uptimeMillis()<end) {
                var done=false
                test.runOnMainSync { done=ready() }
                if(done) return
                SystemClock.sleep(10)
            }
            error("Timed out waiting for $condition (generation ${service.generation}, resets $invalidations)")
        }
        fun press(label:String) {
            val root=checkNotNull(automation.rootInActiveWindow)
            try {
                check(root.packageName==app)
                val button=root.findAccessibilityNodeInfosByText(label).single { it.text==label && it.isClickable }
                if(label=="SWITCH THREAD") test.runOnMainSync { pressed=SystemClock.uptimeMillis() }
                check(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            } finally { root.release() }
        }
        val guitar="Can you bring the guitar?"
        val pizza="Can you bring the pizza?"
        fun awaitReply(expected:String):List<*> {
            waitFor("fresh predictions") {
                chat()==expected && engine?.latest?.neural==true && words().isNotEmpty()
            }
            var value:List<*> = emptyList<Any>()
            test.runOnMainSync { value=words().toList() }
            return value
        }
        try {
            automation.serviceInfo=automation.serviceInfo.apply {
                packageNames=arrayOf(app)
                flags=flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                eventTypes=ScreenContextService.EVENTS
                notificationTimeout=0
            }
            automation.setOnAccessibilityEventListener { event ->
                if(event.packageName?.toString()==app) {
                    val received=SystemClock.uptimeMillis()
                    val copy=AccessibilityEvent.obtain(event)
                    main.post {
                        if(ScreenContext.service!==service) return@post
                        val ticket=service.generation
                        val began=SystemClock.uptimeMillis()
                        service.onAccessibilityEvent(copy)
                        if(engine!=null && service.generation!=ticket) {
                            invalidations++
                            val end=SystemClock.uptimeMillis()
                            delays.put(JSONArray(listOf(copy.eventType,received-copy.eventTime,began-received,end-began)))
                            if(pressed!=0L && copy.eventTime>=pressed) { switches.put(end-pressed);pressed=0L }
                            if(chat()!=null || words().isNotEmpty() || engine?.latest!=null ||
                                (field(engine!!,"wordCaches") as List<*>).isNotEmpty()) leaks++
                        }
                    }
                }
            }
            test.runOnMainSync {
                prefs.model=model
                check(Models.selectedText(context,prefs).id==model && Models.ready(context,Models.selectedText(context,prefs)))
                ScreenContext.service=service
                store.edit().putBoolean("screen_consent_v2",true).putStringSet("screen_apps",setOf(app)).apply()
                context.startActivity(Intent().setClassName(app,"org.lokey.benchmark.ChatFixture").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            waitFor("isolated keyboard") {
                view=WindowInspector.getGlobalWindowViews().firstNotNullOfOrNull { keyboard(it) }
                view!=null && view!!.contextLabel.isNotEmpty() && ScreenContext.watching==app
            }
            val ime=field(view!!,"listener") as LokeyService
            val editor=ime.currentInputEditorInfo
            engine=field(ime,"prediction") as Prediction
            waitFor("empty-field prefill") {
                val conversation=field(engine,"conversation")
                chat()==guitar && conversation!=null && field(conversation,"started")==true
            }
            val typing=service.generation
            for(c in "I will bring the ") {
                test.runOnMainSync {
                    check(ime.currentInputEditorInfo===editor && editor.packageName==app)
                    ime.text(c.toString())
                }
                SystemClock.sleep(35)
            }
            waitFor("draft in editor") { engine.latest?.before=="I will bring the " }
            val first=awaitReply(guitar)
            val rescans=service.generation-typing
            press("SWITCH THREAD")
            val second=awaitReply(pizza)
            check(first!=second)
            // Change threads again as soon as the new prompt reaches the prediction worker.
            repeat(3) {
                press("SWITCH THREAD")
                waitFor("in-flight request") { chat()==guitar && engine.latest?.neural!=true }
                press("SWITCH THREAD")
                check(awaitReply(pizza)==second)
                check(ime.currentInputEditorInfo===editor)
            }
            press("NEW MESSAGE")
            awaitReply("Can you bring the telescope?")
            check(ime.currentInputEditorInfo===editor)
            press("CLOSE KEYBOARD")
            waitFor("keyboard dismissal") { ScreenContext.watching==null && chat()==null && engine.latest==null && words().isEmpty() }
            check(invalidations>=8 && leaks==0 && switches.length()==7)
            return JSONObject().put("model",model).put("backend",Native.textBackend()).put("switches",7)
                .put("same_editor",true).put("new_message",true).put("hidden",true)
                .put("invalidations",invalidations).put("stale",leaks).put("switch_ms",switches)
                .put("event_ms",delays).put("typing_invalidations",rescans)
        } finally {
            automation.setOnAccessibilityEventListener(null)
            test.runOnMainSync {
                store.edit().remove("screen_consent_v2").remove("screen_apps").apply()
                service.onDestroy()
                prefs.model=oldModel
            }
            runCatching { press("FINISH TEST") }
        }
    }
}
