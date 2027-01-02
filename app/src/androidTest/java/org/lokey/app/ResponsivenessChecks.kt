package org.lokey.app

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object ResponsivenessChecks {
    fun phrases(test:Instrumentation,context:Context):JSONObject {
        val sandbox=object:ContextWrapper(context) {
            override fun getApplicationContext():Context=this
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("phrase-check-$name",mode)
        }
        val store=sandbox.getSharedPreferences("lokey",0)
        store.edit().clear().commit()
        val prefs=Prefs(sandbox)
        check(!prefs.multiWord)
        prefs.model="qwen";prefs.setupLanguage="English"
        check(Models.ready(context,Models.selectedText(context,prefs)))
        val engine=Prediction(sandbox,prefs)
        val worker=Prediction::class.java.getDeclaredField("worker").run { isAccessible=true;get(engine) as ModelMemory.Worker }
        val stem="I am looking forward "
        fun predict(before:String,disable:Boolean=false,screen:String=""):List<Prediction.Result> {
            val done=CountDownLatch(1)
            val seen=ArrayList<Prediction.Result>()
            test.runOnMainSync {
                engine.clear(screen)
                engine.request(before,stable=true) { value ->
                    if(value.neural) {
                        if(disable) prefs.multiWord=false
                        if(seen.isEmpty()) worker.execute(false) { done.countDown() }
                        seen.add(value)
                    }
                }
            }
            check(done.await(15,TimeUnit.SECONDS))
            test.waitForIdleSync()
            return seen
        }
        try {
            fun singles(values:List<Prediction.Result>)=values.all { row -> row.words.none { ' ' in it } }
            check(singles(predict(stem)))
            check(singles(predict("Thank "))) { "Dictionary offered a phrase with multi-word suggestions off" }
            prefs.multiWord=true
            check(Prefs(sandbox).multiWord)
            val short="Thank you very "
            check(singles(predict(short)))
            check(singles(predict(stem.trimEnd()+". "+short)))
            check(singles(predict(stem+"\n")))
            check(singles(predict(short,screen="   ")))
            check(!singles(predict("Thank ",screen="Happy birthday!"))) { "Missing short contextual phrase" }
            val plain=predict("Thank ")
            check(singles(plain)) { "Unexpected phrase after clearing context: ${plain.map { it.words }}" }
            val shown=predict(stem)
            val words=shown.last().words
            check(words.last().startsWith(words.first()+" ") && words.last().split(' ').size==2)
            check(shown.size<=2 && shown.first().words.take(2)==words.take(2))
            check(singles(predict("Let me know if ")))
            check(singles(predict(stem+"t")))
            check(singles(predict(stem,disable=true)) && !prefs.multiWord)
            check(singles(predict(stem)))
            val prompt="Please bring the telescope for tonight.\nI will bring the"
            val options=arrayOf("telescope","guitar")
            val original=Native.rank(prompt,"English",options)
            val cancelled=Native.Search().apply { stopped=true;superseded=true }
            check(Native.complete("Other draft","English","",search=cancelled).isEmpty())
            check(Native.phrase(prompt,"English","telescope",search=cancelled).isEmpty())
            val search=Native.Search()
            var next=""
            val pool=Native.complete(prompt,"English","",search=search) { first ->
                search.first=first.substringBefore('\n')
                search.continuation={ next=it }
            }
            check(next.startsWith("telescope ") && pool.startsWith("telescope\n"))
            check(original.isNotEmpty() && Native.rank(prompt,"English",options,cachedOnly=true).contentEquals(original))
            check(next==Native.phrase(prompt,"English","telescope"))
            val interrupted=Native.Search()
            var settled=""
            val stopped=Native.complete(prompt,"English","",search=interrupted) { first ->
                settled=first
                interrupted.stopped=true
            }
            check(settled.isNotEmpty() && stopped.startsWith(settled))
            check(Native.rank(prompt,"English",options,cachedOnly=true).contentEquals(original))
            Native.cancelText()
            check(Native.phrase(stem.trimEnd(),"English","to").isEmpty())
            Native.resetText()
            return JSONObject().put("default_off",true).put("enabled",true).put("disabled",true)
                .put("four_word_threshold",true).put("contextual_first_word",true).put("sentence_reset",true)
                .put("cancelled",true).put("first_preserved",true).put("early_phrase",true).put("prompt_restored",true)
                .put("backend",Native.textBackend())
        } finally { test.runOnMainSync { engine.close() };store.edit().clear().commit() }
    }

    fun stable(test:Instrumentation,context:Context):JSONObject {
        val prefs=Prefs(context);val oldModel=prefs.model;val oldCorrection=prefs.autocorrect
        prefs.model="qwen";prefs.autocorrect=false
        check(Models.ready(context,Models.selectedText(context,prefs)))
        lateinit var engine:Prediction
        test.runOnMainSync { engine=Prediction(context,prefs) }
        try {
            val warm=CountDownLatch(1)
            test.runOnMainSync { engine.request("See you ",neuralAllowed=false,stable=true) { warm.countDown() } }
            check(warm.await(10,TimeUnit.SECONDS))
            val before="See you "
            val published=ArrayList<Prediction.Result>()
            val done=CountDownLatch(1);val start=SystemClock.elapsedRealtime()
            test.runOnMainSync { engine.request(before,stable=true) { published.add(it);done.countDown() } }
            check(done.await(10,TimeUnit.SECONDS))
            val firstMs=SystemClock.elapsedRealtime()-start
            val deadline=SystemClock.uptimeMillis()+20_000L
            while(engine.latest?.neural!=true && SystemClock.uptimeMillis()<deadline) SystemClock.sleep(20)
            val ranked=checkNotNull(engine.latest?.takeIf { it.before==before && it.neural })
            SystemClock.sleep(500)
            var cachedMs=0.0
            test.runOnMainSync {
                check(published.first().words.isNotEmpty() && published.size<=2 && (published.size==1 || !published[0].neural)) { "Suggestions were republished: $published" }
                check(published.last().words==ranked.words) { "The model's words did not appear: $published" }
                val typed=ranked.words.first { it.first().isLetter() }.first()
                val began=SystemClock.elapsedRealtimeNanos()
                var cached:Prediction.Result?=null
                engine.request(before+typed,stable=true) { cached=it }
                check(cached?.neural==true && cached.words.all { it.startsWith(typed,true) })
                cachedMs=(SystemClock.elapsedRealtimeNanos()-began)/1e6
            }
            return JSONObject().put("backend",Native.textBackend()).put("model",prefs.model)
                .put("first_ms",firstMs).put("first_neural",published.first().neural).put("cached_ms",cachedMs).put("publications",published.size)
        } finally { test.runOnMainSync { engine.close() };prefs.model=oldModel;prefs.autocorrect=oldCorrection }
    }
    fun run(test:Instrumentation,context:Context):JSONObject {
        val sandbox=object:ContextWrapper(context) {
            override fun getApplicationContext():Context=this
            override fun getSharedPreferences(name:String,mode:Int)=context.getSharedPreferences("response-check-$name",mode)
        }
        val prefs=Prefs(sandbox);val store=sandbox.getSharedPreferences("lokey",0)
        store.edit().clear().commit();prefs.model="qwen";prefs.autocorrect=false
        lateinit var engine:Prediction
        test.runOnMainSync { engine=Prediction(sandbox,prefs) }
        try {
            val ready=CountDownLatch(1);val start=SystemClock.elapsedRealtime()
            test.runOnMainSync { engine.request("See you ") { if(it.neural) ready.countDown() } }
            check(ready.await(45,TimeUnit.SECONDS))
            val cold=SystemClock.elapsedRealtime()-start
            val samples=JSONArray()
            // Cache misses remain valid responses; measure their completion separately.
            repeat(40) { iteration ->
                for(prefix in listOf("t","tomorr","tomorro")) {
                    var answer:Prediction.Result?=null;var elapsed=0.0;var returned=0.0;var synchronous=false
                    val done=CountDownLatch(1)
                    test.runOnMainSync {
                        val at=SystemClock.elapsedRealtimeNanos()
                        engine.request("See you $prefix") { if(it.neural && answer==null) {
                            elapsed=(SystemClock.elapsedRealtimeNanos()-at)/1e6;answer=it;done.countDown()
                        } }
                        returned=(SystemClock.elapsedRealtimeNanos()-at)/1e6;synchronous=answer!=null
                    }
                    check(done.await(15,TimeUnit.SECONDS))
                    val value=answer!!
                    check(value.words.isNotEmpty() && value.words.all { word -> word.startsWith(prefix,true) })
                    if(iteration>=20) samples.put(JSONObject().put("prefix",prefix).put("words",JSONArray(value.words))
                        .put("ms",returned).put("result_ms",elapsed).put("synchronous",synchronous))
                }
            }
            return JSONObject().put("model","qwen").put("cold_request_ms",cold).put("cached",samples)
        } finally { test.runOnMainSync { engine.close() };store.edit().clear().commit() }
    }
}
