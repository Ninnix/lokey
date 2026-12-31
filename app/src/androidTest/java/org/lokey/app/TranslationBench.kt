package org.lokey.app

import android.content.Context
import android.os.Debug
import android.os.SystemClock
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

internal object TranslationBench {
    private fun now()=SystemClock.elapsedRealtimeNanos()/1e6

    fun run(context:Context):JSONObject {
        val dir=File(context.filesDir,"translate-bench")
        val plan=JSONObject(File(dir,"plan.json").readText())
        val model=plan.getString("model")
        val tiny=model=="tiny"
        val beam=plan.optInt("beam",4)
        val threads=plan.optInt("threads",4)
        val known=plan.optBoolean("known",true)
        val cases=plan.getJSONArray("cases")
        val languages=ModelLanguages.all(context).associateBy { it.base }
        val detector=Languages.shared(context)
        val text=if(tiny) null else Models.text.single { it.id==model }
        val path=text?.let { Models.file(context,it).path }
        fun load(from:String,to:String):Boolean {
            if(path!=null) return Native.loadTranslator(path)
            val pair=Translation.Direction(languages.getValue(from).name,languages.getValue(to).name)
            val files=TinyTranslate.required(context,pair).map { File(dir,it.name.substringAfterLast('/')) }
            check(files.all { it.isFile }) { "Missing TinyTranslate files for $from-$to" }
            return Native.loadTinyTranslator(files.map { it.path }.toTypedArray(),threads,beam)
        }
        check(cases.length()>0 && (known || !tiny))
        Native.closeTranslator()
        val baseline=Debug.getPss()
        var peak=baseline
        var samples=0
        val measuring=AtomicBoolean(true)
        val monitor=thread(name="lokey-translation-pss") {
            while(measuring.get()) {
                peak=maxOf(peak,Debug.getPss())
                samples++
                SystemClock.sleep(80)
            }
        }
        var pair=""
        val summary=JSONObject().put("model",model).put("cases",cases.length()).put("baseline_kib",baseline)
        Native.beginModelUse(ModelMemory.TRANSLATION)
        try {
            File(dir,"rows.jsonl").bufferedWriter().use { out ->
                for(i in 0 until cases.length()) {
                    val item=cases.getJSONObject(i)
                    val from=item.getString("from");val to=item.getString("to")
                    val source=item.getString("source")
                    val a=languages.getValue(from).name;val b=languages.getValue(to).name
                    check(from!=to && source.isNotBlank() && source.length<=2000)
                    val detected=detector.translationLanguage(source)
                    val request=when {
                        tiny -> source
                        known -> Translation.prompt(source,b,a)
                        detected==null || detected==b -> "Translate to $b:\n\n$source"
                        else -> Translation.prompt(source,b,detected)
                    }
                    val row=JSONObject().put("id",item.getString("id")).put("detected",detected ?: JSONObject.NULL)
                    if(pair.isEmpty() || tiny && pair!="$from-$to") {
                        val start=now()
                        check(load(from,to)) { "Failed to load $model $from-$to" }
                        row.put("load_ms",now()-start)
                        pair="$from-$to"
                    }
                    val epoch=Native.cancelTranslation()
                    var first=0.0
                    val start=now()
                    val output=try {
                        Native.translate(request,epoch,Translation.Sink {
                            if(first==0.0 && it.isNotBlank()) first=now()-start
                        }).trim()
                    } catch(error:IllegalStateException) {
                        row.put("error",error.message)
                        ""
                    }
                    val elapsed=now()-start
                    row.put("ms",elapsed).put("first_ms",if(first==0.0) elapsed else first).put("text",output)
                    out.write(row.toString());out.newLine();out.flush()
                }
            }
            summary.put("retained_kib",Debug.getPss())
            if(tiny && plan.optBoolean("checkLifecycle")) {
                check(load("en","it"))
                val ticket=Native.cancelTranslation()
                var cancelled=false
                val text=Native.translate("Please call me tomorrow morning. ".repeat(45),ticket,Translation.Sink {
                    if(!cancelled) { Native.cancelTranslation();cancelled=true }
                })
                check(cancelled && text.isEmpty())
                check(Native.translate("Hello!",ticket,Translation.Sink {}).isEmpty())
                val answer=Native.translate("Hello!",Native.cancelTranslation(),Translation.Sink {})
                check(answer.isNotBlank()) { "No output after cancellation" }
                check(Native.trimModels(0) and 4==0)
                summary.put("cancellation",true).put("recovery",answer)
            }
        } finally {
            measuring.set(false);monitor.join()
            Native.endModelUse(ModelMemory.TRANSLATION)
            Native.closeTranslator()
        }
        check(Native.residentModels() and 4==0)
        return summary.put("peak_kib",maxOf(peak,summary.getLong("retained_kib"))).put("pss_samples",samples)
            .put("released_kib",Debug.getPss())
    }
}
