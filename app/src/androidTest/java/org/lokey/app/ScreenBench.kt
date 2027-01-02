package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.os.Debug
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import org.json.JSONObject
import org.json.JSONArray
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object ScreenBench {
    // Warm the same draft before each run to measure scheduling separately from prefill.
    fun rapid(test:Instrumentation,id:String):JSONObject {
        val context=test.targetContext
        val sandbox=object:ContextWrapper(context) {
            override fun getApplicationContext():Context=this
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("rapid-$name",mode)
        }
        val store=sandbox.getSharedPreferences("lokey",0)
        store.edit().clear().commit()
        val prefs=Prefs(sandbox).apply { model=id;setupLanguage="English";layout="qwerty";autocorrect=false }
        check(Models.selectedText(sandbox,prefs).id==id)
        val engine=Prediction(sandbox,prefs)
        val worker=Prediction::class.java.getDeclaredField("worker").run { isAccessible=true;get(engine) as ModelMemory.Worker }
        val rows=JSONArray()
        fun now()=SystemClock.elapsedRealtimeNanos()
        try {
            val warm=CountDownLatch(1)
            test.runOnMainSync { engine.request("Thank you ",stable=true) { if(it.neural) warm.countDown() } }
            check(warm.await(20,TimeUnit.SECONDS))
            for((i,scene) in cases.withIndex()) for(k in 0..2) {
                val (chat,draft,target)=scene
                val mode=(i+k)%3
                val next=when(mode) {
                    0 -> draft+target.take(1).lowercase()
                    1 -> "I am looking forward t"
                    else -> draft
                }
                prefs.multiWord=mode==2
                val ready=CountDownLatch(1)
                test.runOnMainSync {
                    engine.clear(chat)
                    worker.execute {
                        check(Native.prefill(chat+"\n"+draft.trimEnd(),"English"))
                        ready.countDown()
                    }
                }
                check(ready.await(15,TimeUnit.SECONDS))
                var changed=false
                var stale=false
                if(mode!=2) {
                    test.runOnMainSync { engine.request(draft,stable=true) { if(changed) stale=true } }
                    SystemClock.sleep(55)
                }
                val done=CountDownLatch(1)
                var first=0L
                var phrase=0L
                var words=emptyList<String>()
                var offered=""
                test.runOnMainSync {
                    changed=true
                    val start=now()
                    engine.request(next,stable=true) { result ->
                        check(result.before==next)
                        if(result.neural) {
                            if(first==0L) {
                                first=now()-start
                                words=result.words
                                worker.execute(false) { done.countDown() }
                            }
                            if(result.words.lastOrNull()?.contains(' ')==true) {
                                phrase=now()-start
                                offered=result.words.last()
                                check(mode==2 && offered.startsWith(words.first()+" "))
                            }
                        }
                    }
                }
                check(done.await(15,TimeUnit.SECONDS)) { "No result at $i / $mode" }
                test.waitForIdleSync()
                check(!stale && first>0)
                val expected=if(mode==1) "to" else target
                rows.put(JSONArray(listOf(i,mode,first/1000,phrase/1000,words.indexOfFirst { it.equals(expected,true) }+1,JSONArray(words),offered)))
            }
            return JSONObject().put("rows",rows).put("device",Native.textBackend()).put("model",id)
        } finally { test.runOnMainSync { engine.close() };store.edit().clear().commit() }
    }

    // Paired replies deliberately have the same typed stem and different answers.
    private val cases=listOf(
        Triple("Please bring the telescope for tonight.", "I will bring the ", "telescope"),
        Triple("Can you bring the guitar to rehearsal?", "I will bring the ", "guitar"),
        Triple("The new office is in Madrid.", "See you in ", "Madrid"),
        Triple("We are all meeting up in Berlin.", "See you in ", "Berlin"),
        Triple("I ordered a pizza for dinner.", "Thanks for the ", "pizza"),
        Triple("Here is the report you asked for.", "Thanks for the ", "report"),
        Triple("The meeting was moved to Friday.", "Let us meet on ", "Friday"),
        Triple("Does Tuesday work for the workshop?", "Let us meet on ", "Tuesday"),
        Triple("Are you taking the train or driving?", "I am taking the ", "train"),
        Triple("The bus leaves every hour.", "I am taking the ", "bus"),
        Triple("My favorite color is purple.", "I also love ", "purple"),
        Triple("Do you like playing chess?", "I also love ", "chess"),
        Triple("Did you find my passport?", "I found your ", "passport"),
        Triple("I lost my keys yesterday.", "I found your ", "keys"),
        Triple("The concert is at the stadium.", "Meet me at the ", "stadium"),
        Triple("I am waiting at the library.", "Meet me at the ", "library"),
        Triple("That was a wonderful trip.", "How are ", "you"),
        Triple("The garden needs watering.", "Have a nice ", "day"),
        Triple("Please check the schedule.", "Thank you very ", "much"),
        Triple("Dinner is ready.", "See you ", "tomorrow")
    )
    private const val history="""Can we decide on a time after the team gets back from lunch? I need to check my calendar.
No rush, I have to finish the slides for the morning meeting and call home.
Sounds good. Did you get a chance to see the new place by the river?
Yes, we went there for lunch on Sunday and stayed until the rain stopped.
How was the food? We were thinking about going there for dinner next week.
It was great. We took the kids to the park after lunch and they loved the swings.
I have a question about our plans this week.
"""

    // Pair with tools/bench-typing.py. Feed only the synthetic cross-process editor,
    // without enabling a service, saving consent or reading any device windows.
    fun replay(test:Instrumentation):JSONObject {
        check(test.targetContext.packageName.startsWith("org.lokey.app.fasttyping") && android.os.Build.VERSION.SDK_INT>=29)
        val listener=KeyboardView::class.java.getDeclaredField("listener").apply { isAccessible=true }
        fun keyboard(view:View):KeyboardView? {
            if(view is KeyboardView && view.isShown) return view
            if(view is ViewGroup) for(i in 0 until view.childCount) keyboard(view.getChildAt(i))?.let { return it }
            return null
        }
        var injected=0
        val until=SystemClock.uptimeMillis()+60_000
        while(SystemClock.uptimeMillis()<until) {
            var visible=false
            test.runOnMainSync {
                for(root in WindowInspector.getGlobalWindowViews()) {
                    val view=keyboard(root) ?: continue
                    val ime=listener.get(view) as? LokeyService ?: continue
                    if(ime.currentInputEditorInfo?.packageName!="org.lokey.benchmark") continue
                    visible=true
                    if(view.contextLabel.isEmpty()) {
                        ime.screenChanged("Screen context",history+"Please bring the telescope for tonight.")
                        injected++
                    }
                }
            }
            if(injected>0 && !visible) break
            SystemClock.sleep(120)
        }
        check(injected>0)
        return JSONObject().put("synthetic_sessions",injected)
    }

    fun budgets(context:Context):JSONObject {
        check(Native.loadText(Models.file(context,Models.text.first()).path,1))
        val chat=history+"Please bring the telescope for tonight."
        val sentence="I will bring the telescope and some extra batteries for our trip to the park after we finish dinner at home tonight"
        val words=sentence.split(" ")
        val options=arrayOf("the","and","telescope")
        val report=JSONObject()
        for(budget in listOf(0,8,16,32,64,96,128,-1)) {
            val times=Array(words.size+1) { ArrayList<Double>() }
            repeat(4) { round ->
                Native.resetText()
                var previous=-2;var prefix=""
                for(i in times.indices) {
                    val stem=words.take(i).joinToString(" ")
                    val limit=if(budget>=0) budget else when(i) {
                        0 -> 128
                        in 1..3 -> 96
                        in 4..10 -> 64
                        in 11..20 -> 32
                        else -> 0
                    }
                    val start=SystemClock.elapsedRealtimeNanos()
                    if(limit!=previous) {
                        prefix=if(limit==0) "" else Native.tokenSuffix(chat,limit).trim()+"\n"
                        previous=limit
                    }
                    val prompt=prefix+stem
                    if(limit>0) check(Native.promptTokens(prompt,"English") in 1..240)
                    check(Native.rank(prompt,"English",options).size==options.size)
                    if(round>0) times[i].add((SystemClock.elapsedRealtimeNanos()-start)/1e6)
                }
            }
            val medians=times.map { it.sorted()[1] }
            report.put(if(budget<0) "dynamic" else budget.toString(),org.json.JSONArray(medians))
        }
        return report
    }
    fun run(test:Instrumentation,context:Context,budget:Int,distant:Boolean):JSONObject {
        val prefs=Prefs(context);val old=prefs.model
        prefs.model="gemma"
        check(Models.ready(context,Models.text.first()))
        lateinit var engine:Prediction
        test.runOnMainSync { engine=Prediction(context,prefs) }
        val neural=ArrayList<Double>();val first=ArrayList<Double>();val typing=ArrayList<Double>()
        val warm=ArrayList<Double>();val pss=ArrayList<Double>()
        var top=0;var hits=0
        fun predict(before:String,record:Boolean):Prediction.Result {
            val shown=CountDownLatch(1)
            var start=0L
            test.runOnMainSync {
                start=SystemClock.elapsedRealtimeNanos()
                engine.request(before,stable=true) {
                    if(shown.count>0 && record) first.add((SystemClock.elapsedRealtimeNanos()-start)/1e6)
                    shown.countDown()
                }
            }
            check(shown.await(20,TimeUnit.SECONDS))
            while(true) {
                val result=engine.latest
                if(result!=null && result.neural && result.before==before) {
                    val ms=(SystemClock.elapsedRealtimeNanos()-start)/1e6
                    (if(record) neural else warm).add(ms)
                    return result
                }
                check(SystemClock.elapsedRealtimeNanos()-start<20_000_000_000)
                SystemClock.sleep(1)
            }
        }
        try {
            predict("Are you ",false);warm.clear()
            for((message,stem,target) in cases) {
                val tail=if(distant) "\nThat works for me. I can make time for it after lunch." else ""
                test.runOnMainSync { engine.clear(history+message+tail,budget) }
                val result=predict(stem,true)
                val pos=result.words.indexOfFirst { it.equals(target,true) }
                if(pos==0) top++
                if(pos>=0) hits++
                predict(stem+target+" ",false)
                pss.add(Debug.getPss()/1024.0)
                for(i in 1..6) {
                    test.runOnMainSync {
                        val start=SystemClock.elapsedRealtimeNanos()
                        engine.request(stem+target+" please".take(i+1),stable=true) { }
                        typing.add((SystemClock.elapsedRealtimeNanos()-start)/1e6)
                    }
                    SystemClock.sleep(24)
                }
            }
            fun pct(values:List<Double>,p:Int)=values.sorted()[(values.size*p-1)/100]
            return JSONObject().put("budget",budget).put("cases",cases.size).put("top1",top).put("top3",hits)
                .put("first_ms",pct(first,50)).put("neural_ms",pct(neural,50)).put("neural_p95_ms",pct(neural,95))
                .put("continued_ms",pct(warm,50)).put("request_p95_ms",pct(typing,95)).put("pss_mib",pct(pss,50))
        } finally { test.runOnMainSync { engine.close() };prefs.model=old }
    }
}
